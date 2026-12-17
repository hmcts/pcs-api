package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.wales;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.EstateManagementGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.MandatoryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.PrivateLandlordDiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.page.CommonPageContent;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;
import uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation.FieldProblem;
import uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation.GroundsRules;
import uk.gov.hmcts.reform.pcs.ccd.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.NOT_PRIVATE_LANDLORD;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.PRIVATE_LANDLORD;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.WALES;
import static uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession.OTHER_GROUNDS_DETAILS_LABEL;

// Grounds for possession Standard Contract and Other Contract
@Component
@Slf4j
@AllArgsConstructor
public class GroundsForPossessionWalesPage implements CcdPageConfiguration {

    private static final String DISCRETIONARY_GROUNDS = "possessionGroundsWales_DiscretionaryGrounds";
    private static final String PRIVATE_LANDLORD_DISCRETIONARY_GROUNDS =
        "possessionGroundsWales_PrivateLandlordDiscretionaryGrounds";

    private final TextAreaValidationService textAreaValidationService;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page("groundsForPossessionWales", this::midEvent)
            .pageLabel("What are your grounds for possession?")
            .showCondition(WALES + " AND "
                + "(occupationLicenceTypeWales=\"STANDARD_CONTRACT\" OR occupationLicenceTypeWales=\"OTHER\")"
                + " AND showPrivateLandlordOtherContractGroundsWales!=\"Yes\"")
            .label(
                "groundsForPossessionWales-info",
                """
                  ---
                  <p>You may have already given the defendants notice of your intention to begin possession
                  proceedings. If you have, you should have written the grounds you’re making your claim under.
                  You should select these grounds here and select any extra grounds you’d like to add to your claim,
                  if you need to.</p>
                  <p class="govuk-body">
                    <a href="https://www.gov.wales/understanding-possession-action-process-guidance-tenants-contract-holders-html" class="govuk-link" rel="noreferrer noopener" target="_blank">More information about possession grounds (opens in new tab)</a>.
                  </p>
                """
            )
            .complex(PCSCase::getGroundsForPossessionWales)
                .optional(GroundsForPossessionWales::getDiscretionaryGrounds, NOT_PRIVATE_LANDLORD, true)
                .optional(GroundsForPossessionWales::getPrivateLandlordDiscretionaryGrounds, PRIVATE_LANDLORD)
                .mandatory(GroundsForPossessionWales::getPrivateLandlordOtherGroundsDetails,
                           ShowConditions.fieldContains(PRIVATE_LANDLORD_DISCRETIONARY_GROUNDS,
                                                        PrivateLandlordDiscretionaryGroundWales.OTHERS))
                .optional(
                    GroundsForPossessionWales::getEstateManagementGrounds,
                    ShowConditions.or(
                        ShowConditions.fieldContains(DISCRETIONARY_GROUNDS,
                                                     DiscretionaryGroundWales.ESTATE_MANAGEMENT_GROUNDS_S160),
                        ShowConditions.fieldContains(PRIVATE_LANDLORD_DISCRETIONARY_GROUNDS,
                                                     PrivateLandlordDiscretionaryGroundWales
                                                         .ESTATE_MANAGEMENT_GROUNDS_S160))
                )
                .optional(GroundsForPossessionWales::getMandatoryGrounds)
                .done()
            .label("groundsForPossessionWales-saveAndReturn", CommonPageContent.SAVE_AND_RETURN);
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(
        CaseDetails<PCSCase, State> details,
        CaseDetails<PCSCase, State> before) {

        PCSCase data = details.getData();
        List<String> errors = new ArrayList<>();

        GroundsForPossessionWales grounds = data.getGroundsForPossessionWales();
        if (grounds == null) {
            grounds = GroundsForPossessionWales.builder().build();
            data.setGroundsForPossessionWales(grounds);
        }

        boolean privateLandlord = data.isPrivateLandlordCase();
        if (privateLandlord) {
            grounds.setDiscretionaryGrounds(grounds.getPrivateLandlordDiscretionaryGrounds() == null
                                                ? null : grounds.chosenDiscretionaryGrounds());
            if (!grounds.hasPrivateLandlordOthers()) {
                grounds.setPrivateLandlordOtherGroundsDetails(null);
            }
        }

        Set<DiscretionaryGroundWales> discretionaryGrounds =
            Objects.requireNonNullElse(grounds.getDiscretionaryGrounds(), Set.of());
        Set<MandatoryGroundWales> mandatoryGrounds =
            Objects.requireNonNullElse(grounds.getMandatoryGrounds(), Set.of());
        Set<EstateManagementGroundsWales> estateManagementGrounds =
            Objects.requireNonNullElse(grounds.getEstateManagementGrounds(), Set.of());

        boolean hasDiscretionary = !discretionaryGrounds.isEmpty();
        boolean hasMandatory = !mandatoryGrounds.isEmpty();

        List<FieldProblem> groundProblems = GroundsRules.walesGrounds(
            hasDiscretionary || hasMandatory || grounds.hasPrivateLandlordOthers(),
            discretionaryGrounds.contains(DiscretionaryGroundWales.ESTATE_MANAGEMENT_GROUNDS_S160),
            estateManagementGrounds);
        if (groundProblems.contains(FieldProblem.required(GroundsRules.GROUNDS))) {
            errors.add("Please select at least one ground.");
        }

        errors.addAll(textAreaValidationService.validateSingleTextArea(
            grounds.getPrivateLandlordOtherGroundsDetails(), OTHER_GROUNDS_DETAILS_LABEL,
            TextAreaValidationService.MEDIUM_TEXT_LIMIT));

        if (groundProblems.contains(FieldProblem.required(GroundsRules.ESTATE_MANAGEMENT_GROUNDS))) {
            errors.add("Please select at least one ground in ‘Estate management grounds (section 160)’.");
        }

        if (!errors.isEmpty()) {
            return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
                .data(data)
                .errorMessageOverride(StringUtils.joinIfNotEmpty("\n", errors))
                .build();
        }

        // ASB/Reasons routing (from master)
        boolean hasRentArrears = discretionaryGrounds.contains(DiscretionaryGroundWales.RENT_ARREARS_S157)
                || mandatoryGrounds.contains(MandatoryGroundWales.SERIOUS_ARREARS_PERIODIC_S181)
                || mandatoryGrounds.contains(MandatoryGroundWales.SERIOUS_ARREARS_FIXED_TERM_S187);
        boolean hasASB = hasDiscretionary
                && discretionaryGrounds.contains(DiscretionaryGroundWales.ANTISOCIAL_BEHAVIOUR_S157);
        boolean hasOtherBreach = hasDiscretionary
                && discretionaryGrounds.contains(DiscretionaryGroundWales.OTHER_BREACH_OF_CONTRACT_S157);
        boolean hasEstateManagement = hasDiscretionary
                && discretionaryGrounds.contains(DiscretionaryGroundWales.ESTATE_MANAGEMENT_GROUNDS_S160);

        boolean hasMandatoryWithoutArrears = mandatoryGrounds.stream()
                .anyMatch(ground -> ground != MandatoryGroundWales.SERIOUS_ARREARS_PERIODIC_S181
                        && ground != MandatoryGroundWales.SERIOUS_ARREARS_FIXED_TERM_S187);

        // Determine if there are "other options" (anything that's not rent arrears or ASB)
        boolean hasOtherOptions = hasOtherBreach || hasEstateManagement || hasMandatoryWithoutArrears;

        // Routing rules based on options selected
        if (hasRentArrears && !hasASB && !hasOtherOptions) {
            data.setShowASBQuestionsPageWales(YesOrNo.NO);
            data.setShowReasonsForGroundsPageWales(YesOrNo.NO);
        } else if (hasASB && !hasOtherOptions) {
            data.setShowASBQuestionsPageWales(YesOrNo.YES);
            data.setShowReasonsForGroundsPageWales(YesOrNo.NO);
        } else if (hasOtherOptions) {
            data.setShowASBQuestionsPageWales(YesOrNo.NO);
            data.setShowReasonsForGroundsPageWales(YesOrNo.YES);
        } else {
            // Only a private landlord's "Others", which is described on this page
            data.setShowASBQuestionsPageWales(YesOrNo.NO);
            data.setShowReasonsForGroundsPageWales(YesOrNo.NO);
        }

        return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
            .data(data)
            .build();
    }
}
