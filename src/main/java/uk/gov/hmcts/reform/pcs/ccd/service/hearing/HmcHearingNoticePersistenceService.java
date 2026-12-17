package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.HearingNoticeIssuedDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingNoticePartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingRequirementsEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.PlannedHearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.PlannedHearingScheduleEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.ClaimPartyContactDetailsEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.ClaimPartyOrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.OrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.model.HmcHearingNoticeTaskData;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimActivityLogRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.HearingRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.HearingRequirementsRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PlannedHearingRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.legalrepresentative.ClaimPartyContactDetailsRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseFlagService;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseReferenceFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimActivityLogService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentNameService;
import uk.gov.hmcts.reform.pcs.ccd.service.form.DefenceCorrespondenceAddressResolver;
import uk.gov.hmcts.reform.pcs.ccd.service.form.RecipientAddressResolver;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.document.model.hearingnotice.HmcHearingNoticeDay;
import uk.gov.hmcts.reform.pcs.document.model.hearingnotice.HmcHearingNoticePayload;
import uk.gov.hmcts.reform.pcs.location.model.CourtVenue;
import uk.gov.hmcts.reform.pcs.location.service.LocationReferenceService;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static uk.gov.hmcts.reform.pcs.ccd.service.form.FormFieldFormatter.formatLongDate;
import static uk.gov.hmcts.reform.pcs.ccd.service.form.FormFieldFormatter.formatLongDateWelsh;
import static uk.gov.hmcts.reform.pcs.ccd.service.form.FormFieldFormatter.formatShortTime;
import static uk.gov.hmcts.reform.pcs.ccd.service.form.PartyDisplayMapper.partiesByRole;
import static uk.gov.hmcts.reform.pcs.ccd.service.hearing.HearingNoticeDocumentGenerator.HMC_TEMPLATE_ID;
import static uk.gov.hmcts.reform.pcs.ccd.service.hearing.HearingNoticeDocumentGenerator.HMC_WELSH_TEMPLATE_ID;
import static uk.gov.hmcts.reform.pcs.config.ClockConfiguration.UK_ZONE_ID;

/**
 * Database side of the new hearing notice issued when List Assist lists a hearing requested through HMC, kept to
 * two short transactions so no connection is held while the notices are generated. The hearing is read from what
 * was saved when HMC said it changed (HDPI-10300), so every hearing day is on the notice, not only the first.
 *
 * <p>Recipients are every claimant and defendant, or only the selected parties for a without-notice hearing. Each
 * notice is linked to its recipient, so the case file view shows it only to that party, their legal representative
 * and staff. A recipient with the Welsh communications flag gets the notice in Welsh instead of English (AC03).
 */
@Slf4j
@Service
public class HmcHearingNoticePersistenceService {

    static final String FILENAME_FORMAT = "Hearing Notice %d";
    static final String WELSH_FILENAME_FORMAT = "Hearing Notice %d Welsh";
    static final String COURT_HEADING = "Court";
    static final String WELSH_COURT_HEADING = "Llys";
    static final String HYBRID_CHANNEL = "Hybrid";
    static final String WELSH_HYBRID_CHANNEL = "Cymysg";
    static final String THE_OCCUPIER = "The occupier";
    static final String WELSH_THE_OCCUPIER = "Y meddiannydd";
    static final String WELSH_PERSONS_UNKNOWN = "Unigolion anhysbys";
    static final String AND_OTHERS = " and Others";
    static final String WELSH_AND_OTHERS = " ac Eraill";
    static final String HEARING_TYPE = "hearing type";
    static final String HEARING_METHOD = "hearing method";
    static final String HEARING_PRIORITY = "hearing priority";
    static final String HEARING_DATE = "hearing date";
    static final String HEARING_TIME = "hearing time";
    static final String HEARING_DURATION = "hearing duration";
    static final String HEARING_VENUE = "hearing venue";
    private static final String LISTED_HMC_STATUS = "LISTED";
    private static final String FIXED_LISTING_STATUS = "FIXED";

