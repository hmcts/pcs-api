package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.Hearing;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingChange;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingNoticeWording;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingType;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingNoticePartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.repository.DocumentRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.HearingRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PartyRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicMultiSelectStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.exception.CaseDataValidationException;
import uk.gov.hmcts.reform.pcs.exception.HearingNotFoundException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static uk.gov.hmcts.reform.pcs.ccd.service.form.PartyDisplayMapper.partiesByRole;

@Service
public class HearingService {

    public static final String AMENDMENT_REASON_REQUIRED = "Select a reason for amending the hearing";

    private static final List<DocumentType> ISSUED_NOTICE_TYPES =
        List.of(DocumentType.NOTICE_OF_HEARING, DocumentType.HEARING_CHANGE_NOTICE);

    private final PcsCaseService pcsCaseService;
    private final HearingRepository hearingRepository;
    private final PartyRepository partyRepository;
    private final PartyService partyService;
    private final DocumentRepository documentRepository;
    private final HearingNoticeScheduler hearingNoticeScheduler;
    private final Clock ukClock;

    public HearingService(PcsCaseService pcsCaseService,
                          HearingRepository hearingRepository,
                          PartyRepository partyRepository,
                          PartyService partyService,
                          DocumentRepository documentRepository,
                          HearingNoticeScheduler hearingNoticeScheduler,
                          @Qualifier("ukClock") Clock ukClock) {
        this.pcsCaseService = pcsCaseService;
        this.hearingRepository = hearingRepository;
        this.partyRepository = partyRepository;
        this.partyService = partyService;
        this.documentRepository = documentRepository;
        this.hearingNoticeScheduler = hearingNoticeScheduler;
        this.ukClock = ukClock;
    }

