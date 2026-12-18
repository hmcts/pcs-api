package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingNoticeWording;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.BaseCaseFlag;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingNoticePartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.model.HearingNoticeTaskData;
import uk.gov.hmcts.reform.pcs.ccd.repository.HearingRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseFlagService;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseReferenceFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimActivityLogService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentNameService;
import uk.gov.hmcts.reform.pcs.ccd.service.form.DefenceCorrespondenceAddressResolver;
import uk.gov.hmcts.reform.pcs.ccd.service.form.RecipientAddressResolver;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.document.model.hearingnotice.HearingChangeNoticePayload;
import uk.gov.hmcts.reform.pcs.document.model.hearingnotice.HearingNoticePayload;
import uk.gov.hmcts.reform.pcs.location.model.CourtVenue;
import uk.gov.hmcts.reform.pcs.location.service.LocationReferenceService;
import uk.gov.hmcts.reform.pcs.notify.service.NotificationService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static uk.gov.hmcts.reform.pcs.ccd.service.form.FormFieldFormatter.formatLongDateWelsh;
import static uk.gov.hmcts.reform.pcs.ccd.service.form.FormFieldFormatter.formatOrdinalDate;
import static uk.gov.hmcts.reform.pcs.ccd.service.form.FormFieldFormatter.formatShortTime;
import static uk.gov.hmcts.reform.pcs.ccd.service.form.PartyDisplayMapper.partiesByRole;

/**
 * Database side of the notice of hearing and the hearing change notice, kept to two short transactions so no
 * connection is held while the notices are generated. Recipients are every claimant and defendant, or only the
 * selected parties for a without-notice hearing.
 */
@Service
public class HearingNoticePersistenceService {

    private static final String OUTPUT_FILENAME_FORMAT = "Notice of hearing %d";
    private static final String CHANGE_FILENAME_FORMAT = "Hearing change notice %d";
    private static final Pattern NOTICE_NUMBER_IN_FILENAME =
        Pattern.compile("^(?:Notice of hearing|Hearing change notice) (\\d+)(?:[ .].*)?$");
    static final String NEXT_STEPS_RELISTED = "The hearing will now take place on %s at %s at %s.";
    static final String NEXT_STEPS_RELISTED_WELSH = "Bydd y gwrandawiad nawr yn cael ei gynnal ar %s am %s yn %s.";
    private static final String WELSH_FILENAME_SUFFIX = " Welsh";

    private final HearingRepository hearingRepository;
    private final LocationReferenceService locationReferenceService;
    private final DocumentImportService documentImportService;
    private final DocumentNameService documentNameService;
    private final ClaimActivityLogService claimActivityLogService;
    private final CaseReferenceFormatter caseReferenceFormatter;
    private final RecipientAddressResolver recipientAddressResolver;
    private final DefenceCorrespondenceAddressResolver defenceCorrespondenceAddressResolver;
    private final AddressMapper addressMapper;
    private final NotificationService notificationService;
    private final String portalUrl;

    public HearingNoticePersistenceService(HearingRepository hearingRepository,
                                           LocationReferenceService locationReferenceService,
                                           DocumentImportService documentImportService,
                                           DocumentNameService documentNameService,
                                           ClaimActivityLogService claimActivityLogService,
                                           CaseReferenceFormatter caseReferenceFormatter,
                                           RecipientAddressResolver recipientAddressResolver,
                                           DefenceCorrespondenceAddressResolver defenceCorrespondenceAddressResolver,
                                           AddressMapper addressMapper,
                                           NotificationService notificationService,
                                           @Value("${frontend.url}") String portalUrl) {
        this.hearingRepository = hearingRepository;
        this.locationReferenceService = locationReferenceService;
        this.documentImportService = documentImportService;
        this.documentNameService = documentNameService;
        this.claimActivityLogService = claimActivityLogService;
        this.caseReferenceFormatter = caseReferenceFormatter;
        this.recipientAddressResolver = recipientAddressResolver;
        this.defenceCorrespondenceAddressResolver = defenceCorrespondenceAddressResolver;
        this.addressMapper = addressMapper;
        this.notificationService = notificationService;
        this.portalUrl = portalUrl;
    }