    private final HearingRepository hearingRepository;
    private final HearingRequirementsRepository hearingRequirementsRepository;
    private final PlannedHearingRepository plannedHearingRepository;
    private final ClaimPartyContactDetailsRepository claimPartyContactDetailsRepository;
    private final LocationReferenceService locationReferenceService;
    private final DocumentImportService documentImportService;
    private final DocumentNameService documentNameService;
    private final ClaimActivityLogService claimActivityLogService;
    private final ClaimActivityLogRepository claimActivityLogRepository;
    private final CaseFlagService caseFlagService;
    private final CaseReferenceFormatter caseReferenceFormatter;
    private final RecipientAddressResolver recipientAddressResolver;
    private final DefenceCorrespondenceAddressResolver defenceCorrespondenceAddressResolver;
    private final AddressMapper addressMapper;
    private final DurationFormatter durationFormatter;
    private final Clock ukClock;

    public HmcHearingNoticePersistenceService(HearingRepository hearingRepository,
                                              HearingRequirementsRepository hearingRequirementsRepository,
                                              PlannedHearingRepository plannedHearingRepository,
                                              ClaimPartyContactDetailsRepository claimPartyContactDetailsRepository,
                                              LocationReferenceService locationReferenceService,
                                              DocumentImportService documentImportService,
                                              DocumentNameService documentNameService,
                                              ClaimActivityLogService claimActivityLogService,
                                              ClaimActivityLogRepository claimActivityLogRepository,
                                              CaseFlagService caseFlagService,
                                              CaseReferenceFormatter caseReferenceFormatter,
                                              RecipientAddressResolver recipientAddressResolver,
                                              DefenceCorrespondenceAddressResolver
                                                  defenceCorrespondenceAddressResolver,
                                              AddressMapper addressMapper,
                                              DurationFormatter durationFormatter,
                                              @Qualifier("ukClock") Clock ukClock) {
        this.hearingRepository = hearingRepository;
        this.hearingRequirementsRepository = hearingRequirementsRepository;
        this.plannedHearingRepository = plannedHearingRepository;
        this.claimPartyContactDetailsRepository = claimPartyContactDetailsRepository;
        this.locationReferenceService = locationReferenceService;
        this.documentImportService = documentImportService;
        this.documentNameService = documentNameService;
        this.claimActivityLogService = claimActivityLogService;
        this.claimActivityLogRepository = claimActivityLogRepository;
        this.caseFlagService = caseFlagService;
        this.caseReferenceFormatter = caseReferenceFormatter;
        this.recipientAddressResolver = recipientAddressResolver;
        this.defenceCorrespondenceAddressResolver = defenceCorrespondenceAddressResolver;
        this.addressMapper = addressMapper;
        this.durationFormatter = durationFormatter;
        this.ukClock = ukClock;
    }

