package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.FeatureFlags;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.exception.UnsubmittedDataException;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.NEVER_SHOW;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.resumePossessionClaim;

@Slf4j
@AllArgsConstructor
@Service
public class ResumeClaim implements CcdPageConfiguration {

    private final DraftCaseDataService draftCaseDataService;
    private final ModelMapper modelMapper;
    private final FeatureToggleService featureToggleService;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page("resumeClaim", this::midEvent)
            .pageLabel("Resume claim")
            .showCondition("hasUnsubmittedCaseData=\"Yes\"")
            .readonly(PCSCase::getHasUnsubmittedCaseData, NEVER_SHOW)
            .label("resumeClaim-info", """
                ---
                <p class="govuk-body">

                Your previous answers have been saved. You can either:

                <ul class="govuk-list">
                  <li class="govuk-!-font-size-19">resume your claim using your saved answers</li>
                  <li class="govuk-!-font-size-19">start your claim again from the beginning</li>
                </ul>

                If you resume your claim using your saved answers, you must select ‘Continue’ at the bottom of each
                page until you reach the question you’d like to continue your claim from.

                </p>
                """)
            .mandatory(PCSCase::getResumeClaimKeepAnswers);

    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> detailsBefore) {

        long caseReference = details.getId();
        PCSCase caseData = details.getData();

        log.debug("Resuming claim - keep existing answers = " + caseData.getResumeClaimKeepAnswers());

        if (caseData.getResumeClaimKeepAnswers() == YesOrNo.YES) {
            final List<DynamicStringListElement> claimantTypeOptions = claimantTypeOptions(caseData);
            final FeatureFlags currentFeatureFlags = caseData.getFeatureFlags();
            caseData.setFeatureFlags(null);

            draftCaseDataService.getUnsubmittedCaseData(caseReference, resumePossessionClaim)
                .ifPresentOrElse(
                    unsubmittedCaseData -> modelMapper.map(unsubmittedCaseData, caseData),
                    () -> {
                        throw new UnsubmittedDataException("No unsubmitted case data found for case " + caseReference);
                    }
                );

            // Pages follow the flags read when this event started, not those saved with the draft.
            caseData.setFeatureFlags(currentFeatureFlags);
            if (!featureToggleService.isEnabled(FeatureFlag.LR_PRIVATE_LANDLORD_MAKE_A_CLAIM)) {
                caseData.setClaimMadeFor(null);
                caseData.setClientClaimantDetails(null);
            }

            // The draft keeps the options offered when it was saved; offer the ones the start callback chose now,
            // and drop a saved choice that is no longer offered so the user chooses again.
            DynamicStringList draftClaimantType = caseData.getClaimantType();
            if (claimantTypeOptions != null && draftClaimantType != null) {
                draftClaimantType.setListItems(claimantTypeOptions);
                String savedCode = draftClaimantType.getValueCode();
                if (savedCode != null && claimantTypeOptions.stream().noneMatch(o -> savedCode.equals(o.getCode()))) {
                    draftClaimantType.setValue(null);
                }
            }
        }

        return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
            .data(caseData)
            .build();
    }

    private static List<DynamicStringListElement> claimantTypeOptions(PCSCase caseData) {
        DynamicStringList claimantType = caseData.getClaimantType();
        if (claimantType == null || claimantType.getListItems() == null) {
            return null;
        }
        return List.copyOf(claimantType.getListItems());
    }

}
