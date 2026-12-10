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

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@AllArgsConstructor
public class PartyFlagDuplicateValidator {

    static final String OTHER_FLAG_CODE = "OT0001";
    public static final String DUPLICATE_FLAG_ERROR = "More than one of the same flag cannot be added";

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
     * flag of the same code. Other (OT0001) may appear more than once.
     *
     * @return the error messages to show, or an empty list when the submission can be saved
     */
    public List<String> validatePartySupportFlags(List<ListValue<PartySupport>> partySupport) {
        if (partySupport == null || partySupport.isEmpty()) {
            return List.of();
        }

        for (ListValue<PartySupport> supportValue : partySupport) {
            PartySupport support = supportValue == null ? null : supportValue.getValue();
            if (support == null) {
                continue;
            }
            if (hasDuplicateFlagCode(support.getSupportFlags())) {
                return List.of(DUPLICATE_FLAG_ERROR);
            }
        }
        return List.of();
    }

    public List<String> validateSubmittedFlags(Flags submittedFlags) {
        if (hasDuplicateFlagCode(submittedFlags)) {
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
