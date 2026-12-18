package uk.gov.hmcts.reform.pcs.ccd.service;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import uk.gov.hmcts.ccd.sdk.type.FlagDetail;
import uk.gov.hmcts.ccd.sdk.type.FlagVisibility;
import uk.gov.hmcts.ccd.sdk.type.Flags;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.camunda.CamundaService;
import uk.gov.hmcts.reform.pcs.camunda.TaskType;
import uk.gov.hmcts.reform.pcs.ccd.domain.Party;
import uk.gov.hmcts.reform.pcs.ccd.domain.PartySupport;
import uk.gov.hmcts.reform.pcs.ccd.entity.BaseCaseFlag;
import uk.gov.hmcts.reform.pcs.ccd.entity.CaseFlagEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.CasePartyFlagEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.FlagRefDataEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.FlagRefDataRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartySupportOwnershipResolver;
import uk.gov.hmcts.reform.pcs.ccd.service.workallocation.TaskDescriptionService;
import uk.gov.hmcts.reform.pcs.ccd.service.workallocation.TranslationWAService;
import uk.gov.hmcts.reform.pcs.ccd.util.YesOrNoConverter;
import uk.gov.hmcts.reform.pcs.ccd.view.CaseFlagsView;
import uk.gov.hmcts.reform.pcs.exception.CaseAccessException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static java.util.Objects.requireNonNullElse;
import static uk.gov.hmcts.reform.pcs.ccd.util.FlagVisibilityConverter.toFlagVisibility;

@Service
@AllArgsConstructor
@Slf4j
public class CaseFlagService {

    private static final String WELSH_COMMUNICATIONS_FLAG_CODE = "PF0026";
    private static final String ACTIVE_STATUS = "Active";
    private static final String REQUESTED_STATUS = "Requested";
    private static final String RA_FLAG_CODE_PREFIX = "RA";
    // "Other" is a general purpose code used at several levels of the flag taxonomy; it only counts as a
    // reasonable adjustment when it sits under the reasonable adjustment branch of the path
    private static final String OTHER_FLAG_CODE = "OT0001";
    private static final String REASONABLE_ADJUSTMENT_PATH = "Reasonable adjustment";
    private static final String SUPPORT_NOT_REPRESENTED_MESSAGE =
        "User cannot change support for this party on this case";

    private FlagRefDataRepository flagRefDataRepository;
    private CamundaService camundaService;
    private TaskDescriptionService taskDescriptionService;
    private PartySupportOwnershipResolver partySupportOwnershipResolver;
    private TranslationWAService translationWAService;

    private static boolean isReasonableAdjustment(String flagCode, List<ListValue<String>> path) {
        if (flagCode == null) {
            return false;
        }

        if (flagCode.startsWith(RA_FLAG_CODE_PREFIX)) {
            return true;
        }

        return OTHER_FLAG_CODE.equals(flagCode)
            && path != null
            && path.stream()
            .map(ListValue::getValue)
            .anyMatch(REASONABLE_ADJUSTMENT_PATH::equals);
    }

    private static boolean isReasonableAdjustmentFlag(BaseCaseFlag flag) {
        return flag.getFlagRefData() != null
            && isReasonableAdjustment(flag.getFlagRefData().getFlagCode(),
                                      CaseFlagsView.parsePaths(flag.getPaths()));
    }

    private static @NonNull Map<String, CasePartyFlagEntity> getExistingExternalFlags(PartyEntity partyEntity) {
        return partyEntity.getDefendantFlags().stream()
            .filter(existingFlag -> FlagVisibility.EXTERNAL == toFlagVisibility(existingFlag.getVisibility()))
            .collect(Collectors.toMap(existingFlag -> existingFlag.getId().toString(), Function.identity()));
    }

    private static String existingFlagCode(CasePartyFlagEntity existingFlag) {
        return existingFlag.getFlagRefData() == null ? null : existingFlag.getFlagRefData().getFlagCode();
    }

    private static boolean suppliedAndDiffers(String incomingValue, String existingValue) {
        return incomingValue != null && !incomingValue.isBlank()
            && !Objects.equals(incomingValue, existingValue);
    }

