package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredAdditionalOtherGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexibleDiscretionaryGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexibleDiscretionaryGroundsAlternativeAccomm;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexibleGroundsReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexibleMandatoryGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexibleMandatoryGroundsAlternativeAccomm;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexiblePossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.page.CommonPageContent;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.util.PossessionGroundsValidationUtil;

import java.util.Set;

import static uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexibleDiscretionaryGrounds.RENT_ARREARS_OR_BREACH_OF_TENANCY;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.ENGLAND;

@AllArgsConstructor
@Component
public class SecureOrFlexibleGroundsForPossession implements CcdPageConfiguration {

    private final PossessionGroundsValidationUtil possessionGroundsValidationUtil;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page("secureOrFlexibleGroundsForPossession", this::midEvent)
            .pageLabel("What are your grounds for possession?")
            .showCondition("(tenancy_TypeOfTenancyLicence=\"SECURE_TENANCY\""
                        + " OR tenancy_TypeOfTenancyLicence=\"FLEXIBLE_TENANCY\")"
                        + " AND " + ENGLAND)
            .label("secureOrFlexibleGroundsForPossession-info", """
               ---
               <p class="govuk-body" tabindex="0">
                  You may have already given the defendants notice of your intention to begin possession proceedings.
                  If you have, you should have written the grounds you’re making your claim under. You should select
                  these grounds here and any extra grounds you’d like to add to your claim, if you need to.
               </p>
               <p class="govuk-body">
                 <a href="https://england.shelter.org.uk/professional_resources/legal/possession_and_eviction/grounds_for_possession" class="govuk-link" rel="noreferrer noopener" target="_blank">More information about possession grounds (opens in new tab)</a>.
               </p>
               """)
            .complex(PCSCase::getSecureOrFlexiblePossessionGrounds)
            .optional(SecureOrFlexiblePossessionGrounds::getSecureOrFlexibleDiscretionaryGrounds)
            .optional(SecureOrFlexiblePossessionGrounds::getSecureOrFlexibleMandatoryGrounds)
            .mandatory(SecureOrFlexiblePossessionGrounds::getSecureAntisocialAdditionalGrounds,
                    ShowConditions.fieldContains("secureOrFlexibleMandatoryGrounds",
                            SecureOrFlexibleMandatoryGrounds.ANTI_SOCIAL))
            .optional(SecureOrFlexiblePossessionGrounds::getSecureOrFlexibleMandatoryGroundsAlt)
            .optional(SecureOrFlexiblePossessionGrounds::getSecureOrFlexibleDiscretionaryGroundsAlt)
            .optional(SecureOrFlexiblePossessionGrounds::getSecureOrFlexibleOtherGround)
            .mandatory(SecureOrFlexiblePossessionGrounds::getSecureOrFlexibleOtherGroundDescription,
                    ShowConditions.fieldContains("secureOrFlexibleOtherGround",
                            AssuredAdditionalOtherGround.OTHER))
            .done()
            .label("secureOrFlexibleGroundsForPossession-saveAndReturn", CommonPageContent.SAVE_AND_RETURN);
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> detailsBefore) {
        PCSCase caseData = details.getData();
        SecureOrFlexiblePossessionGrounds grounds = caseData.getSecureOrFlexiblePossessionGrounds();

        Set<SecureOrFlexibleDiscretionaryGrounds> discretionaryGrounds =
                grounds.getSecureOrFlexibleDiscretionaryGrounds();

        Set<SecureOrFlexibleDiscretionaryGroundsAlternativeAccomm> discretionaryGroundsAlt =
                grounds.getSecureOrFlexibleDiscretionaryGroundsAlt();

        Set<SecureOrFlexibleMandatoryGrounds> mandatoryGrounds = grounds.getSecureOrFlexibleMandatoryGrounds();

        Set<SecureOrFlexibleMandatoryGroundsAlternativeAccomm> mandatoryGroundsAlt =
                grounds.getSecureOrFlexibleMandatoryGroundsAlt();

        Set<AssuredAdditionalOtherGround> otherGrounds = grounds.getSecureOrFlexibleOtherGround();

        boolean hasOtherDiscretionaryGrounds = !CollectionUtils.isEmpty(discretionaryGrounds)
                && discretionaryGrounds
                .stream()
                .anyMatch(ground -> ground != RENT_ARREARS_OR_BREACH_OF_TENANCY
                );

        boolean hasOtherGround = !CollectionUtils.isEmpty(otherGrounds);

        if (CollectionUtils.isEmpty(discretionaryGrounds) && CollectionUtils.isEmpty(discretionaryGroundsAlt)
            && CollectionUtils.isEmpty(mandatoryGrounds) && CollectionUtils.isEmpty(mandatoryGroundsAlt)
            && !hasOtherGround) {
            return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
                .errorMessageOverride("Please select at least one ground")
                .build();
        } else if (!CollectionUtils.isEmpty(mandatoryGrounds)
                && mandatoryGrounds.contains(SecureOrFlexibleMandatoryGrounds.ANTI_SOCIAL)
                && CollectionUtils.isEmpty(grounds.getSecureAntisocialAdditionalGrounds())) {
            return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
                .errorMessageOverride("Please select at least one absolute ground for possession for antisocial "
                        + "behaviour")
                .build();
        }

        if (CollectionUtils.isEmpty(discretionaryGrounds)
                || !discretionaryGrounds.contains(RENT_ARREARS_OR_BREACH_OF_TENANCY)) {
            // Ground 1 not selected - clear rent arrears data
            caseData.setRentArrearsOrBreachOfTenancy(Set.of());
        }
        if (hasOtherDiscretionaryGrounds
                || !CollectionUtils.isEmpty(discretionaryGroundsAlt)
                || !CollectionUtils.isEmpty(mandatoryGrounds)
                || !CollectionUtils.isEmpty(mandatoryGroundsAlt)
                || hasOtherGround
        ) {
            caseData.setShowReasonsForGroundsPage(YesOrNo.YES);
        } else {
            caseData.setShowReasonsForGroundsPage(YesOrNo.NO);
        }
        if (!hasOtherGround) {
            clearOtherGroundAnswers(caseData, grounds);
        }

        return possessionGroundsValidationUtil.validateOtherGroundDescription(caseData,
                grounds.getSecureOrFlexibleOtherGroundDescription());
    }

    // Other not selected - clear any description and reason left from an earlier selection
    private static void clearOtherGroundAnswers(PCSCase caseData, SecureOrFlexiblePossessionGrounds grounds) {
        grounds.setSecureOrFlexibleOtherGroundDescription(null);
        SecureOrFlexibleGroundsReasons reasons = caseData.getSecureOrFlexibleGroundsReasons();
        if (reasons != null) {
            reasons.setSecureOrFlexibleOtherGroundReason(null);
        }
    }
}
