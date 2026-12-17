package uk.gov.hmcts.reform.pcs.ccd.service;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.FlagDetail;
import uk.gov.hmcts.ccd.sdk.type.Flags;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.Party;
import uk.gov.hmcts.reform.pcs.ccd.domain.PartySupport;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.entity.CasePartyFlagEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@AllArgsConstructor
public class PartyFlagDuplicateValidator {

    static final String OTHER_FLAG_CODE = "OT0001";
    public static final String DUPLICATE_FLAG_ERROR = "More than one of the same flag cannot be added";
    private static final String ACTIVE_STATUS = "Active";
    private static final String REQUESTED_STATUS = "Requested";

    private final TextAreaValidationService textAreaValidationService;

    /**
     * Checks that a case flags submission does not give any party more than one Active or Requested
     * flag of the same code.
     *
     * <p>A party's internal and external flags are counted together. Other (OT0001) may appear more
     * than once. The same flag on different parties is allowed. Inactive and Not approved flags do not
     * count.
     *
     * @return the error messages to show, or an empty list when the submission can be saved
     */
    public List<String> validatePartyFlags(List<ListValue<Party>> parties) {
        if (parties == null || parties.isEmpty()) {
            return List.of();
        }

        for (ListValue<Party> partyValue : parties) {
            Party party = partyValue == null ? null : partyValue.getValue();
            if (party == null) {
                continue;
            }
            if (hasDuplicateFlagCode(party.getDefendantFlags(), party.getPartyFlagsExternal())) {
                return List.of(DUPLICATE_FLAG_ERROR);
            }
        }
        return List.of();
    }

    /**
     * Checks that a support-flags submission does not give any party more than one Active or Requested
     * flag of the same code, counting the flags already saved on that party as well as the submitted ones.
     *
     * <p>Each support entry is matched to its saved party by id. Other (OT0001) may appear more than once.
     *
     * @param partySupport  the submitted support flags, one entry per party
     * @param storedParties the case's saved parties
     * @return the error messages to show, or an empty list when the submission can be saved
     */
    public List<String> validatePartySupportFlags(List<ListValue<PartySupport>> partySupport,
                                                  Collection<PartyEntity> storedParties) {
        if (partySupport == null || partySupport.isEmpty()) {
            return List.of();
        }

        Map<String, PartyEntity> storedPartiesById = mapPartiesById(storedParties);
        for (ListValue<PartySupport> supportValue : partySupport) {
            PartySupport support = supportValue == null ? null : supportValue.getValue();
            if (support == null) {
                continue;
            }
            PartyEntity storedParty = storedPartiesById.get(supportValue.getId());
            if (hasDuplicateFlagCode(storedParty, support.getSupportFlags())) {
                return List.of(DUPLICATE_FLAG_ERROR);
            }
        }
        return List.of();
    }

    /**
     * Checks that submitted flags would not leave the party with more than one Active or Requested flag
     * of the same code once combined with the flags already saved on it.
     *
     * <p>A saved flag that is also in the submission (same id) is counted once, using its submitted
     * status. Saved flags include those a caseworker added, which the citizen journey never sends back.
     *
     * @param storedParty    the saved party the flags are for, or null when there is none
     * @param submittedFlags the flags being saved
     * @return the error messages to show, or an empty list when the submission can be saved
     */
    public List<String> validateAgainstStoredFlags(PartyEntity storedParty, Flags submittedFlags) {
        if (hasDuplicateFlagCode(storedParty, submittedFlags)) {
            return List.of(DUPLICATE_FLAG_ERROR);
        }
        return List.of();
    }