    /**
     * Builds the data needed to generate one notice per recipient, or none when the task no longer describes the
     * hearing: it doesn't issue a notice, has been cancelled, or has been given a later notice number. A hearing
     * change notice is built from the listing and recipients fixed when staff changed the hearing. Recipients
     * already sent this notice, by an earlier run of the same task, are left out.
     */
    @Transactional(readOnly = true)
    public List<HearingNoticeRenderContext> buildNoticeContexts(HearingNoticeTaskData task) {
        HearingEntity hearing = loadHearing(task.getHearingId());
        if (!describesHearing(task, hearing)) {
            return List.of();
        }
        PcsCaseEntity pcsCase = hearing.getPcsCase();
        CourtVenue court = resolveCourt(pcsCase);
        ClaimEntity claim = pcsCase.getMainClaim();
        List<PartyEntity> claimants = partiesByRole(claim, PartyRole.CLAIMANT);
        List<PartyEntity> defendants = partiesByRole(claim, PartyRole.DEFENDANT);
        String allClaimantNames = joinNames(claimants);
        String allDefendantNames = joinNames(defendants);
        String filenamePrefix = (task.isChangeNotice() ? CHANGE_FILENAME_FORMAT : OUTPUT_FILENAME_FORMAT)
            .formatted(hearing.getNoticeNumber());

        List<HearingNoticeRenderContext> contexts = new ArrayList<>();
        for (PartyEntity recipient : resolveRecipients(task, hearing, claimants, defendants)) {
            if (alreadyIssued(task, hearing, recipient)) {
                continue;
            }
            boolean isClaimant = claimants.contains(recipient);
            boolean welsh = needsWelsh(pcsCase, recipient);
            String courtName = welsh ? welshCourtName(court) : court.courtName();
            String recipientName = recipientAddressResolver.resolveDisplayName(recipient);
            // The recipient alone on their own side of the heading, every party on the other side.
            String claimantName = isClaimant ? recipientName : allClaimantNames;
            String defendantName = isClaimant ? allDefendantNames : recipientName;
            HearingNoticePayload.HearingNoticePayloadBuilder<?, ?> payload = task.isChangeNotice()
                ? changePayload(task, hearing, courtName, welsh) : HearingNoticePayload.builder()
                    .hearingTime(formatShortTime(hearing.getHearingDate()))
                    .hearingDate(formatDate(hearing.getHearingDate().toLocalDate(), welsh));
            addRecipientAndCase(payload, pcsCase, resolveRecipientAddress(pcsCase, recipient, isClaimant),
                recipientName, claimantName, defendantName, courtName);
            String filename = documentNameService.appendPartyPostfix(
                welsh ? filenamePrefix + WELSH_FILENAME_SUFFIX : filenamePrefix, claim, recipient.getId());
            contexts.add(new HearingNoticeRenderContext(recipient.getId(), payload.build(), filename,
                templateId(task, hearing, welsh), hearing.getHearingDate()));
        }
        return contexts;
    }

    /**
     * Adds each generated notice to the case file, linked to the hearing and its recipient, then queues an email
     * to each recipient. Emails are only queued here, once every notice has been generated, so a failed attempt
     * emails nobody. Nothing is attached if staff cancelled the hearing, renumbered its notice or moved it from
     * the date the notices were built for while they were generated; the edit schedules its own notice.
     *
     * @return the recipients whose notice was attached
     */
    @Transactional
    public Set<UUID> attachNoticesAndQueueEmails(HearingNoticeTaskData task, LocalDateTime renderedHearingDate,
                                                 Map<UUID, String> documentUrlsByPartyId) {
        HearingEntity hearing = loadHearing(task.getHearingId());
        if (!describesHearing(task, hearing) || !hearing.getHearingDate().equals(renderedHearingDate)) {
            return Set.of();
        }
        PcsCaseEntity pcsCase = hearing.getPcsCase();
        ClaimEntity claim = pcsCase.getMainClaim();
        List<PartyEntity> claimants = partiesByRole(claim, PartyRole.CLAIMANT);
        List<PartyEntity> recipients = resolveRecipients(task, hearing, claimants,
            partiesByRole(claim, PartyRole.DEFENDANT))
            .stream()
            .filter(recipient -> documentUrlsByPartyId.containsKey(recipient.getId()))
            .filter(recipient -> !alreadyIssued(task, hearing, recipient))
            .toList();

        for (PartyEntity recipient : recipients) {
            DocumentEntity notice = documentImportService.addDocumentToCase(
                pcsCase, documentUrlsByPartyId.get(recipient.getId()), CaseFileCategory.ORDERS_AND_NOTICE_OF_HEARINGS);
            notice.setType(documentType(task));
            notice.setParty(recipient);
            hearing.addNoticeDocument(notice);
            claimActivityLogService.logGenerationSuccess(pcsCase, recipient);
            PartyRole role = claimants.contains(recipient) ? PartyRole.CLAIMANT : PartyRole.DEFENDANT;
            boolean welsh = needsWelsh(pcsCase, recipient);
            if (task.isChangeNotice()) {
                notificationService.sendHearingChangeNoticeEmail(pcsCase, recipient, role, welsh);
            } else {
                notificationService.sendHearingNoticeEmail(pcsCase, recipient, role, welsh);
            }
        }
        return recipients.stream().map(PartyEntity::getId).collect(Collectors.toSet());
    }