    public List<CaseFlagEntity> mergeCaseFlags(Flags incomingCaseFlags, PcsCaseEntity pcsCaseEntity) {
        Map<String, FlagRefDataEntity> flagRefDataByCode = new HashMap<>();

        List<CaseFlagEntity> mergedFlagDetails = mergeFlagDetails(
            incomingCaseFlags, FlagVisibility.INTERNAL, () -> newCaseFlag(pcsCaseEntity),
            RefDataPolicy.UPDATE_FROM_PAYLOAD, pcsCaseEntity.getCaseFlags(), flagRefDataByCode
        );
        flagRefDataRepository.saveAll(flagRefDataByCode.values());

        createReviewCaseFlagRequestTask(
            pcsCaseEntity.getCaseReference(),
            getRequestedFlagNames(incomingCaseFlags.getDetails())
        );

        return mergedFlagDetails;
    }

    /**
     * Applies the reasonable adjustment flags a defendant supplied via the cui-ra microsite to their
     * party. Only RA flags, and the "Other" flag under the reasonable adjustment path, are accepted and
     * replaced. Caseworker flags arrive through {@link #mergePartyFlags(List, Set)} instead, which is not
     * restricted in this way.
     */
    public void saveReasonableAdjustmentFlags(PartyEntity partyEntity, Flags incomingFlags, long caseReference) {
        if (incomingFlags == null || CollectionUtils.isEmpty(incomingFlags.getDetails())) {
            return;
        }

        List<ListValue<FlagDetail>> reasonableAdjustmentDetails = incomingFlags.getDetails().stream()
            .filter(detail
                -> isReasonableAdjustment(detail.getValue().getFlagCode(), detail.getValue().getPath()))
            .toList();

        int ignored = incomingFlags.getDetails().size() - reasonableAdjustmentDetails.size();
        if (ignored > 0) {
            log.warn(
                "Ignoring {} supplied flag(s) for party {} that are not reasonable adjustments",
                ignored, partyEntity.getId()
            );
        }

        if (reasonableAdjustmentDetails.isEmpty()) {
            return;
        }

        List<CasePartyFlagEntity> existingExternalReasonableAdjustments = partyEntity.getDefendantFlags().stream()
            .filter(flag -> FlagVisibility.EXTERNAL == toFlagVisibility(flag.getVisibility()))
            .filter(CaseFlagService::isReasonableAdjustmentFlag)
            .toList();

        List<ListValue<FlagDetail>> changedReasonableAdjustments = reasonableAdjustmentDetails.stream()
            .filter(detail -> !isUnchangedExternalFlag(detail, existingExternalReasonableAdjustments))
            .toList();

        createReviewCaseFlagRequestTask(caseReference, getRequestedFlagNames(changedReasonableAdjustments));

        List<String> activeFlags = changedReasonableAdjustments.stream()
            .map(ListValue::getValue)
            .filter(CaseFlagService::isCaseFlagActive)
            .map(FlagDetail::getName)
            .toList();

        if (!CollectionUtils.isEmpty(activeFlags)) {
            String taskDescription = taskDescriptionService
                .createReviewCaseFlagDescription(caseReference, activeFlags);
            camundaService.createTask(caseReference, TaskType.REVIEW_CASE_FLAG, taskDescription);
        }

        if (changedReasonableAdjustments.isEmpty()) {
            return;
        }

        Flags reasonableAdjustmentFlags = Flags.builder()
            .visibility(incomingFlags.getVisibility())
            .details(changedReasonableAdjustments)
            .build();

        Map<String, FlagRefDataEntity> flagRefDataByCode = new HashMap<>();
        List<CasePartyFlagEntity> casePartyFlags = mergeFlagDetails(
            reasonableAdjustmentFlags, FlagVisibility.EXTERNAL, () -> newPartyFlag(partyEntity),
            RefDataPolicy.CREATE_IF_ABSENT, existingExternalReasonableAdjustments, flagRefDataByCode
        );
        flagRefDataRepository.saveAll(flagRefDataByCode.values());

        casePartyFlags.stream()
            .filter(flag -> partyEntity.getDefendantFlags().stream().noneMatch(existing -> existing == flag))
            .forEach(partyEntity.getDefendantFlags()::add);
    }