    /**
     * Builds the data needed to generate one notice per recipient, or none when the task no longer describes the
     * hearing (HMC has since amended the request, or the hearing is no longer listed and fixed) or its notice was
     * already issued (AC08). The notice takes the case's next notice number.
     *
     * @throws MissingHearingDataException when mandatory hearing data is missing, so the task retries
     */
    @Transactional(readOnly = true)
    public List<HmcHearingNoticeRenderContext> buildNoticeContexts(HmcHearingNoticeTaskData task) {
        HearingEntity hearing = loadHearing(task);
        HearingRequirementsEntity requirements = hearingRequirementsRepository
            .findFirstByHearingOrderByHmcHearingRequestVersionDesc(hearing).orElse(null);
        PlannedHearingEntity plannedHearing = plannedHearingRepository
            .findFirstByHearingOrderByPcsPlannedHearingVersionDesc(hearing).orElse(null);
        if (!describesHearing(task, hearing, requirements, plannedHearing) || alreadyIssued(task, hearing)) {
            return List.of();
        }

        List<String> missing = missingData(task, requirements, plannedHearing);
        if (!missing.isEmpty()) {
            throw new MissingHearingDataException(task.getHmcHearingId(), task.getCaseReference(), missing);
        }
        List<PlannedHearingScheduleEntity> days = plannedHearing.getSchedule().stream()
            .sorted(Comparator.comparing(PlannedHearingScheduleEntity::getPlannedStartDatetime))
            .toList();
        Map<String, CourtVenue> venues = loadVenues(task, days);

        PcsCaseEntity pcsCase = hearing.getPcsCase();
        ClaimEntity claim = pcsCase.getMainClaim();
        List<PartyEntity> claimants = partiesByRole(claim, PartyRole.CLAIMANT);
        List<PartyEntity> defendants = partiesByRole(claim, PartyRole.DEFENDANT);
        int noticeNumber = nextNoticeNumber(pcsCase);

        // Built at most once per language, and only for a language a recipient needs (AC03)
        Map<Boolean, NoticeText> textsByWelsh = new HashMap<>();
        List<HmcHearingNoticeRenderContext> contexts = new ArrayList<>();
        for (PartyEntity recipient : resolveRecipients(hearing, claimants, defendants)) {
            boolean welshRecipient = hasWelshCommunicationsFlag(recipient);
            NoticeText text = textsByWelsh.computeIfAbsent(welshRecipient,
                welsh -> noticeText(task, welsh, requirements, days, venues, claimants, defendants, noticeNumber));
            Addressee addressee = addressee(pcsCase, claim, recipient, claimants.contains(recipient), welshRecipient);
            AddressUK address = addressee.address();
            HmcHearingNoticePayload payload = HmcHearingNoticePayload.builder()
                .recipientName(addressee.name())
                .hasLitigationFriend(addressee.litigationFriendName() != null)
                .litigationFriendName(addressee.litigationFriendName())
                .recipientAddressLine1(address == null ? null : address.getAddressLine1())
                .recipientAddressLine2(address == null ? null : address.getAddressLine2())
                .recipientAddressLine3(address == null ? null : address.getAddressLine3())
                .recipientPostTown(address == null ? null : address.getPostTown())
                .recipientCounty(address == null ? null : address.getCounty())
                .recipientPostcode(address == null ? null : address.getPostCode())
                .hasAddressLine2(address != null && StringUtils.isNotBlank(address.getAddressLine2()))
                .hasAddressLine3(address != null && StringUtils.isNotBlank(address.getAddressLine3()))
                .hasCounty(address != null && StringUtils.isNotBlank(address.getCounty()))
                .courtHeading(text.courtHeading())
                .courtShortName(text.courtShortName())
                .caseReference(caseReferenceFormatter.formatCaseReferenceWithDashes(pcsCase.getCaseReference()))
                .claimantName(text.claimantName())
                .defendantName(text.defendantName())
                .reference(addressee.reference())
                .issueDate(text.issueDate())
                .salutationName(addressee.salutationName())
                .hearingType(text.hearingType())
                .hearingChannel(text.hearingChannel())
                .hearingDays(text.hearingDays())
                .build();
            String filename = documentNameService.appendPartyPostfix(text.filenamePrefix(), claim, recipient.getId());
            contexts.add(new HmcHearingNoticeRenderContext(recipient.getId(), payload, text.templateId(), filename,
                noticeNumber));
        }
        return contexts;
    }