    public static DocumentType documentType(HearingNoticeTaskData task) {
        return task.isChangeNotice() ? DocumentType.HEARING_CHANGE_NOTICE : DocumentType.NOTICE_OF_HEARING;
    }

    // A task written before notice numbers were recorded is for whatever the hearing's notice now is.
    private static boolean describesHearing(HearingNoticeTaskData task, HearingEntity hearing) {
        if (hearing.getIssueNotice() != VerticalYesNo.YES
            || task.getNoticeNumber() != null && !task.getNoticeNumber().equals(hearing.getNoticeNumber())) {
            return false;
        }
        return !Boolean.TRUE.equals(hearing.getCancelled());
    }

    // A job without a notice number was scheduled with change notices off, and runs as it did before them.
    private static boolean alreadyIssued(HearingNoticeTaskData task, HearingEntity hearing, PartyEntity recipient) {
        if (task.getNoticeNumber() == null) {
            return false;
        }
        DocumentType type = documentType(task);
        return hearing.getNoticeDocuments().stream()
            .filter(document -> document.getType() == type)
            .filter(document -> document.getParty() != null && recipient.getId().equals(document.getParty().getId()))
            .map(document -> noticeNumberOf(document.getFileName()))
            .anyMatch(number -> number.isPresent() && Objects.equals(number.getAsInt(), hearing.getNoticeNumber()));
    }

    private HearingChangeNoticePayload.HearingChangeNoticePayloadBuilder<?, ?> changePayload(
        HearingNoticeTaskData task, HearingEntity hearing, String courtName, boolean welsh) {
        LocalDateTime original = Objects.requireNonNull(task.getOriginalHearingDate(), "original hearing date");
        return HearingChangeNoticePayload.builder()
            .hearingTime(formatShortTime(original))
            .hearingDate(formatDate(original.toLocalDate(), welsh))
            .hearingChange(welsh ? task.getChange().getWelshWording() : task.getChange().getWording())
            .nextSteps((welsh ? NEXT_STEPS_RELISTED_WELSH : NEXT_STEPS_RELISTED).formatted(
                formatDate(hearing.getHearingDate().toLocalDate(), welsh),
                formatShortTime(hearing.getHearingDate()), courtName));
    }

    /**
     * Whether a party's notice, and the email telling them about it, is in Welsh: they, or everyone on the case,
     * have an active Welsh communications flag.
     */
    static boolean needsWelsh(PcsCaseEntity pcsCase, PartyEntity party) {
        return hasActiveWelshFlag(pcsCase.getCaseFlags()) || hasActiveWelshFlag(party.getDefendantFlags());
    }

    private static boolean hasActiveWelshFlag(List<? extends BaseCaseFlag> flags) {
        return flags != null && flags.stream().anyMatch(CaseFlagService::isActiveWelshCommunicationsFlag);
    }

    private static String formatDate(LocalDate date, boolean welsh) {
        return welsh ? formatLongDateWelsh(date) : formatOrdinalDate(date);
    }

    private static String templateId(HearingNoticeTaskData task, HearingEntity hearing, boolean welsh) {
        if (task.isChangeNotice()) {
            return welsh ? HearingNoticeDocumentGenerator.WELSH_CHANGE_TEMPLATE_ID
                : HearingNoticeDocumentGenerator.CHANGE_TEMPLATE_ID;
        }
        HearingNoticeWording wording = hearing.getNoticeWording();
        if (wording == null) {
            return welsh
                ? HearingNoticeDocumentGenerator.WELSH_TEMPLATE_ID : HearingNoticeDocumentGenerator.TEMPLATE_ID;
        }
        return welsh ? wording.getWelshTemplateId() : wording.getTemplateId();
    }

    // The court's Welsh name, or its English name where reference data has no Welsh one.
    private static String welshCourtName(CourtVenue court) {
        return StringUtils.isNotBlank(court.welshCourtName()) ? court.welshCourtName() : court.courtName();
    }