    public void mergePartyFlags(List<ListValue<Party>> incomingParties, Set<PartyEntity> existingParties) {
        Map<UUID, PartyEntity> existingPartiesMap = mapPartiesById(existingParties);

        for (ListValue<Party> incomingPartyValue : incomingParties) {
            Party incomingParty = incomingPartyValue.getValue();

            PartyEntity partyEntity = existingPartiesMap.get(UUID.fromString(incomingPartyValue.getId()));

            mergePartyFlagCollections(
                incomingParty.getDefendantFlags(),
                incomingParty.getPartyFlagsExternal(), partyEntity
            );
        }
    }

    private void createReviewCaseFlagRequestTask(Long caseReference, List<String> requestedFlags) {
        if (caseReference == null || CollectionUtils.isEmpty(requestedFlags)) {
            return;
        }

        String taskDescription = taskDescriptionService
            .createReviewCaseFlagRequestDescription(caseReference, requestedFlags);
        camundaService.createTask(caseReference, TaskType.REVIEW_CASE_FLAG_REQUEST, taskDescription);
    }

    private static boolean isUnchangedExternalFlag(ListValue<FlagDetail> incoming,
                                                   List<CasePartyFlagEntity> existingExternalFlags) {
        FlagDetail incomingFlag = incoming.getValue();
        if (incoming.getId() == null || incoming.getId().isBlank() || incomingFlag == null) {
            return false;
        }

        UUID incomingId;
        try {
            incomingId = UUID.fromString(incoming.getId());
        } catch (IllegalArgumentException e) {
            return false;
        }

        return existingExternalFlags.stream()
            .anyMatch(existing -> incomingId.equals(existing.getId())
                && Objects.equals(incomingFlag.getStatus(), existing.getDefaultStatus()));
    }

    private static List<String> getRequestedFlagNames(List<ListValue<FlagDetail>> details) {
        if (CollectionUtils.isEmpty(details)) {
            return List.of();
        }

        return details.stream()
            .map(ListValue::getValue)
            .filter(CaseFlagService::isCaseFlagRequested)
            .map(FlagDetail::getName)
            .toList();
    }

    private void mergePartyFlagCollections(Flags incomingInternalFlags, Flags incomingExternalFlags,
                                           PartyEntity partyEntity) {
        if (hasNoFlagDetails(incomingInternalFlags) && hasNoFlagDetails(incomingExternalFlags)) {
            return;
        }

        List<CasePartyFlagEntity> existingFlags = List.copyOf(partyEntity.getDefendantFlags());

        // One reference data lookup shared across both visibilities, so a new code appearing in both lists
        // resolves to a single row without depending on the first pass being flushed before the second
        Map<String, FlagRefDataEntity> flagRefDataByCode = new HashMap<>();

        List<CasePartyFlagEntity> mergedFlags = new ArrayList<>();
        mergedFlags.addAll(mergeOrRetainPartyFlags(
            incomingInternalFlags, FlagVisibility.INTERNAL, existingFlags, partyEntity, flagRefDataByCode));
        mergedFlags.addAll(mergeOrRetainPartyFlags(
            incomingExternalFlags, FlagVisibility.EXTERNAL, existingFlags, partyEntity, flagRefDataByCode));
        flagRefDataRepository.saveAll(flagRefDataByCode.values());

        boolean welshCommsAlreadyActive = hasActiveWelshCommunicationsFlag(partyEntity.getDefendantFlags());
        partyEntity.getDefendantFlags().clear();
        partyEntity.getDefendantFlags().addAll(mergedFlags);
        fireOnActiveWelshFlags(partyEntity, mergedFlags, welshCommsAlreadyActive);
    }

    private void fireOnActiveWelshFlags(PartyEntity partyEntity, List<CasePartyFlagEntity> mergedFlags,
                                        boolean welshCommsAlreadyActive) {
        if (!welshCommsAlreadyActive && hasActiveWelshCommunicationsFlag(mergedFlags)) {
            translationWAService.triggerTranslationTasksForFlaggingParty(partyEntity);
        }
    }