    /**
     * The parts of the notice that are the same for every recipient who reads it in the same language. The Welsh
     * notice (AC03) uses the Welsh value of each reference data item, falling back to the English one where MRD or
     * PCS has no Welsh value, and Welsh months and durations.
     */
    private NoticeText noticeText(HmcHearingNoticeTaskData task, boolean welsh,
                                  HearingRequirementsEntity requirements, List<PlannedHearingScheduleEntity> days,
                                  Map<String, CourtVenue> venues, List<PartyEntity> claimants,
                                  List<PartyEntity> defendants, int noticeNumber) {
        CourtVenue firstVenue = venues.get(days.getFirst().getPlannedHearingVenueKey());
        LocalDate today = LocalDate.now(ukClock);
        return new NoticeText(
            welsh ? HMC_WELSH_TEMPLATE_ID : HMC_TEMPLATE_ID,
            (welsh ? WELSH_FILENAME_FORMAT : FILENAME_FORMAT).formatted(noticeNumber),
            welsh ? WELSH_COURT_HEADING : COURT_HEADING,
            welsh ? StringUtils.firstNonBlank(firstVenue.welshExternalShortName(), firstVenue.externalShortName())
                : firstVenue.externalShortName(),
            claimants.isEmpty() ? null : recipientAddressResolver.resolveDisplayName(claimants.getFirst(), welsh),
            defendantName(defendants, welsh),
            welsh ? formatLongDateWelsh(today) : formatLongDate(today),
            hearingType(task, requirements.getHearingTypeKey(), welsh),
            hearingChannel(task, requirements.getHearingChannelKeys(), welsh),
            days.stream().map(day -> toNoticeDay(day, venues, welsh)).toList());
    }

    /**
     * Adds each generated notice to the case file's hearing documents, linked to the hearing and its recipient,
     * with an audit row for each (AC05), and records the hearing's notice number. Nothing is attached if HMC
     * amended or unlisted the hearing while the notices were generated; that change schedules its own task.
     *
     * @return the recipients whose notice was attached
     * @throws IllegalStateException when another notice took the notice number meanwhile, so the task retries
     */
    @Transactional
    public Set<UUID> attachNotices(HmcHearingNoticeTaskData task, int noticeNumber,
                                   Map<UUID, String> documentUrlsByPartyId) {
        HearingEntity hearing = loadHearing(task);
        HearingRequirementsEntity requirements = hearingRequirementsRepository
            .findFirstByHearingOrderByHmcHearingRequestVersionDesc(hearing).orElse(null);
        PlannedHearingEntity plannedHearing = plannedHearingRepository
            .findFirstByHearingOrderByPcsPlannedHearingVersionDesc(hearing).orElse(null);
        if (!describesHearing(task, hearing, requirements, plannedHearing)) {
            return Set.of();
        }
        PcsCaseEntity pcsCase = hearing.getPcsCase();
        if (nextNoticeNumber(pcsCase) != noticeNumber) {
            throw new IllegalStateException("Hearing Notice " + noticeNumber + " for hearing "
                + task.getHmcHearingId() + " on case " + task.getCaseReference() + " was issued meanwhile");
        }

        ClaimEntity claim = pcsCase.getMainClaim();
        List<PartyEntity> recipients = resolveRecipients(hearing, partiesByRole(claim, PartyRole.CLAIMANT),
            partiesByRole(claim, PartyRole.DEFENDANT))
            .stream()
            .filter(recipient -> documentUrlsByPartyId.containsKey(recipient.getId()))
            .toList();
        if (recipients.isEmpty()) {
            return Set.of();
        }

        hearing.setNoticeNumber(noticeNumber);
        for (PartyEntity recipient : recipients) {
            DocumentEntity notice = documentImportService.addDocumentToCase(
                pcsCase, documentUrlsByPartyId.get(recipient.getId()), CaseFileCategory.HEARING_DOCUMENTS);
            notice.setType(DocumentType.NOTICE_OF_HEARING);
            notice.setParty(recipient);
            hearing.addNoticeDocument(notice);
            recordAudit(task, noticeNumber, pcsCase, recipient, notice);
        }
        log.info("Attached Hearing Notice {} for hearing {} version {} on case {} to {} recipients", noticeNumber,
            task.getHmcHearingId(), task.getRequestVersion(), task.getCaseReference(), recipients.size());
        return recipients.stream().map(PartyEntity::getId).collect(Collectors.toSet());
    }

