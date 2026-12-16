package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.wales;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.EstateManagementGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.PrivateLandlordDiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractDiscretionaryGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractGroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractMandatoryGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.page.CommonPageContent;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;
import uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation.FieldProblem;
import uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation.GroundsRules;

import java.util.List;
import java.util.Objects;
import java.util.Set;

import static uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractDiscretionaryGroundsWales.ANTISOCIAL_BEHAVIOUR_S157;
import static uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractDiscretionaryGroundsWales.ESTATE_MANAGEMENT_GROUNDS_S160;
import static uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractDiscretionaryGroundsWales.OTHER_BREACH_OF_CONTRACT_S157;
import static uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractDiscretionaryGroundsWales.RENT_ARREARS_S157;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.NOT_PRIVATE_LANDLORD;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.PRIVATE_LANDLORD;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.WALES;
import static uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession.OTHER_GROUNDS_DETAILS_LABEL;

@Component
@AllArgsConstructor
public class SecureContractGroundsForPossessionWalesPage implements CcdPageConfiguration {

    private static final String DISCRETIONARY_GROUNDS = "secureGroundsWales_DiscretionaryGrounds";
    private static final String PRIVATE_LANDLORD_DISCRETIONARY_GROUNDS =
        "secureGroundsWales_PrivateLandlordDiscretionaryGrounds";