    private List<CasePartyFlagEntity> mergeOrRetainPartyFlags(Flags incomingFlags, FlagVisibility visibility,
                                                              List<CasePartyFlagEntity> existingFlags,
                                                              PartyEntity partyEntity,
                                                              Map<String, FlagRefDataEntity> flagRefDataByCode) {
        List<CasePartyFlagEntity> existingFlagsForVisibility = existingFlags.stream()
            .filter(existingFlag -> visibility == toFlagVisibility(existingFlag.getVisibility()))
            .toList();

        if (hasNoFlagDetails(incomingFlags)) {
            return existingFlagsForVisibility;
        }

        return mergeFlagDetails(
            incomingFlags, visibility, () -> newPartyFlag(partyEntity),
            RefDataPolicy.UPDATE_FROM_PAYLOAD, existingFlagsForVisibility, flagRefDataByCode
        );
    }

    private static CaseFlagEntity newCaseFlag(PcsCaseEntity pcsCaseEntity) {
        CaseFlagEntity flagEntity = new CaseFlagEntity();
        flagEntity.setParentEntity(pcsCaseEntity, null);
        return flagEntity;
    }

    private static CasePartyFlagEntity newPartyFlag(PartyEntity partyEntity) {
        CasePartyFlagEntity flagEntity = new CasePartyFlagEntity();
        flagEntity.setParentEntity(null, partyEntity);
        return flagEntity;
    }

    private boolean hasNoFlagDetails(Flags flags) {
        return flags == null || flags.getDetails() == null || flags.getDetails().isEmpty();
    }

    /**
     * Builds the flag entities for a payload, updating those in {@code existingFlags} that the payload echoes
     * by id and creating the rest via {@code newFlagEntity}, which attaches the new flag to its parent.
     * Reference data is resolved through {@code flagRefDataByCode} so a code repeated in the payload (e.g.
     * "Other" chosen in several reasonable adjustment categories) shares one row rather than creating
     * duplicates that breach the unique constraint on flag_code. The caller owns that map and saves it.
     */
    private <T extends BaseCaseFlag> List<T> mergeFlagDetails(Flags incomingCaseFlags, FlagVisibility visibility,
                                                              Supplier<T> newFlagEntity,
                                                              RefDataPolicy refDataPolicy,
                                                              List<T> existingFlags,
                                                              Map<String, FlagRefDataEntity> flagRefDataByCode) {

        List<T> mergedFlagDetails = new ArrayList<>();
        Map<UUID, T> unmatchedExistingFlags = indexFlagsById(existingFlags);

        // Caseworker events state the visibility explicitly; flags supplied from outside CCD carry it
        // on the payload instead, and default to internal when absent.
        FlagVisibility effectiveVisibility = visibility != null
            ? visibility
            : requireNonNullElse(incomingCaseFlags.getVisibility(), FlagVisibility.INTERNAL);

        for (ListValue<FlagDetail> incomingFlagDetailListValue : incomingCaseFlags.getDetails()) {
            FlagDetail incomingFlagDetail = incomingFlagDetailListValue.getValue();

            final FlagRefDataEntity flagRefDataEntity = flagRefDataByCode.computeIfAbsent(
                incomingFlagDetail.getFlagCode(),
                flagCode -> mergeFlagRefData(incomingFlagDetail, effectiveVisibility.getValue(), refDataPolicy));

            T flagEntity = findExistingFlag(incomingFlagDetailListValue, unmatchedExistingFlags)
                .orElseGet(newFlagEntity);

            applyEditedFlagFields(flagEntity, incomingFlagDetail);
            applyCarriedThroughFlagFields(flagEntity, incomingFlagDetail);

            flagEntity.setFlagRefData(flagRefDataEntity);
            flagEntity.setVisibility(effectiveVisibility.getValue());

            mergedFlagDetails.add(flagEntity);
        }

        return mergedFlagDetails;
    }

    private <T extends BaseCaseFlag> Map<UUID, T> indexFlagsById(List<T> existingFlags) {
        Map<UUID, T> flagsById = new HashMap<>();
        existingFlags.stream()
            .filter(existingFlag -> existingFlag.getId() != null)
            .forEach(existingFlag -> flagsById.put(existingFlag.getId(), existingFlag));

        return flagsById;
    }