    // AC05: the activity log row is the audit record, committed with the notice it describes.
    private void recordAudit(HmcHearingNoticeTaskData task, int noticeNumber, PcsCaseEntity pcsCase,
                             PartyEntity recipient, DocumentEntity notice) {
        HearingNoticeIssuedDetails audit = new HearingNoticeIssuedDetails(task.getHmcHearingId(),
            task.getRequestVersion(), noticeNumber, notice.getDocumentId(), notice.getFileName(), ukClock.instant(),
            HearingNoticeIssuedDetails.DeliveryMethod.CASE_FILE_VIEW);
        claimActivityLogService.logGenerationSuccess(pcsCase, recipient, audit);
        log.info("Hearing notice issued: hearing {} version {} on case {}, document {} ({}), generated {}, "
                     + "delivered by {} to party {}", audit.hmcHearingId(), audit.requestVersion(),
                 task.getCaseReference(), audit.documentName(), audit.documentId(), audit.generatedAt(),
                 audit.deliveryMethod(), recipient.getId());
    }

    // AC08: a task that runs again for a request version whose notice was issued, such as one rescheduled by a
    // redelivered HMC message after the first completed, issues no second notice and calls no Docmosis.
    private boolean alreadyIssued(HmcHearingNoticeTaskData task, HearingEntity hearing) {
        if (task.getRequestVersion() == null || !claimActivityLogRepository.existsHearingNoticeIssued(
            hearing.getPcsCase().getId(), task.getHmcHearingId(), task.getRequestVersion())) {
            return false;
        }
        log.info("No hearing notice for hearing {} version {} on case {}: its notice was already issued",
                 task.getHmcHearingId(), task.getRequestVersion(), task.getCaseReference());
        return true;
    }

    private HearingEntity loadHearing(HmcHearingNoticeTaskData task) {
        return hearingRepository.findByHmcHearingId(task.getHmcHearingId())
            .orElseThrow(() -> new IllegalStateException("No hearing found for HMC hearing "
                + task.getHmcHearingId() + " on case " + task.getCaseReference()));
    }

    // The task is for a listing that has gone when HMC has since saved a later request version, or the hearing is
    // no longer listed and fixed (AC06). A listing not saved at all is missing data, not gone.
    private static boolean describesHearing(HmcHearingNoticeTaskData task, HearingEntity hearing,
                                            HearingRequirementsEntity requirements,
                                            PlannedHearingEntity plannedHearing) {
        if (requirements != null && task.getRequestVersion() != null
            && requirements.getHmcHearingRequestVersion() > task.getRequestVersion()) {
            log.info("No hearing notice for hearing {} version {} on case {}: the latest request version is {}",
                task.getHmcHearingId(), task.getRequestVersion(), task.getCaseReference(),
                requirements.getHmcHearingRequestVersion());
            return false;
        }
        String listingStatus = plannedHearing == null ? null : plannedHearing.getListingStatusKey();
        if (!LISTED_HMC_STATUS.equals(hearing.getHmcHearingStatus())
            || plannedHearing != null && !FIXED_LISTING_STATUS.equals(listingStatus)) {
            log.info("No hearing notice for hearing {} on case {}: HMC status is now {} and listing status is {}",
                task.getHmcHearingId(), task.getCaseReference(), hearing.getHmcHearingStatus(), listingStatus);
            return false;
        }
        return true;
    }

    // The mandatory data a notice needs (AC07): what was requested for the task's version, and the planned days.
    // Each saved day has its date, time, duration and venue, as the planned_hearing_schedule columns require.
    private static List<String> missingData(HmcHearingNoticeTaskData task, HearingRequirementsEntity requirements,
                                            PlannedHearingEntity plannedHearing) {
        List<String> missing = new ArrayList<>();
        if (requirements == null
            || !Objects.equals(requirements.getHmcHearingRequestVersion(), task.getRequestVersion())) {
            missing.addAll(List.of(HEARING_TYPE, HEARING_METHOD, HEARING_PRIORITY));
        } else {
            if (StringUtils.isBlank(requirements.getHearingTypeKey())) {
                missing.add(HEARING_TYPE);
            }
            if (requirements.getHearingChannelKeys() == null || requirements.getHearingChannelKeys().isEmpty()) {
                missing.add(HEARING_METHOD);
            }
            if (StringUtils.isBlank(requirements.getHearingPriorityKey())) {
                missing.add(HEARING_PRIORITY);
            }
        }
        if (plannedHearing == null || plannedHearing.getSchedule().isEmpty()) {
            missing.addAll(List.of(HEARING_DATE, HEARING_TIME, HEARING_DURATION, HEARING_VENUE));
        } else {
            missing.addAll(missingDayData(plannedHearing.getSchedule()));
        }
        return missing;
    }

