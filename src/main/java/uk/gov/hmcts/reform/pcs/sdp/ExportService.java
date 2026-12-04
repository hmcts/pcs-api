package uk.gov.hmcts.reform.pcs.sdp;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.entity.SdpClaimSnapshotEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentStatus;
import uk.gov.hmcts.reform.pcs.sdp.model.ClaimSnapshot;
import uk.gov.hmcts.reform.pcs.sdp.model.ClaimSnapshotRecord;
import uk.gov.hmcts.reform.pcs.sdp.model.SnapshotDimensions;
import uk.gov.hmcts.reform.pcs.sdp.model.SnapshotGround;
import uk.gov.hmcts.reform.pcs.sdp.model.SnapshotMilestones;
import uk.gov.hmcts.reform.pcs.sdp.model.SnapshotParty;
import uk.gov.hmcts.reform.pcs.sdp.model.SnapshotRequestedFee;
import uk.gov.hmcts.reform.pcs.sdp.model.SnapshotResponse;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Extracts claim data from the PCS database, maps it to the SDP contract, and uploads JSON.
 */
@Slf4j
@Service
public class ExportService {

    private final SdpClaimSnapshotJdbcRepository sdpClaimSnapshotJdbcRepository;
    private final SnapshotMapper claimSnapshotMapper;
    private final ClaimSnapshotFileWriter claimSnapshotFileWriter;
    private final Optional<BlobUploader> blobUploader;
    private final ObjectMapper objectMapper;
    private final Clock utcClock;
    private final String environment;
    private final String filenamePrefix;
    private final String fullFilenamePrefix;
    static final int EXPORT_CHUNK_SIZE = 200;
    private static final String JSON_EXTENSION = ".json";

    public ExportService(SdpClaimSnapshotJdbcRepository sdpClaimSnapshotJdbcRepository,
                         SnapshotMapper claimSnapshotMapper,
                         ClaimSnapshotFileWriter claimSnapshotFileWriter,
                         Optional<BlobUploader> blobUploader,
                         ObjectMapper objectMapper,
                         @Qualifier("utcClock") Clock utcClock,
                         @Value("${sdp.export.environment}") String environment,
                         @Value("${sdp.export.filename-prefix}") String filenamePrefix,
                         @Value("${sdp.export.full-filename-prefix}") String fullFilenamePrefix) {
        this.sdpClaimSnapshotJdbcRepository = sdpClaimSnapshotJdbcRepository;
        this.claimSnapshotMapper = claimSnapshotMapper;
        this.claimSnapshotFileWriter = claimSnapshotFileWriter;
        this.blobUploader = blobUploader;
        this.objectMapper = objectMapper;
        this.utcClock = utcClock;
        this.environment = environment;
        this.filenamePrefix = filenamePrefix;
        this.fullFilenamePrefix = fullFilenamePrefix;
    }

    public ExportResult exportClaims() {
        requireUploader();
        return runExport(
            ExportMode.DELTA,
            filenamePrefix,
            sdpClaimSnapshotJdbcRepository.findIdsForExport());
    }

    /**
     * Full baseline at version 1. Slim claim-id list first (no early bookmark delete),
     * same chunked reads as delta. Requires upload to be enabled; bookmarks are replaced
     * only after a successful upload so SDP always receives the baseline first.
     */
    public ExportResult exportAllClaims() {
        requireUploader();
        List<UUID> ids = sdpClaimSnapshotJdbcRepository.findAllClaimIds();
        log.info("SDP claim snapshot full export selecting {} claim id(s)", ids.size());
        return runExport(ExportMode.FULL, fullFilenamePrefix, ids);
    }

    private void requireUploader() {
        if (blobUploader.isEmpty()) {
            throw new IllegalStateException(
                "SDP export requires sdp.export.upload-enabled=true");
        }
    }