    private <T extends BaseCaseFlag> Optional<T> findExistingFlag(ListValue<FlagDetail> incomingFlagDetailListValue,
                                                                  Map<UUID, T> unmatchedExistingFlags) {
        String listValueId = incomingFlagDetailListValue.getId();
        if (listValueId == null || listValueId.isBlank() || unmatchedExistingFlags.isEmpty()) {
            return Optional.empty();
        }

        try {
            return Optional.ofNullable(unmatchedExistingFlags.remove(UUID.fromString(listValueId)));
        } catch (IllegalArgumentException e) {
            log.debug("Flag list id {} is not a stored flag id", listValueId);
            return Optional.empty();
        }
    }

    private void applyEditedFlagFields(BaseCaseFlag flagEntity, FlagDetail incomingFlagDetail) {
        flagEntity.setDefaultStatus(incomingFlagDetail.getStatus());
        setIfPresent(incomingFlagDetail.getFlagComment(), flagEntity::setFlagComment);
        flagEntity.setFlagCommentWelsh(incomingFlagDetail.getFlagCommentCy());
        flagEntity.setFlagUpdateComment(incomingFlagDetail.getFlagUpdateComment());
        flagEntity.setDateTimeModified(incomingFlagDetail.getDateTimeModified());
    }

    private void applyCarriedThroughFlagFields(BaseCaseFlag flagEntity, FlagDetail incomingFlagDetail) {
        setIfSupplied(incomingFlagDetail.getOtherDescription(), flagEntity::setOtherDescription);
        setIfSupplied(incomingFlagDetail.getOtherDescriptionCy(), flagEntity::setOtherDescriptionWelsh);
        setIfSupplied(incomingFlagDetail.getSubTypeKey(), flagEntity::setSubTypeKey);
        setIfSupplied(incomingFlagDetail.getSubTypeValue(), flagEntity::setSubTypeValue);
        setIfSupplied(incomingFlagDetail.getSubTypeValueCy(), flagEntity::setSubTypeValueWelsh);

        if (flagEntity.getDateTimeCreated() == null) {
            flagEntity.setDateTimeCreated(incomingFlagDetail.getDateTimeCreated());
        }

        setFlagPath(incomingFlagDetail, flagEntity);
    }

    private void setIfSupplied(String incomingValue, Consumer<String> setter) {
        if (incomingValue != null && !incomingValue.isBlank()) {
            setter.accept(incomingValue);
        }
    }

    private void setIfPresent(String incomingValue, Consumer<String> setter) {
        if (incomingValue != null) {
            setter.accept(incomingValue.isBlank() ? null : incomingValue);
        }
    }

    private FlagRefDataEntity mergeFlagRefData(FlagDetail incomingFlagDetail,
                                               String visibility,
                                               RefDataPolicy refDataPolicy) {

        Optional<FlagRefDataEntity> existingFlagRefData =
            flagRefDataRepository.findByFlagCode(incomingFlagDetail.getFlagCode());

        // Reference data is shared by every case using this flag code, so a party-supplied flag
        // references the existing row as it stands rather than rewriting it from the payload.
        if (existingFlagRefData.isPresent() && refDataPolicy == RefDataPolicy.CREATE_IF_ABSENT) {
            return existingFlagRefData.get();
        }

        FlagRefDataEntity flagRefDataEntity = existingFlagRefData.orElseGet(FlagRefDataEntity::new);

        flagRefDataEntity.setFlagCode(incomingFlagDetail.getFlagCode());
        flagRefDataEntity.setFlagName(incomingFlagDetail.getName());
        flagRefDataEntity.setFlagNameWelsh(incomingFlagDetail.getNameCy());
        flagRefDataEntity.setVisibility(visibility);
        flagRefDataEntity.setHearingRelevant(YesOrNoConverter.toBoolean(incomingFlagDetail.getHearingRelevant()));
        flagRefDataEntity.setAvailableExternally(YesOrNoConverter.toBoolean(
            incomingFlagDetail.getAvailableExternally()));

        return flagRefDataEntity;
    }