    private final TextAreaValidationService textAreaValidationService;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
                .page("secureOrFlexibleGroundsForPossessionWales", this::midEvent)
                .pageLabel("What are your grounds for possession?")
                .showCondition(
                        "occupationLicenceTypeWales=\"SECURE_CONTRACT\""
                        + " AND " + WALES
                )
                .label("secureOrFlexibleGroundsForPossessionWales-info", """
               ---
               <p>You may have already given the defendants notice of your intention to begin possession
               proceedings. If you have, you should have written the grounds you’re making your claim under.
               You should select these grounds here and any extra grounds you’d like to add to your claim,
               if you need to.</p>
               <p class="govuk-body">
                 <a href="https://www.gov.wales/understanding-possession-action-process-guidance-tenants-contract-holders-html" class="govuk-link" rel="noreferrer noopener" target="_blank">More information about possession grounds (opens in new tab)</a>.
               </p>
               """)
            .complex(PCSCase::getSecureContractGroundsForPossessionWales)
                .optional(SecureContractGroundsForPossessionWales::getDiscretionaryGrounds, NOT_PRIVATE_LANDLORD, true)
                .optional(SecureContractGroundsForPossessionWales::getPrivateLandlordDiscretionaryGrounds,
                          PRIVATE_LANDLORD)
                .mandatory(SecureContractGroundsForPossessionWales::getPrivateLandlordOtherGroundsDetails,
                           ShowConditions.fieldContains(PRIVATE_LANDLORD_DISCRETIONARY_GROUNDS,
                                                        PrivateLandlordDiscretionaryGroundWales.OTHERS))
                .optional(SecureContractGroundsForPossessionWales::getEstateManagementGrounds,
                          ShowConditions.or(
                              ShowConditions.fieldContains(DISCRETIONARY_GROUNDS, ESTATE_MANAGEMENT_GROUNDS_S160),
                              ShowConditions.fieldContains(PRIVATE_LANDLORD_DISCRETIONARY_GROUNDS,
                                                           PrivateLandlordDiscretionaryGroundWales
                                                               .ESTATE_MANAGEMENT_GROUNDS_S160))
                )
                .optional(SecureContractGroundsForPossessionWales::getMandatoryGrounds)
                .done()
                .label("secureOrFlexibleGroundsForPossessionWales-saveAndReturn", CommonPageContent.SAVE_AND_RETURN);
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
            CaseDetails<PCSCase, State> detailsBefore) {

        PCSCase caseData = details.getData();
        SecureContractGroundsForPossessionWales grounds = caseData.getSecureContractGroundsForPossessionWales();

        if (caseData.isPrivateLandlordCase()) {
            grounds.setDiscretionaryGrounds(grounds.getPrivateLandlordDiscretionaryGrounds() == null
                                                ? Set.of() : grounds.chosenDiscretionaryGrounds());
            if (!grounds.hasPrivateLandlordOthers()) {
                grounds.setPrivateLandlordOtherGroundsDetails(null);
            }
        }

        Set<SecureContractDiscretionaryGroundsWales> discretionaryGrounds =
            Objects.requireNonNullElse(grounds.getDiscretionaryGrounds(), Set.of());

        Set<SecureContractMandatoryGroundsWales> mandatoryGrounds =
            Objects.requireNonNullElse(grounds.getMandatoryGrounds(), Set.of());

        Set<EstateManagementGroundsWales> estateManagement =
            Objects.requireNonNullElse(grounds.getEstateManagementGrounds(), Set.of());

        List<FieldProblem> groundProblems = GroundsRules.walesGrounds(
            !discretionaryGrounds.isEmpty() || !mandatoryGrounds.isEmpty() || grounds.hasPrivateLandlordOthers(),
            discretionaryGrounds.contains(ESTATE_MANAGEMENT_GROUNDS_S160), estateManagement);
        if (groundProblems.contains(FieldProblem.required(GroundsRules.ESTATE_MANAGEMENT_GROUNDS))) {
            return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
                    .errorMessageOverride(
                        "Please select at least one ground in ‘Estate management grounds (section 160)’.")
                    .build();
        }

        if (groundProblems.contains(FieldProblem.required(GroundsRules.GROUNDS))) {
            return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
                    .errorMessageOverride("Please select at least one ground")
                    .build();
        }

        List<String> errors = textAreaValidationService.validateSingleTextArea(
            grounds.getPrivateLandlordOtherGroundsDetails(), OTHER_GROUNDS_DETAILS_LABEL,
            TextAreaValidationService.MEDIUM_TEXT_LIMIT);
        if (!errors.isEmpty()) {
            return textAreaValidationService.createValidationResponse(caseData, errors);
        }
        // ASB/Reasons routing (from master - conditional logic)
        boolean hasDiscretionary = !discretionaryGrounds.isEmpty();
        boolean hasMandatory = !mandatoryGrounds.isEmpty();

        boolean hasRentArrears = discretionaryGrounds.contains(RENT_ARREARS_S157);
        boolean hasASB = discretionaryGrounds.contains(ANTISOCIAL_BEHAVIOUR_S157);
        boolean hasOtherBreach = discretionaryGrounds.contains(OTHER_BREACH_OF_CONTRACT_S157);
        boolean hasEstateManagement = hasDiscretionary && discretionaryGrounds.contains(ESTATE_MANAGEMENT_GROUNDS_S160);

        // Determine if there are "other options" (anything that's not rent arrears or ASB)
        boolean hasOtherOptions = hasOtherBreach || hasEstateManagement || hasMandatory;

        // Routing rules based on options selected
        if (hasRentArrears && !hasASB && !hasOtherOptions) {
            caseData.setShowASBQuestionsPageWales(YesOrNo.NO);
            caseData.setShowReasonsForGroundsPageWales(YesOrNo.NO);
        } else if (hasASB && !hasOtherOptions) {
            caseData.setShowASBQuestionsPageWales(YesOrNo.YES);
            caseData.setShowReasonsForGroundsPageWales(YesOrNo.NO);
        } else if (hasOtherOptions) {
            caseData.setShowASBQuestionsPageWales(YesOrNo.NO);
            caseData.setShowReasonsForGroundsPageWales(YesOrNo.YES);
        } else {
            // Only a private landlord's "Others", which is described on this page
            caseData.setShowASBQuestionsPageWales(YesOrNo.NO);
            caseData.setShowReasonsForGroundsPageWales(YesOrNo.NO);
        }

        return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
                .data(caseData)
                .build();
    }

}