    /**
     * Mid-event for the CreateFlags and ManageFlags pages. Runs the duplicate flag check and returns
     * the response used to show any errors on Continue.
     */
    public AboutToStartOrSubmitResponse<PCSCase, State> validateFlagsPage(CaseDetails<PCSCase, State> details,
                                                                          CaseDetails<PCSCase, State> detailsBefore) {
        PCSCase caseData = details.getData();
        // Create Flags uses allDefendants, Manage Flags uses parties
        List<String> errors = validatePartyFlags(caseData.getAllDefendants());
        if (errors.isEmpty()) {
            errors = validatePartyFlags(caseData.getParties());
        }
        return textAreaValidationService.createValidationResponse(caseData, errors);
    }

    private boolean hasDuplicateFlagCode(Flags... flagCollections) {
        Map<String, Integer> countsByFlagCode = new HashMap<>();
        for (Flags flags : flagCollections) {
            addActiveOrRequestedCounts(flags, countsByFlagCode);
        }
        return countsByFlagCode.values().stream().anyMatch(count -> count > 1);
    }

    private boolean hasDuplicateFlagCode(PartyEntity storedParty, Flags submittedFlags) {
        Map<String, Integer> countsByFlagCode = new HashMap<>();
        addActiveOrRequestedCounts(submittedFlags, countsByFlagCode);
        addStoredActiveOrRequestedCounts(storedParty, submittedFlagIds(submittedFlags), countsByFlagCode);
        return countsByFlagCode.values().stream().anyMatch(count -> count > 1);
    }

    private void addStoredActiveOrRequestedCounts(PartyEntity storedParty,
                                                  Set<String> submittedFlagIds,
                                                  Map<String, Integer> countsByFlagCode) {
        if (storedParty == null || storedParty.getDefendantFlags() == null) {
            return;
        }
        for (CasePartyFlagEntity storedFlag : storedParty.getDefendantFlags()) {
            if (storedFlag == null || isResubmitted(storedFlag, submittedFlagIds)) {
                continue;
            }
            String flagCode = storedFlag.getFlagRefData() == null ? null : storedFlag.getFlagRefData().getFlagCode();
            if (flagCode == null || OTHER_FLAG_CODE.equals(flagCode)) {
                continue;
            }
            if (ACTIVE_STATUS.equals(storedFlag.getDefaultStatus())
                || REQUESTED_STATUS.equals(storedFlag.getDefaultStatus())) {
                countsByFlagCode.merge(flagCode, 1, Integer::sum);
            }
        }
    }

    private static boolean isResubmitted(CasePartyFlagEntity storedFlag, Set<String> submittedFlagIds) {
        return storedFlag.getId() != null && submittedFlagIds.contains(storedFlag.getId().toString());
    }

    private static Set<String> submittedFlagIds(Flags submittedFlags) {
        if (submittedFlags == null || submittedFlags.getDetails() == null) {
            return Set.of();
        }
        return submittedFlags.getDetails().stream()
            .filter(Objects::nonNull)
            .map(ListValue::getId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
    }

    private static Map<String, PartyEntity> mapPartiesById(Collection<PartyEntity> parties) {
        Map<String, PartyEntity> partiesById = new HashMap<>();
        if (parties == null) {
            return partiesById;
        }
        for (PartyEntity party : parties) {
            if (party != null && party.getId() != null) {
                partiesById.put(party.getId().toString(), party);
            }
        }
        return partiesById;
    }

    private void addActiveOrRequestedCounts(Flags flags, Map<String, Integer> countsByFlagCode) {
        if (flags == null || flags.getDetails() == null) {
            return;
        }
        for (ListValue<FlagDetail> detailValue : flags.getDetails()) {
            FlagDetail detail = detailValue == null ? null : detailValue.getValue();
            if (detail == null || detail.getFlagCode() == null || OTHER_FLAG_CODE.equals(detail.getFlagCode())) {
                continue;
            }
            if (CaseFlagService.isCaseFlagActive(detail) || CaseFlagService.isCaseFlagRequested(detail)) {
                countsByFlagCode.merge(detail.getFlagCode(), 1, Integer::sum);
            }
        }
    }
}