    private void setFlagPath(FlagDetail incomingFlagDetail, BaseCaseFlag flagEntity) {

        if (!CollectionUtils.isEmpty(incomingFlagDetail.getPath())) {
            String paths = incomingFlagDetail.getPath().stream()
                .map(pathListValue -> requireNonNullElse(pathListValue.getId(), "")
                    + CaseFlagsView.PATH_DELIMITER + pathListValue.getValue())
                .collect(Collectors.joining(CaseFlagsView.PATHS_DELIMITER));

            flagEntity.setPaths(paths);
        }
    }

    private boolean hasActiveWelshCommunicationsFlag(List<CasePartyFlagEntity> flags) {
        return flags.stream().anyMatch(this::isWelshCommunicationsPreference);
    }

    public boolean isWelshCommunicationsPreference(BaseCaseFlag flagEntity) {
        return isActiveWelshCommunicationsFlag(flagEntity);
    }

    /** Whether the flag is an active Welsh communications flag: the party, or everyone on the case, wants Welsh. */
    public static boolean isActiveWelshCommunicationsFlag(BaseCaseFlag flagEntity) {
        return flagEntity.getFlagRefData() != null
            && WELSH_COMMUNICATIONS_FLAG_CODE.equals(flagEntity.getFlagRefData().getFlagCode())
            && ACTIVE_STATUS.equals(flagEntity.getDefaultStatus());
    }

    public void mergePartySupportFlags(List<ListValue<PartySupport>> incomingPartySupport,
                                       Set<PartyEntity> existingParties,
                                       String authenticatedUserId) {
        mergePartySupportFlags(incomingPartySupport, existingParties, authenticatedUserId, null);
    }

    public void mergePartySupportFlags(List<ListValue<PartySupport>> incomingPartySupport,
                                       Set<PartyEntity> existingParties,
                                       String authenticatedUserId,
                                       Set<UUID> eligiblePartyIds) {
        Map<UUID, PartyEntity> existingPartiesMap = mapPartiesById(existingParties);

        for (ListValue<PartySupport> incomingSupportValue : incomingPartySupport) {
            Flags incomingSupportFlags = incomingSupportValue.getValue() == null
                ? null
                : incomingSupportValue.getValue().getSupportFlags();

            PartyEntity partyEntity = resolveSupportParty(incomingSupportValue.getId(), existingPartiesMap);

            if (!isSupportChangeAllowed(partyEntity, authenticatedUserId, eligiblePartyIds)) {
                if (changesSupport(incomingSupportFlags, partyEntity)) {
                    throw new CaseAccessException(SUPPORT_NOT_REPRESENTED_MESSAGE);
                }

                continue;
            }

            mergePartyFlagCollections(null, incomingSupportFlags, partyEntity);
        }
    }

    public void applyReviewedSupportFlags(List<ListValue<PartySupport>> reviewedSupport,
                                          Set<PartyEntity> existingParties) {
        Map<UUID, PartyEntity> existingPartiesMap = mapPartiesById(existingParties);

        for (ListValue<PartySupport> reviewedValue : reviewedSupport) {
            Flags reviewedFlags = reviewedValue.getValue() == null
                ? null
                : reviewedValue.getValue().getSupportFlags();

            if (hasNoFlagDetails(reviewedFlags)) {
                continue;
            }

            PartyEntity partyEntity = resolveSupportParty(reviewedValue.getId(), existingPartiesMap);

            for (ListValue<FlagDetail> reviewedDetail : reviewedFlags.getDetails()) {
                applyReviewedStatus(reviewedDetail, partyEntity);
            }
        }
    }

    private void applyReviewedStatus(ListValue<FlagDetail> reviewedDetail, PartyEntity partyEntity) {
        FlagDetail reviewedFlagDetail = reviewedDetail.getValue();
        if (reviewedFlagDetail == null) {
            return;
        }

        partyEntity.getDefendantFlags().stream()
            .filter(existingFlag -> SupportReviewService.REQUESTED_STATUS
                .equalsIgnoreCase(existingFlag.getDefaultStatus()))
            .filter(existingFlag -> existingFlag.getId() != null
                && existingFlag.getId().toString().equals(reviewedDetail.getId()))
            .findFirst()
            .ifPresent(existingFlag -> applyEditedFlagFields(existingFlag, reviewedFlagDetail));
    }

