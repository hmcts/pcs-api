package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.wales;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundReason;
import uk.gov.hmcts.reform.pcs.ccd.page.CommonPageContent;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService.FieldValidation;

import java.util.List;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.WALES;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.and;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.fieldContains;

/**
 * One "Reasons for possession" page for a private landlord's "Other" occupation contract, with a section for each
 * chosen ground but rent arrears, as England's short list has.
 */
@Component
@AllArgsConstructor
public class PrivateLandlordOtherContractReasonsWalesPage implements CcdPageConfiguration {

    public static final String PAGE_ID = "privateLandlordOtherContractReasonsWales";

    private static final String GROUNDS_FIELD = "privateLandlordOtherContractGroundsWales";
    private static final String MAKING_A_CLAIM_UNDER_THIS_GROUND =
        "Why are you making a claim for possession under this ground?";
    private static final String CLAIMING_POSSESSION = "Why are you claiming possession?";

    private final TextAreaValidationService textAreaValidationService;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page(PAGE_ID, this::midEvent)
            .pageLabel("Reasons for possession")
            .showCondition(and(WALES,
                               "showPrivateLandlordOtherContractGroundsWales=\"Yes\"",
                               "showPrivateLandlordOtherContractReasonsWales=\"Yes\""))
            .label(PAGE_ID + "-lineSeparator", "---")
            .complex(PCSCase::getPrivateLandlordClaim)
            .complex(PrivateLandlordClaim::getPrivateLandlordOtherContractReasonsWales)
                .label(PAGE_ID + "-antiSocial-label",
                       heading("Antisocial behaviour", MAKING_A_CLAIM_UNDER_THIS_GROUND),
                       chosen(IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL))
                .mandatory(IntroductoryDemotedOtherGroundReason::getAntiSocialBehaviourGround,
                           chosen(IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL))
                .label(PAGE_ID + "-breachOfTenancy-label",
                       heading("Breach of the tenancy", MAKING_A_CLAIM_UNDER_THIS_GROUND),
                       chosen(IntroductoryDemotedOrOtherGrounds.BREACH_OF_THE_TENANCY))
                .mandatory(IntroductoryDemotedOtherGroundReason::getBreachOfTheTenancyGround,
                           chosen(IntroductoryDemotedOrOtherGrounds.BREACH_OF_THE_TENANCY))
                .label(PAGE_ID + "-absoluteGrounds-label",
                       heading("Absolute grounds", CLAIMING_POSSESSION),
                       chosen(IntroductoryDemotedOrOtherGrounds.ABSOLUTE_GROUNDS))
                .mandatory(IntroductoryDemotedOtherGroundReason::getAbsoluteGrounds,
                           chosen(IntroductoryDemotedOrOtherGrounds.ABSOLUTE_GROUNDS))
                .label(PAGE_ID + "-otherGround-label",
                       heading("Other grounds", CLAIMING_POSSESSION),
                       chosen(IntroductoryDemotedOrOtherGrounds.OTHER))
                .mandatory(IntroductoryDemotedOtherGroundReason::getOtherGround,
                           chosen(IntroductoryDemotedOrOtherGrounds.OTHER))
            .done()
            .done()
            .label(PAGE_ID + "-saveAndReturn", CommonPageContent.SAVE_AND_RETURN);
    }

    private static String chosen(IntroductoryDemotedOrOtherGrounds ground) {
        return fieldContains(GROUNDS_FIELD, ground);
    }

    private static String heading(String ground, String question) {
        return """
            <h2 class="govuk-heading-l">%s</h2>
            <h3 class="govuk-heading-m">%s</h3>
            """.formatted(ground, question);
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> detailsBefore) {
        PCSCase caseData = details.getData();
        IntroductoryDemotedOtherGroundReason reasons =
            caseData.privateLandlordClaim().getPrivateLandlordOtherContractReasonsWales();
        if (reasons == null) {
            return AboutToStartOrSubmitResponse.<PCSCase, State>builder().data(caseData).build();
        }
        List<String> errors = textAreaValidationService.validateMultipleTextAreas(
            FieldValidation.of(reasons.getAntiSocialBehaviourGround(), "Antisocial behaviour",
                               TextAreaValidationService.MEDIUM_TEXT_LIMIT),
            FieldValidation.of(reasons.getBreachOfTheTenancyGround(), "Breach of the tenancy",
                               TextAreaValidationService.MEDIUM_TEXT_LIMIT),
            FieldValidation.of(reasons.getAbsoluteGrounds(), "Absolute grounds",
                               TextAreaValidationService.MEDIUM_TEXT_LIMIT),
            FieldValidation.of(reasons.getOtherGround(), "Other grounds",
                               TextAreaValidationService.MEDIUM_TEXT_LIMIT));
        return textAreaValidationService.createValidationResponse(caseData, errors);
    }

}