    // HMC lets a day have no start, end or venue, and the save keeps the day as HMC sent it.
    private static List<String> missingDayData(List<PlannedHearingScheduleEntity> days) {
        List<String> missing = new ArrayList<>();
        if (days.stream().anyMatch(day -> day.getPlannedStartDatetime() == null)) {
            missing.addAll(List.of(HEARING_DATE, HEARING_TIME));
        }
        if (days.stream().anyMatch(day -> day.getPlannedStartDatetime() == null
            || day.getPlannedEndDatetime() == null)) {
            missing.add(HEARING_DURATION);
        }
        if (days.stream().anyMatch(day -> StringUtils.isBlank(day.getPlannedHearingVenueKey()))) {
            missing.add(HEARING_VENUE);
        }
        return missing;
    }

    // A without-notice hearing goes only to the parties selected on it, any other hearing to every claimant and
    // defendant, as for a notice of hearing added in PCS.
    private static List<PartyEntity> resolveRecipients(HearingEntity hearing, List<PartyEntity> claimants,
                                                       List<PartyEntity> defendants) {
        if (hearing.getIsWithoutNotice() == VerticalYesNo.YES) {
            return hearing.getHearingNoticeParties().stream()
                .map(HearingNoticePartyEntity::getParty)
                .filter(party -> !party.isRemoved())
                .toList();
        }
        List<PartyEntity> allParties = new ArrayList<>(claimants);
        allParties.addAll(defendants);
        return allParties;
    }

    // Notice numbers run across all the case's hearings, those added in PCS and those requested through HMC.
    private int nextNoticeNumber(PcsCaseEntity pcsCase) {
        Integer latest = hearingRepository.findLatestNoticeNumber(pcsCase);
        return latest == null ? 1 : latest + 1;
    }

    private Map<String, CourtVenue> loadVenues(HmcHearingNoticeTaskData task,
                                               List<PlannedHearingScheduleEntity> days) {
        Set<String> venueKeys = days.stream().map(PlannedHearingScheduleEntity::getPlannedHearingVenueKey)
            .collect(Collectors.toCollection(HashSet::new));
        List<Integer> epimsIds;
        try {
            epimsIds = venueKeys.stream().map(Integer::valueOf).toList();
        } catch (NumberFormatException e) {
            throw missing(task, HEARING_VENUE + " (not an ePIMS ID in " + venueKeys + ")");
        }
        List<CourtVenue> courtVenues = locationReferenceService.getCourtVenues(epimsIds);
        Map<String, CourtVenue> venuesByKey = (courtVenues == null ? List.<CourtVenue>of() : courtVenues).stream()
            .filter(venue -> venue.epimmsId() != null)
            .collect(Collectors.toMap(CourtVenue::epimmsId, Function.identity(), (first, second) -> first));
        venueKeys.stream()
            .filter(key -> !venuesByKey.containsKey(key))
            .findFirst()
            .ifPresent(key -> {
                throw missing(task, HEARING_VENUE + " (no court venue for ePIMS ID " + key + ")");
            });
        return venuesByKey;
    }

    private String hearingType(HmcHearingNoticeTaskData task, String key, boolean welsh) {
        String english = hearingRepository.findHearingTypeLabel(key)
            .orElseThrow(() -> missing(task, HEARING_TYPE + " (unknown key " + key + ")"));
        return welsh ? welshOrEnglish(hearingRepository.findWelshHearingTypeLabel(key), english, HEARING_TYPE, key)
            : english;
    }