    private boolean isSupportChangeAllowed(PartyEntity partyEntity,
                                           String authenticatedUserId,
                                           Set<UUID> eligiblePartyIds) {
        if (!partySupportOwnershipResolver.isOwnedByUser(partyEntity, authenticatedUserId)) {
            return false;
        }

        return eligiblePartyIds == null || eligiblePartyIds.contains(partyEntity.getId());
    }

    private boolean changesSupport(Flags incomingSupportFlags, PartyEntity partyEntity) {
        if (incomingSupportFlags == null || incomingSupportFlags.getDetails() == null) {
            return false;
        }

        Map<String, CasePartyFlagEntity> existingExternalFlags = getExistingExternalFlags(partyEntity);
        List<ListValue<FlagDetail>> incomingDetails = incomingSupportFlags.getDetails();

        if (incomingDetails.size() != existingExternalFlags.size()) {
            return true;
        }

        return incomingDetails.stream().anyMatch(incomingDetail -> {
            CasePartyFlagEntity existingFlag = existingExternalFlags.get(incomingDetail.getId());
            return existingFlag == null || differs(incomingDetail.getValue(), existingFlag);
        });
    }

    private boolean differs(FlagDetail incomingFlagDetail, CasePartyFlagEntity existingFlag) {
        if (incomingFlagDetail == null) {
            return true;
        }

        boolean editedFieldsDiffer =
            !Objects.equals(incomingFlagDetail.getStatus(), existingFlag.getDefaultStatus())
                || !Objects.equals(incomingFlagDetail.getFlagComment(), existingFlag.getFlagComment())
                || !Objects.equals(incomingFlagDetail.getFlagCommentCy(), existingFlag.getFlagCommentWelsh())
                || !Objects.equals(incomingFlagDetail.getFlagUpdateComment(), existingFlag.getFlagUpdateComment());

        return editedFieldsDiffer
            || suppliedAndDiffers(incomingFlagDetail.getFlagCode(), existingFlagCode(existingFlag))
            || suppliedAndDiffers(incomingFlagDetail.getOtherDescription(), existingFlag.getOtherDescription())
            || suppliedAndDiffers(
            incomingFlagDetail.getOtherDescriptionCy(),
            existingFlag.getOtherDescriptionWelsh()
        )
            || suppliedAndDiffers(incomingFlagDetail.getSubTypeKey(), existingFlag.getSubTypeKey())
            || suppliedAndDiffers(incomingFlagDetail.getSubTypeValue(), existingFlag.getSubTypeValue())
            || suppliedAndDiffers(incomingFlagDetail.getSubTypeValueCy(), existingFlag.getSubTypeValueWelsh());
    }

    private PartyEntity resolveSupportParty(String incomingPartyId, Map<UUID, PartyEntity> existingPartiesMap) {
        UUID partyId;
        try {
            partyId = UUID.fromString(incomingPartyId);
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new CaseAccessException("Support submitted for an invalid party reference");
        }

        PartyEntity partyEntity = existingPartiesMap.get(partyId);
        if (partyEntity == null) {
            throw new CaseAccessException("Support submitted for a party that is not on this case");
        }

        return partyEntity;
    }

    private Map<UUID, PartyEntity> mapPartiesById(Set<PartyEntity> existingParties) {
        return existingParties.stream()
            .collect(Collectors.toMap(
                PartyEntity::getId,
                Function.identity()
            ));
    }

    private static boolean isCaseFlagRequested(FlagDetail flagDetail) {
        return Objects.equals(flagDetail.getStatus(), REQUESTED_STATUS);
    }

    private static boolean isCaseFlagActive(FlagDetail flagDetail) {
        return Objects.equals(flagDetail.getStatus(), ACTIVE_STATUS);
    }

    /**
     * Whether the shared {@code flag_ref_data} row for a flag code may be rewritten from the incoming
     * payload. Caseworker events own that reference data; party-supplied flags may only reference it,
     * or create it where the code has not been seen before.
     */
    private enum RefDataPolicy {
        UPDATE_FROM_PAYLOAD,
        CREATE_IF_ABSENT
    }
}