    private ExportResult runExport(ExportMode mode, String exportFilenamePrefix, List<UUID> ids) {
        String extractDate = LocalDate.now(utcClock).minusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE);
        log.info("SDP claim snapshot export started: {} claim(s) ({})", ids.size(), mode);
        final String publishedDate = Instant.now(utcClock).toString();
        LocalDateTime now = LocalDateTime.now(utcClock);
        String filename = snapshotFilename(exportFilenamePrefix, extractDate);
        Path snapshotFile = createSnapshotFile();
        try {
            List<SdpClaimSnapshotEntity> changed = writeSnapshotFile(
                snapshotFile, ids, extractDate, publishedDate, now, mode);
            persistExport(mode, filename, snapshotFile, changed);
            log.info("SDP claim snapshot export complete: {} record(s) -> {}", changed.size(), filename);
            return new ExportResult(filename, changed.size());
        } finally {
            deleteSnapshotFile(snapshotFile);
        }
    }

    private void persistExport(ExportMode mode,
                               String filename,
                               Path snapshotFile,
                               List<SdpClaimSnapshotEntity> changed) {
        if (changed.isEmpty()) {
            return;
        }
        blobUploader.orElseThrow(() -> new IllegalStateException(
                "SDP export requires sdp.export.upload-enabled=true"))
            .upload(filename, snapshotFile);
        if (mode == ExportMode.FULL) {
            sdpClaimSnapshotJdbcRepository.replaceAllSnapshots(changed);
        } else {
            sdpClaimSnapshotJdbcRepository.upsertSnapshots(changed);
        }
    }

    private String snapshotFilename(String exportFilenamePrefix, String extractDate) {
        return exportFilenamePrefix + extractDate + JSON_EXTENSION;
    }

    private List<SdpClaimSnapshotEntity> writeSnapshotFile(Path snapshotFile,
                                                           List<UUID> ids,
                                                           String extractDate,
                                                           String publishedDate,
                                                           LocalDateTime now,
                                                           ExportMode mode) {
        try (OutputStream out = Files.newOutputStream(snapshotFile);
             JsonGenerator generator = objectMapper.getFactory().createGenerator(out)) {
            claimSnapshotFileWriter.writeStartArray(generator);
            List<SdpClaimSnapshotEntity> changed = new ArrayList<>();
            for (int i = 0; i < ids.size(); i += EXPORT_CHUNK_SIZE) {
                List<UUID> chunk = ids.subList(i, Math.min(i + EXPORT_CHUNK_SIZE, ids.size()));
                List<SdpClaimSnapshotHeader> headers = sdpClaimSnapshotJdbcRepository.findHeadersByClaimId(chunk);
                Map<UUID, List<SdpClaimSnapshotParty>> parties = groupByClaimId(
                    sdpClaimSnapshotJdbcRepository.findPartiesByClaimId(chunk), SdpClaimSnapshotParty::claimId);
                Map<UUID, List<SdpClaimSnapshotPayment>> payments = groupByClaimId(
                    sdpClaimSnapshotJdbcRepository.findPaymentsByClaimId(chunk), SdpClaimSnapshotPayment::claimId);
                Map<UUID, List<SdpClaimSnapshotGround>> grounds = groupByClaimId(
                    sdpClaimSnapshotJdbcRepository.findGroundsByClaimId(chunk), SdpClaimSnapshotGround::claimId);
                Map<UUID, List<SdpClaimSnapshotResponse>> responses = groupByClaimId(
                    sdpClaimSnapshotJdbcRepository.findResponsesByClaimId(chunk), SdpClaimSnapshotResponse::claimId);
                for (SdpClaimSnapshotHeader header : headers) {
                    writeClaim(
                        header,
                        parties.getOrDefault(header.claimId(), List.of()),
                        payments.getOrDefault(header.claimId(), List.of()),
                        grounds.getOrDefault(header.claimId(), List.of()),
                        responses.getOrDefault(header.claimId(), List.of()),
                        extractDate,
                        publishedDate,
                        now,
                        generator,
                        changed,
                        mode
                    );
                }
                log.info(
                    "SDP claim snapshot export progress: {}/{} claim(s)",
                    Math.min(i + EXPORT_CHUNK_SIZE, ids.size()),
                    ids.size()
                );
            }
            claimSnapshotFileWriter.finishArray(generator);
            return changed;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to write SDP claim snapshot", e);
        }
    }

    private void writeClaim(SdpClaimSnapshotHeader header,
                                List<SdpClaimSnapshotParty> parties,
                                List<SdpClaimSnapshotPayment> payments,
                                List<SdpClaimSnapshotGround> grounds,
                                List<SdpClaimSnapshotResponse> responses,
                                String extractDate,
                                String publishedDate,
                                LocalDateTime now,
                                JsonGenerator generator,
                                List<SdpClaimSnapshotEntity> changed,
                                ExportMode mode) throws IOException {
        ClaimSnapshotRecord snapshotRecord = mapClaim(header, parties, payments, grounds, responses,
            extractDate, publishedDate);
        int version = mode.nextSnapshotVersion(header.snapshotVersion());
        changed.add(SdpClaimSnapshotEntity.builder()
            .claimId(header.claimId())
            .snapshotVersion(version)
            .exportedAt(now)
            .build());
        snapshotRecord.getClaim().setSnapshotVersion(version);
        claimSnapshotFileWriter.writeRecord(generator, snapshotRecord);
    }

    private static Path createSnapshotFile() {
        try {
            return Files.createTempFile(
                "sdp-claim-snapshot-",
                JSON_EXTENSION,
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------"))
            );
        } catch (IOException e) {
            throw new IllegalStateException("Failed to create SDP claim snapshot file", e);
        }
    }

    private void deleteSnapshotFile(Path snapshotFile) {
        try {
            Files.deleteIfExists(snapshotFile);
        } catch (IOException e) {
            log.warn("Failed to delete SDP claim snapshot temp file {}", snapshotFile, e);
        }
    }

    private ClaimSnapshotRecord mapClaim(SdpClaimSnapshotHeader header,
                                         List<SdpClaimSnapshotParty> parties,
                                         List<SdpClaimSnapshotPayment> payments,
                                         List<SdpClaimSnapshotGround> grounds,
                                         List<SdpClaimSnapshotResponse> responses,
                                         String extractDate,
                                         String publishedDate) {
        SnapshotDimensions dimensions = claimSnapshotMapper.mapDimensions(
            header.claimantType(),
            header.againstTrespassers(),
            header.languageUsed(),
            header.tenancyType(),
            header.caseManagementLocation() != null ? String.valueOf(header.caseManagementLocation()) : null,
            header.legislativeCountry()
        );
        dimensions.setPropertyAddress(claimSnapshotMapper.mapPropertyAddress(
            header.addressLine1(),
            header.addressLine2(),
            header.addressLine3(),
            header.postTown(),
            header.county(),
            header.country(),
            header.postcode()
        ));

        SnapshotMilestones milestones = claimSnapshotMapper.mapMilestones(
            header.servingMethod(),
            header.noticeDate() != null ? header.noticeDate().toString() : null,
            formatDateTime(header.claimSubmittedDate()),
            formatDateTime(header.claimIssuedDate()),
            formatDateTime(firstPaidFeeDate(payments))
        );

        return claimSnapshotMapper.mapRecord(
            environment,
            extractDate,
            UUID.randomUUID().toString(),
            publishedDate,
            ClaimSnapshot.builder()
                .claimReference(formatClaimReference(header.caseReference()))
                .snapshotVersion(0)
                .recordedDate(formatDateTime(header.claimSubmittedDate()))
                .dimensions(dimensions)
                .milestones(milestones)
                .parties(mapParties(parties, header.claimantType(), header.languageUsed(), responses))
                .requestedFees(mapRequestedFees(payments))
                .grounds(mapGrounds(grounds))
                .responses(mapResponses(responses))
                .build()
        );
    }

    private List<SnapshotParty> mapParties(List<SdpClaimSnapshotParty> parties, String claimantType,
                                          String claimLanguage, List<SdpClaimSnapshotResponse> responses) {
        if (parties == null || parties.isEmpty()) {
            return List.of();
        }
        Map<UUID, String> responseLanguages = responseLanguagesByParty(responses);
        List<SnapshotParty> mapped = new ArrayList<>();
        for (SdpClaimSnapshotParty party : parties) {
            if (party.partyId() == null) {
                continue;
            }
            mapped.add(claimSnapshotMapper.mapParty(
                party.partyId().toString(),
                party.role(),
                claimantType,
                party.represented(),
                PartyRole.CLAIMANT.name().equals(party.role())
                    ? claimLanguage
                    : responseLanguages.get(party.partyId())
            ));
        }
        return mapped;
    }

    private static Map<UUID, String> responseLanguagesByParty(List<SdpClaimSnapshotResponse> responses) {
        return responses.stream()
            .filter(response -> response.partyId() != null && response.languageUsed() != null)
            .collect(Collectors.toMap(SdpClaimSnapshotResponse::partyId, SdpClaimSnapshotResponse::languageUsed));
    }

    private List<SnapshotRequestedFee> mapRequestedFees(List<SdpClaimSnapshotPayment> payments) {
        if (payments == null || payments.isEmpty()) {
            return List.of();
        }
        List<SnapshotRequestedFee> mapped = new ArrayList<>();
        for (SdpClaimSnapshotPayment payment : payments) {
            mapped.add(claimSnapshotMapper.mapRequestedFee(payment, formatDateTime(payment.requestDate())));
        }
        return mapped;
    }

    private List<SnapshotGround> mapGrounds(List<SdpClaimSnapshotGround> grounds) {
        if (grounds == null || grounds.isEmpty()) {
            return List.of();
        }
        List<SnapshotGround> mapped = new ArrayList<>();
        for (SdpClaimSnapshotGround ground : grounds) {
            mapped.add(claimSnapshotMapper.mapGround(
                ground.code(),
                ground.description(),
                ground.category()
            ));
        }
        return mapped;
    }

    private List<SnapshotResponse> mapResponses(List<SdpClaimSnapshotResponse> responses) {
        if (responses == null || responses.isEmpty()) {
            return List.of();
        }
        List<SnapshotResponse> mapped = new ArrayList<>();
        for (SdpClaimSnapshotResponse response : responses) {
            mapped.add(claimSnapshotMapper.mapResponse(
                response.responseId() != null ? response.responseId().toString() : null,
                response.partyId() != null ? response.partyId().toString() : null,
                response.makeCounterClaim(),
                formatDateTime(response.responseSubmittedDate())
            ));
        }
        return mapped;
    }

    private static LocalDateTime firstPaidFeeDate(List<SdpClaimSnapshotPayment> payments) {
        if (payments == null) {
            return null;
        }
        return payments.stream()
            .filter(payment -> PaymentStatus.PAID.name().equals(payment.paymentStatus()))
            .map(SdpClaimSnapshotPayment::requestDate)
            .filter(Objects::nonNull)
            .min(LocalDateTime::compareTo)
            .orElse(null);
    }

    private static <T> Map<UUID, List<T>> groupByClaimId(List<T> values, Function<T, UUID> claimId) {
        return values.stream().collect(Collectors.groupingBy(claimId));
    }

    private static String formatDateTime(LocalDateTime dateTime) {
        return dateTime == null ? null : dateTime.toInstant(ZoneOffset.UTC).toString();
    }

    private static String formatClaimReference(Long caseReference) {
        return caseReference == null ? null : String.format("%016d", caseReference);
    }
}