    // HMC sends one channel per way of attending; more than one makes the hearing hybrid.
    private String hearingChannel(HmcHearingNoticeTaskData task, List<String> channelKeys, boolean welsh) {
        if (channelKeys.size() > 1) {
            return welsh ? WELSH_HYBRID_CHANNEL : HYBRID_CHANNEL;
        }
        String key = channelKeys.getFirst();
        String english = hearingRepository.findHearingChannelLabel(key)
            .orElseThrow(() -> missing(task, HEARING_METHOD + " (unknown key " + key + ")"));
        return welsh
            ? welshOrEnglish(hearingRepository.findWelshHearingChannelLabel(key), english, HEARING_METHOD, key)
            : english;
    }

    private static String welshOrEnglish(Optional<String> welsh, String english, String item, String key) {
        return welsh.filter(StringUtils::isNotBlank).orElseGet(() -> {
            log.warn("No Welsh {} for key {}: the Welsh hearing notice shows it in English", item, key);
            return english;
        });
    }

    // HMC's times are UTC; the notice shows UK time.
    private HmcHearingNoticeDay toNoticeDay(PlannedHearingScheduleEntity day, Map<String, CourtVenue> venues,
                                            boolean welsh) {
        LocalDateTime ukStart = day.getPlannedStartDatetime().atZone(ZoneOffset.UTC)
            .withZoneSameInstant(UK_ZONE_ID).toLocalDateTime();
        int minutes = day.getPlannedDurationMinutes();
        CourtVenue venue = venues.get(day.getPlannedHearingVenueKey());
        String courtAddress = welsh
            ? StringUtils.firstNonBlank(venue.welshCourtAddress(), venue.courtAddress()) : venue.courtAddress();
        return HmcHearingNoticeDay.builder()
            .hearingDate(welsh ? formatLongDateWelsh(ukStart.toLocalDate()) : formatLongDate(ukStart.toLocalDate()))
            .hearingTime(formatShortTime(ukStart))
            .hearingDuration(welsh
                ? durationFormatter.formatWelsh(null, minutes / 60, minutes % 60)
                : durationFormatter.format(null, minutes / 60, minutes % 60))
            .courtName(welsh ? StringUtils.firstNonBlank(venue.welshSiteName(), venue.siteName()) : venue.siteName())
            .courtAddress(Stream.of(courtAddress, venue.postcode())
                              .filter(StringUtils::isNotBlank)
                              .collect(Collectors.joining(", ")))
            .build();
    }

    private String defendantName(List<PartyEntity> defendants, boolean welsh) {
        if (defendants.isEmpty()) {
            return null;
        }
        String firstDefendant = welsh && recipientAddressResolver.isPersonsUnknown(defendants.getFirst())
            ? WELSH_PERSONS_UNKNOWN
            : recipientAddressResolver.resolveDisplayName(defendants.getFirst(), welsh);
        if (defendants.size() == 1) {
            return firstDefendant;
        }
        return firstDefendant + (welsh ? WELSH_AND_OTHERS : AND_OTHERS);
    }

    private boolean hasWelshCommunicationsFlag(PartyEntity party) {
        return party.getDefendantFlags() != null
            && party.getDefendantFlags().stream().anyMatch(caseFlagService::isWelshCommunicationsPreference);
    }