    public HearingEntity addHearing(long caseReference, PCSCase pcsCase) {
        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);
        HearingEntity hearingEntity = populateHearingEntity(new HearingEntity(), pcsCase);
        pcsCaseEntity.addHearing(hearingEntity);
        assignNoticeNumber(pcsCaseEntity, hearingEntity);
        return hearingRepository.save(hearingEntity);
    }

    /**
     * Saves staff's edit to the selected hearing. With hearing change notices enabled, an edit that moves the
     * hearing to a new listing with ADJ notice wording adjourns it: the hearing gets a new notice number and the
     * parties who were told about the original listing are sent a hearing change notice instead of a notice of
     * hearing.
     */
    public HearingUpdate updateHearing(long caseReference, PCSCase pcsCase, boolean changeNoticesEnabled) {
        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);
        HearingEntity hearingEntity = requireAvailableHearing(pcsCaseEntity, pcsCase.getSelectedHearingId(),
            pcsCase.manageHearingR2Enabled());
        final LocalDateTime originalHearingDate = hearingEntity.getHearingDate();
        final List<UUID> originalRecipients = withoutNoticeRecipients(hearingEntity);

        // Resolve the reason before changing the hearing so its lookup cannot flush a partial amendment
        var amendmentReason = pcsCase.manageHearingR2Enabled()
            ? requireAmendmentReason(pcsCase.getHearing()) : null;
        Map<String, String> originalDetails = HearingChanges.details(hearingEntity, recipientNames(hearingEntity));
        populateHearingEntity(hearingEntity, pcsCase);
        final String changes = HearingChanges.describe(originalDetails,
            HearingChanges.details(hearingEntity, recipientNames(hearingEntity)));
        if (amendmentReason != null) {
            hearingEntity.setChangeReasonKey(amendmentReason.getCode());
        }
        HearingChangeNotice adjournment = null;
        List<UUID> newlyIncluded = List.of();
        if (changeNoticesEnabled && isAdjournment(hearingEntity, originalHearingDate)) {
            assignNoticeNumber(pcsCaseEntity, hearingEntity);
            List<UUID> updatedRecipients = withoutNoticeRecipients(hearingEntity);
            adjournment = new HearingChangeNotice(hearingEntity.getId(), HearingChange.ADJOURNED,
                hearingEntity.getNoticeNumber(), originalHearingDate,
                recipientsOfBoth(originalRecipients, updatedRecipients));
            newlyIncluded = newlyIncluded(pcsCaseEntity, originalRecipients, updatedRecipients);
        } else if (hearingEntity.getNoticeNumber() == null
            // Edits before the notice is generated keep the same notice number and later edits get the next number,
            // including edits after a hearing change notice, even one still being generated, so no two notices for
            // different listings share one.
            || documentRepository.existsByHearing_IdAndTypeIn(hearingEntity.getId(), ISSUED_NOTICE_TYPES)
            || hearingNoticeScheduler.isChangeNoticeOutstanding(hearingEntity.getId(),
                hearingEntity.getNoticeNumber())) {
            assignNoticeNumber(pcsCaseEntity, hearingEntity);
        }
        return new HearingUpdate(hearingRepository.save(hearingEntity), adjournment, newlyIncluded,
            amendmentReason == null ? null : amendmentReason.getLabel(), changes);
    }

    /**
     * A hearing staff saved, and the hearing change notice the change needs, if any. Parties an adjournment adds to
     * a without-notice hearing were never told of the original listing, so they are sent a notice of hearing for
     * the new listing instead.
     */
    public record HearingUpdate(HearingEntity hearing, HearingChangeNotice changeNotice,
                                List<UUID> newlyIncludedPartyIds, String amendmentReason, String changes) {

        public HearingUpdate(HearingEntity hearing, HearingChangeNotice changeNotice,
                             List<UUID> newlyIncludedPartyIds) {
            this(hearing, changeNotice, newlyIncludedPartyIds, null, null);
        }
    }

    private List<String> recipientNames(HearingEntity hearing) {
        return hearing.getHearingNoticeParties().stream()
            .map(recipient -> partyService.getPartyName(recipient.getParty()))
            .filter(Objects::nonNull)
            .sorted()
            .toList();
    }

    // The parties entitled to the new listing who were not entitled to the original one.
    private static List<UUID> newlyIncluded(PcsCaseEntity pcsCase, List<UUID> original, List<UUID> updated) {
        if (original == null) {
            return List.of();
        }
        List<UUID> entitled = updated != null ? updated : Stream.of(PartyRole.CLAIMANT, PartyRole.DEFENDANT)
            .flatMap(role -> partiesByRole(pcsCase.getMainClaim(), role).stream())
            .map(PartyEntity::getId)
            .toList();
        return entitled.stream().filter(party -> !original.contains(party)).toList();
    }

    private static boolean isAdjournment(HearingEntity hearing, LocalDateTime originalHearingDate) {
        return hearing.getNoticeWording() == HearingNoticeWording.ADJ
            && hearing.getIssueNotice() == VerticalYesNo.YES
            && originalHearingDate != null
            && hearing.getHearingDate() != null
            && !hearing.getHearingDate().equals(originalHearingDate);
    }

    // The parties a without-notice hearing is served on, or null when every party is.
    private static List<UUID> withoutNoticeRecipients(HearingEntity hearing) {
        if (hearing.getIsWithoutNotice() != VerticalYesNo.YES) {
            return null;
        }
        return hearing.getHearingNoticeParties().stream()
            .map(HearingNoticePartyEntity::getParty)
            .map(PartyEntity::getId)
            .sorted()
            .toList();
    }

    // Only parties entitled to both the original and the new listing are told it changed, so an adjournment never
    // shows a without-notice listing to a party it was not served on.
    private static List<UUID> recipientsOfBoth(List<UUID> original, List<UUID> updated) {
        if (original == null) {
            return updated;
        }
        if (updated == null) {
            return original;
        }
        return original.stream().filter(updated::contains).toList();
    }

    private static void assignNoticeNumber(PcsCaseEntity pcsCaseEntity, HearingEntity hearingEntity) {
        if (hearingEntity.getIssueNotice() != VerticalYesNo.YES) {
            return;
        }
        int latestNoticeNumber = pcsCaseEntity.getHearings().stream()
            .map(HearingEntity::getNoticeNumber)
            .filter(Objects::nonNull)
            .max(Integer::compare)
            .orElse(0);
        hearingEntity.setNoticeNumber(latestNoticeNumber + 1);
    }

    public HearingEntity cancelHearing(long caseReference, PCSCase pcsCase) {
        PcsCaseEntity entity = pcsCaseService.loadCase(caseReference);
        String hearingId = pcsCase.getSelectedHearingId();
        if (hearingId == null && pcsCase.getHearing() != null && pcsCase.getHearing().getHearingId() != null) {
            // A cancellation opened with the previous definition carries only the hearing's ID.
            hearingId = pcsCase.getHearing().getHearingId().toString();
        }
        HearingEntity hearingEntity = requireAvailableHearing(entity, hearingId, pcsCase.manageHearingR2Enabled());
        Hearing form = pcsCase.getHearing();
        if (pcsCase.manageHearingR2Enabled()) {
            hearingEntity.setCaseManagementCancellationReasonKey(requireCancellationReason(form).getCode());
        } else {
            hearingEntity.setCancellationReason(form.getCancellationReason());
        }
        hearingEntity.setCancelled(true);
        return hearingEntity;
    }

    public DynamicStringList buildCancellationReasonSelection() {
        var options = hearingRepository.findActiveCancellationReasons().stream()
            .map(reason -> new DynamicStringListElement(reason.getCode(), reason.getLabel()))
            .toList();
        return DynamicStringList.builder().listItems(options).build();
    }

    public HearingRepository.CancellationReason requireCancellationReason(Hearing form) {
        var selection = form == null ? null : form.getCancellationReasonSelection();
        String code = selection == null ? null : selection.getValueCode();
        if (code != null) {
            for (var reason : hearingRepository.findActiveCancellationReasons()) {
                if (code.equals(reason.getCode())) {
                    return reason;
                }
            }
        }
        throw new CaseDataValidationException("Select a valid reason for cancellation");
    }

    public DynamicStringList buildAmendmentReasonSelection(DynamicStringList current) {
        String selectedCode = current == null ? null : current.getValueCode();
        var options = hearingRepository.findActiveChangeReasons().stream()
            .map(reason -> new DynamicStringListElement(reason.getCode(), reason.getLabel()))
            .toList();
        var selected = options.stream().filter(option -> option.getCode().equals(selectedCode)).findFirst();
        return DynamicStringList.builder().listItems(options).value(selected.orElse(null)).build();
    }

    public HearingRepository.ChangeReason requireAmendmentReason(Hearing form) {
        var selection = form == null ? null : form.getAmendmentReasonSelection();
        String code = selection == null ? null : selection.getValueCode();
        if (code != null) {
            for (var reason : hearingRepository.findActiveChangeReasons()) {
                if (code.equals(reason.getCode())) {
                    return reason;
                }
            }
        }
        throw new CaseDataValidationException(AMENDMENT_REASON_REQUIRED);
    }

    public DynamicStringList buildHearingSelection(PcsCaseEntity pcsCaseEntity) {
        var formatter = DateTimeFormatter.ofPattern("d MMMM yyyy 'at' h:mma", Locale.UK);
        LocalDateTime now = LocalDateTime.now(ukClock);
        var options = pcsCaseEntity.getHearings().stream()
            .filter(hearing -> hearing != null && hearing.getId() != null)
            .filter(hearing -> isLiveFutureHearing(hearing, now))
            .sorted(Comparator.comparing(HearingEntity::getHearingDate).thenComparing(HearingEntity::getId))
            .map(hearing -> DynamicStringListElement.builder()
                .code(hearing.getId().toString())
                .label("%s — %s".formatted(
                    hearing.getType() == HearingType.OTHER
                        ? hearing.getOtherHearingType() : hearing.getType().getLabel(),
                    formatter.format(hearing.getHearingDate())))
                .build())
            .toList();
        return DynamicStringList.builder().listItems(options)
            .value(options.size() == 1 ? options.getFirst() : null).build();
    }

    public HearingEntity resolveHearingSelection(long caseReference, PCSCase form) {
        PcsCaseEntity pcsCase = pcsCaseService.loadCase(caseReference);
        if (!form.manageHearingR2Enabled()) {
            return findEditableHearing(pcsCase).orElseThrow(HearingService::unavailableHearing);
        }
        String selectedId = form.getHearingSelection() == null ? null : form.getHearingSelection().getValueCode();
        return requireAvailableHearing(pcsCase, selectedId, true);
    }

    // Staff who pick a hearing may only change one that has not happened yet. With the flag off staff are shown the
    // next hearing, which can be the latest past hearing, so only a cancelled or another case's hearing is refused.
    private HearingEntity requireAvailableHearing(PcsCaseEntity pcsCaseEntity, String hearingId, boolean futureOnly) {
        LocalDateTime now = LocalDateTime.now(ukClock);
        return pcsCaseEntity.getHearings().stream()
            .filter(hearing -> hearing != null && hearing.getId() != null)
            .filter(hearing -> hearing.getId().toString().equals(hearingId))
            .filter(hearing -> futureOnly ? isLiveFutureHearing(hearing, now)
                : !Boolean.TRUE.equals(hearing.getCancelled()))
            .findFirst()
            .orElseThrow(HearingService::unavailableHearing);
    }

    private static boolean isLiveFutureHearing(HearingEntity hearing, LocalDateTime now) {
        return !Boolean.TRUE.equals(hearing.getCancelled())
            && hearing.getHearingDate() != null
            && !hearing.getHearingDate().isBefore(now);
    }

    private static HearingNotFoundException unavailableHearing() {
        return new HearingNotFoundException("Select an available hearing on this case");
    }

    public void clearHearingForm(PCSCase pcsCase) {
        Hearing currentHearing = pcsCase.getHearing();
        String hearingSummaryMarkdown = currentHearing == null ? null : currentHearing.getHearingSummaryMarkdown();
        pcsCase.setHearing(Hearing.builder().hearingSummaryMarkdown(hearingSummaryMarkdown).build());
        pcsCase.setManageHearingDraft(null);
        pcsCase.setPartyMultiSelectionList(clearSelectedParties(pcsCase.getPartyMultiSelectionList()));
        pcsCase.setMhDraftPartyList(null);
    }

    public void setSelectedEditableHearingId(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        findEditableHearing(pcsCaseEntity).ifPresent(selectedHearing ->
            pcsCase.setSelectedHearingId(selectedHearing.getId().toString())
        );
    }

    public Optional<HearingEntity> findEditableHearing(PcsCaseEntity pcsCaseEntity) {
        return editableHearing(pcsCaseEntity, null);
    }

    public Optional<HearingEntity> findEditableHearing(long caseReference) {
        return findEditableHearing(pcsCaseService.loadCase(caseReference));
    }

    public void initialiseEditableHearing(long caseReference, PCSCase pcsCase, String previouslySelectedHearingId) {
        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);

        if (pcsCase.getSelectedHearingId() == null) {
            setSelectedEditableHearingId(pcsCase, pcsCaseEntity);
        }
        if (Objects.equals(previouslySelectedHearingId, pcsCase.getSelectedHearingId())
            && hasEditableHearingDetails(pcsCase.getManageHearingDraft())) {
            restoreDraftHearingForm(pcsCase);
        } else {
            pcsCase.setManageHearingDraft(null);
            pcsCase.setMhDraftPartyList(null);
            prepopulateEditableHearing(pcsCase, pcsCaseEntity);
        }
    }

    public void storeDraftHearingForm(PCSCase pcsCase) {
        pcsCase.setManageHearingDraft(copyHearing(pcsCase.getHearing()));
        pcsCase.setMhDraftPartyList(pcsCase.getPartyMultiSelectionList());
    }

    public void prepopulateEditableHearing(long caseReference, PCSCase pcsCase) {
        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);
        prepopulateEditableHearing(pcsCase, pcsCaseEntity);
    }

    private void prepopulateEditableHearing(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        editableHearing(pcsCaseEntity, pcsCase.getSelectedHearingId()).ifPresent(selectedHearing -> {
            Hearing currentHearing = pcsCase.getHearing();
            String hearingSummaryMarkdown = currentHearing == null ? null : currentHearing.getHearingSummaryMarkdown();
            pcsCase.setSelectedHearingId(selectedHearing.getId().toString());
            Hearing hearing = mapToHearing(selectedHearing);
            hearing.setHearingSummaryMarkdown(hearingSummaryMarkdown);
            pcsCase.setHearing(hearing);
            List<UUID> selectedPartyIds = selectedHearing.getHearingNoticeParties()
                .stream()
                .map(HearingNoticePartyEntity::getParty)
                .map(PartyEntity::getId)
                .toList();
            pcsCase.setPartyMultiSelectionList(preselectNoticeRecipients(
                partyListForPrepopulation(pcsCase, pcsCaseEntity),
                selectedPartyIds
            ));
        });
    }

    public DynamicMultiSelectStringList buildPartyList(PcsCaseEntity pcsCaseEntity) {
        ClaimEntity mainClaim = pcsCaseEntity.getMainClaim();
        Map<PartyRole, List<ClaimPartyEntity>> partyRoleListMap = mainClaim.getClaimParties().stream()
            .filter(this::isActiveClaimParty)
            .collect(Collectors.groupingBy(ClaimPartyEntity::getRole));

        List<DynamicStringListElement> partyElementList = new ArrayList<>();

        partyRoleListMap.getOrDefault(PartyRole.CLAIMANT, List.of()).stream()
            .map(claimPartyEntity -> mapToPartyListElement(mainClaim, claimPartyEntity.getParty()))
            .forEach(partyElementList::add);

        partyRoleListMap.getOrDefault(PartyRole.DEFENDANT, List.of()).stream()
            .map(claimPartyEntity -> mapToPartyListElement(mainClaim, claimPartyEntity.getParty()))
            .forEach(partyElementList::add);

        return DynamicMultiSelectStringList.builder()
            .value(new ArrayList<>())
            .listItems(partyElementList)
            .build();
    }

    private void restoreDraftHearingForm(PCSCase pcsCase) {
        if (pcsCase.getManageHearingDraft() != null) {
            pcsCase.setHearing(copyHearing(pcsCase.getManageHearingDraft()));
        }
        if (pcsCase.getMhDraftPartyList() != null) {
            pcsCase.setPartyMultiSelectionList(pcsCase.getMhDraftPartyList());
        }
    }

    private boolean hasEditableHearingDetails(Hearing hearing) {
        return hearing != null
            && (hearing.getType() != null
                || hearing.getNoticeWording() != null
                || hearing.getDate() != null
                || hearing.getDurationDays() != null
                || hearing.getDurationHours() != null
                || hearing.getDurationMinutes() != null
                || hearing.getIssueNotice() != null
                || hearing.getNotes() != null
                || hearing.getAdditionalInformation() != null);
    }

    private HearingEntity populateHearingEntity(HearingEntity hearingEntity, PCSCase pcsCase) {
        Hearing hearing = pcsCase.getHearing();
        HearingType hearingType = hearing.getType();
        VerticalYesNo issueNotice = hearing.getIssueNotice();
        VerticalYesNo isWithoutNotice = hearing.getIsWithoutNotice();

        // Dual-write: keep the legacy type enum column and set the new MRD hearing_type key
        // (transition fallback; the legacy column is dropped in a later cleanup ticket).
        hearingEntity.setType(hearingType);
        hearingEntity.setHearingTypeKey(hearingType != null ? hearingType.getMrdKey() : null);
        hearingEntity.setNoticeWording(hearing.getNoticeWording());
        hearingEntity.setHearingDate(hearing.getDate());
        hearingEntity.setDurationDays(hearing.getDurationDays());
        hearingEntity.setDurationHours(hearing.getDurationHours().intValue());
        hearingEntity.setDurationMinutes(hearing.getDurationMinutes().intValue());
        hearingEntity.setIssueNotice(issueNotice);
        hearingEntity.setNotes(hearing.getNotes());
        hearingEntity.setIsWithoutNotice(isWithoutNotice);
        hearingEntity.setAdditionalInformation(hearing.getAdditionalInformation());

        if (hearingType == HearingType.OTHER) {
            hearingEntity.setOtherHearingType(hearing.getOtherHearingType());
        } else {
            hearingEntity.setOtherHearingType(null);
        }

        List<HearingNoticePartyEntity> hearingNoticeParties = new ArrayList<>(hearingEntity.getHearingNoticeParties());

        if (issueNotice == VerticalYesNo.YES && isWithoutNotice == VerticalYesNo.YES) {
            Set<UUID> partyIds = selectedNoticePartyIds(pcsCase);

            for (HearingNoticePartyEntity hearingNoticeParty : hearingNoticeParties) {
                UUID id = hearingNoticeParty.getParty().getId();
                if (partyIds.contains(id)) {
                    partyIds.remove(id);
                } else {
                    hearingNoticeParty.removeHearingNoticeParty();
                }
            }

            List<PartyEntity> partyEntities = partyRepository.findAllById(partyIds).stream()
                .filter(party -> party != null && !party.isRemoved())
                .toList();
            partyEntities.forEach(hearingEntity::addParty);
        } else {
            hearingNoticeParties.forEach(HearingNoticePartyEntity::removeHearingNoticeParty);
        }

        return hearingEntity;
    }

    private DynamicMultiSelectStringList partyListForPrepopulation(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        DynamicMultiSelectStringList currentPartyList = pcsCase.getPartyMultiSelectionList();
        if (currentPartyList != null && !CollectionUtils.isEmpty(currentPartyList.getListItems())) {
            return currentPartyList;
        }

        return buildPartyList(pcsCaseEntity);
    }

    private DynamicStringListElement mapToPartyListElement(ClaimEntity mainClaim, PartyEntity partyEntity) {
        String partyName = partyService.getPartyName(partyEntity);
        String partyLabel = partyService.getPartyLabel(mainClaim, partyEntity.getId());
        String label = ("%s - %s").formatted(partyName, partyLabel);
        return DynamicStringListElement.builder()
            .code(partyEntity.getId().toString())
            .label(label)
            .build();
    }

    private boolean isActiveClaimParty(ClaimPartyEntity claimPartyEntity) {
        return claimPartyEntity != null
            && !claimPartyEntity.getParty().isRemoved();
    }

    private Set<UUID> selectedNoticePartyIds(PCSCase pcsCase) {
        DynamicMultiSelectStringList selectedParties = pcsCase.getPartyMultiSelectionList();
        if (selectedParties != null && !CollectionUtils.isEmpty(selectedParties.getValue())) {
            return selectedParties.getValue().stream()
                .map(DynamicStringListElement::getCode)
                .filter(Objects::nonNull)
                .map(UUID::fromString)
                .collect(Collectors.toSet());
        }

        return new HashSet<>();
    }

    private Optional<HearingEntity> editableHearing(PcsCaseEntity pcsCaseEntity, String selectedHearingId) {
        if (CollectionUtils.isEmpty(pcsCaseEntity.getHearings())) {
            return Optional.empty();
        }

        if (selectedHearingId != null) {
            return pcsCaseEntity.getHearings().stream()
                .filter(hearing -> hearing != null && hearing.getId() != null)
                .filter(hearing -> selectedHearingId.equals(hearing.getId().toString()))
                .findFirst();
        }

        List<HearingEntity> hearingsByDate = pcsCaseEntity.getHearings().stream()
            .filter(hearing -> hearing != null && hearing.getHearingDate() != null)
            .filter(hearing -> !Boolean.TRUE.equals(hearing.getCancelled()))
            .toList();

        LocalDateTime now = LocalDateTime.now(ukClock);

        Optional<HearingEntity> nextUpcomingHearing = hearingsByDate.stream()
            .filter(hearing -> !hearing.getHearingDate().isBefore(now))
            .min(Comparator.comparing(HearingEntity::getHearingDate));

        return nextUpcomingHearing.or(() -> hearingsByDate.stream()
            .max(Comparator.comparing(HearingEntity::getHearingDate)));
    }

    private Hearing mapToHearing(HearingEntity hearing) {
        return Hearing.builder()
            .hearingId(hearing.getId())
            .type(resolveHearingType(hearing))
            .otherHearingType(hearing.getOtherHearingType())
            .noticeWording(hearing.getNoticeWording())
            .date(hearing.getHearingDate())
            .durationDays(hearing.getDurationDays())
            .durationHours(hearing.getDurationHours().floatValue())
            .durationMinutes(hearing.getDurationMinutes().floatValue())
            .notes(hearing.getNotes())
            .issueNotice(hearing.getIssueNotice())
            .isWithoutNotice(hearing.getIsWithoutNotice())
            .additionalInformation(hearing.getAdditionalInformation())
            .cancellationReason(resolveCancellationReason(hearing))
            .build();
    }

    /**
     * Resolves the hearing type from the MRD key ({@code hearing_type_key}), falling back to the legacy
     * {@code type} column when the key is null/unresolved (e.g. old un-backfilled hearings).
     */
    private HearingType resolveHearingType(HearingEntity hearing) {
        return HearingType.fromMrdKey(hearing.getHearingTypeKey())
            .orElseGet(hearing::getType);
    }

    /**
     * Resolves the cancellation reason from the MRD key ({@code case_management_cancellation_reason_key}), set by the
     * manage hearing R2 cancel screen, as its label. Falls back to the legacy free-text {@code cancellation_reason}
     * column when there is no key or it is not found.
     */
    private String resolveCancellationReason(HearingEntity hearing) {
        String key = hearing.getCaseManagementCancellationReasonKey();
        if (key == null) {
            return hearing.getCancellationReason();
        }
        return hearingRepository.findCancellationReasonLabel(key).orElseGet(hearing::getCancellationReason);
    }

    private Hearing copyHearing(Hearing hearing) {
        if (hearing == null) {
            return null;
        }

        return Hearing.builder()
            .hearingId(hearing.getHearingId())
            .hearingSummaryMarkdown(hearing.getHearingSummaryMarkdown())
            .type(hearing.getType())
            .otherHearingType(hearing.getOtherHearingType())
            .noticeWording(hearing.getNoticeWording())
            .date(hearing.getDate())
            .durationDays(hearing.getDurationDays())
            .durationHours(hearing.getDurationHours())
            .durationMinutes(hearing.getDurationMinutes())
            .notes(hearing.getNotes())
            .issueNotice(hearing.getIssueNotice())
            .isWithoutNotice(hearing.getIsWithoutNotice())
            .additionalInformation(hearing.getAdditionalInformation())
            .cancellationReason(hearing.getCancellationReason())
            .amendmentReasonSelection(hearing.getAmendmentReasonSelection())
            .build();
    }

    private DynamicMultiSelectStringList clearSelectedParties(DynamicMultiSelectStringList partyList) {
        if (partyList == null) {
            return null;
        }

        return DynamicMultiSelectStringList.builder()
            .value(new ArrayList<>())
            .listItems(partyList.getListItems())
            .build();
    }

    private DynamicMultiSelectStringList preselectNoticeRecipients(DynamicMultiSelectStringList partyList,
                                                                  List<UUID> selectedPartyIds) {
        if (partyList == null || CollectionUtils.isEmpty(partyList.getListItems())
            || CollectionUtils.isEmpty(selectedPartyIds)) {
            return partyList;
        }

        List<String> selectedPartyIdStrings = selectedPartyIds.stream()
            .map(UUID::toString)
            .toList();

        List<DynamicStringListElement> selectedParties = partyList.getListItems().stream()
            .filter(party -> selectedPartyIdStrings.contains(party.getCode()))
            .toList();

        return DynamicMultiSelectStringList.builder()
            .value(selectedParties)
            .listItems(partyList.getListItems())
            .build();
    }
}