    /** The notice number a generated notice was issued under, read back from the filename it was given. */
    public static OptionalInt noticeNumberOf(String filename) {
        if (filename == null) {
            return OptionalInt.empty();
        }
        Matcher matcher = NOTICE_NUMBER_IN_FILENAME.matcher(filename);
        return matcher.matches() ? OptionalInt.of(Integer.parseInt(matcher.group(1))) : OptionalInt.empty();
    }

    @Transactional(readOnly = true)
    public long caseReference(Integer hearingId) {
        return loadHearing(hearingId).getPcsCase().getCaseReference();
    }

    private HearingEntity loadHearing(Integer hearingId) {
        return hearingRepository.findById(hearingId)
            .orElseThrow(() -> new IllegalStateException("No hearing found for id: " + hearingId));
    }

    private CourtVenue resolveCourt(PcsCaseEntity pcsCase) {
        Integer baseLocation = pcsCase.getBaseLocation();
        if (baseLocation == null) {
            throw new IllegalStateException(
                "No base location for case " + pcsCase.getCaseReference() + "; cannot generate notice of hearing");
        }
        List<CourtVenue> courtVenues = locationReferenceService.getCourtVenues(List.of(baseLocation));
        if (courtVenues == null || courtVenues.isEmpty()) {
            throw new IllegalStateException(
                "No court venue found for base location " + baseLocation + " on case "
                    + pcsCase.getCaseReference() + "; cannot generate notice of hearing");
        }
        return courtVenues.getFirst();
    }

    // A hearing change notice goes to the parties fixed when the hearing changed. Otherwise a without-notice hearing
    // goes only to the parties selected on it, and any other hearing to every claimant and defendant.
    private List<PartyEntity> resolveRecipients(HearingNoticeTaskData task, HearingEntity hearing,
                                                List<PartyEntity> claimants, List<PartyEntity> defendants) {
        List<PartyEntity> allParties = new ArrayList<>(claimants);
        allParties.addAll(defendants);
        List<UUID> selected = task.getRecipientPartyIds();
        if (selected != null) {
            return allParties.stream().filter(party -> selected.contains(party.getId())).toList();
        }
        if (task.isChangeNotice()) {
            return allParties;
        }
        if (hearing.getIsWithoutNotice() == VerticalYesNo.YES) {
            return hearing.getHearingNoticeParties().stream()
                .map(HearingNoticePartyEntity::getParty)
                .filter(party -> !party.isRemoved())
                .toList();
        }
        return allParties;
    }

    private void addRecipientAndCase(HearingNoticePayload.HearingNoticePayloadBuilder<?, ?> payload,
                                     PcsCaseEntity pcsCase, AddressUK address, String recipientName,
                                     String claimantName, String defendantName, String courtName) {
        payload
            .recipientName(recipientName)
            .recipientAddressLine1(address == null ? null : address.getAddressLine1())
            .recipientAddressLine2(address == null ? null : address.getAddressLine2())
            .recipientAddressLine3(address == null ? null : address.getAddressLine3())
            .recipientPostTown(address == null ? null : address.getPostTown())
            .recipientCounty(address == null ? null : address.getCounty())
            .recipientPostcode(address == null ? null : address.getPostCode())
            .hasAddressLine2(address != null && StringUtils.isNotBlank(address.getAddressLine2()))
            .hasAddressLine3(address != null && StringUtils.isNotBlank(address.getAddressLine3()))
            .hasCounty(address != null && StringUtils.isNotBlank(address.getCounty()))
            .courtName(courtName)
            .caseReference(caseReferenceFormatter.formatCaseReferenceWithDashes(pcsCase.getCaseReference()))
            .claimantName(claimantName)
            .defendantName(defendantName)
            .url(portalUrl);
    }

    private AddressUK resolveRecipientAddress(PcsCaseEntity pcsCase, PartyEntity recipient, boolean isClaimant) {
        if (!isClaimant) {
            return defenceCorrespondenceAddressResolver.resolveCorrespondenceAddress(
                recipient, pcsCase.getPropertyAddress());
        }
        AddressEntity address = recipientAddressResolver.resolvePostalAddress(
            recipient, PartyRole.CLAIMANT, pcsCase.getPropertyAddress());
        return address == null ? null : addressMapper.toAddressUK(address);
    }

    private String joinNames(List<PartyEntity> parties) {
        return String.join(", ", parties.stream().map(recipientAddressResolver::resolveDisplayName).toList());
    }
}