    /**
     * Who the notice is written to. A party with a legal representative is named and addressed through them, and
     * the representative's own reference is shown. A party with a litigation friend keeps their own name, with a
     * "by way of litigation friend" line, and the notice is addressed to the litigation friend.
     */
    private Addressee addressee(PcsCaseEntity pcsCase, ClaimEntity claim, PartyEntity recipient,
                                boolean isClaimant, boolean welsh) {
        OrganisationEntity legalRep = activeLegalRep(recipient);
        ClaimPartyContactDetailsEntity legalRepContact = legalRep == null || legalRep.getOrganisationId() == null
            ? null
            : claimPartyContactDetailsRepository
                .findFirstByOrganisationOrganisationIdAndPcsCaseCaseReferenceOrderByIdDesc(
                    legalRep.getOrganisationId(), pcsCase.getCaseReference())
                .orElse(null);
        PartyEntity litigationFriend = litigationFriendFor(claim, recipient);
        String litigationFriendName = litigationFriend == null
            ? null : recipientAddressResolver.resolveDisplayName(litigationFriend, welsh);

        if (legalRep != null) {
            AddressEntity legalRepAddress = legalRepContact == null ? null : legalRepContact.getAddress();
            AddressUK address = legalRepAddress != null
                ? addressMapper.toAddressUK(legalRepAddress)
                : partyAddress(pcsCase, recipient, isClaimant);
            return new Addressee(legalRep.getOrganisationName(), litigationFriendName, address,
                legalRep.getOrganisationName(), legalRepContact == null ? null : legalRepContact.getContactReference());
        }

        String partyName = recipientName(recipient, welsh);
        if (litigationFriend != null) {
            AddressUK address = litigationFriend.getAddress() != null
                ? addressMapper.toAddressUK(litigationFriend.getAddress())
                : partyAddress(pcsCase, recipient, isClaimant);
            return new Addressee(partyName, litigationFriendName, address, litigationFriendName, null);
        }
        return new Addressee(partyName, null, partyAddress(pcsCase, recipient, isClaimant), partyName, null);
    }

    // A recipient whose name is not known is written to as the occupier
    private String recipientName(PartyEntity recipient, boolean welsh) {
        if (recipientAddressResolver.isPersonsUnknown(recipient)) {
            return welsh ? WELSH_THE_OCCUPIER : THE_OCCUPIER;
        }
        return recipientAddressResolver.resolveDisplayName(recipient, welsh);
    }

    private AddressUK partyAddress(PcsCaseEntity pcsCase, PartyEntity recipient, boolean isClaimant) {
        if (!isClaimant) {
            return defenceCorrespondenceAddressResolver.resolveCorrespondenceAddress(
                recipient, pcsCase.getPropertyAddress());
        }
        AddressEntity address = recipientAddressResolver.resolvePostalAddress(
            recipient, PartyRole.CLAIMANT, pcsCase.getPropertyAddress());
        return address == null ? null : addressMapper.toAddressUK(address);
    }

    private static OrganisationEntity activeLegalRep(PartyEntity party) {
        if (party.getClaimPartyOrganisationList() == null) {
            return null;
        }
        return party.getClaimPartyOrganisationList().stream()
            .filter(link -> YesOrNo.YES.equals(link.getActive()))
            .map(ClaimPartyOrganisationEntity::getOrganisation)
            .filter(Objects::nonNull)
            .findFirst()
            .orElse(null);
    }

    private static PartyEntity litigationFriendFor(ClaimEntity claim, PartyEntity party) {
        if (claim.getClaimParties() == null) {
            return null;
        }
        return claim.getClaimParties().stream()
            .filter(claimParty -> claimParty.getRole() == PartyRole.LITIGATION_FRIEND)
            .filter(claimParty -> claimParty.getActingForParty() != null
                && party.getId().equals(claimParty.getActingForParty().getId()))
            .map(ClaimPartyEntity::getParty)
            .filter(Objects::nonNull)
            .filter(litigationFriend -> !litigationFriend.isRemoved())
            .findFirst()
            .orElse(null);
    }

    private static MissingHearingDataException missing(HmcHearingNoticeTaskData task, String what) {
        return new MissingHearingDataException(task.getHmcHearingId(), task.getCaseReference(), List.of(what));
    }

    private record NoticeText(String templateId, String filenamePrefix, String courtHeading, String courtShortName,
                              String claimantName, String defendantName, String issueDate, String hearingType,
                              String hearingChannel, List<HmcHearingNoticeDay> hearingDays) {
    }

    private record Addressee(String name, String litigationFriendName, AddressUK address, String salutationName,
                             String reference) {
    }
}
