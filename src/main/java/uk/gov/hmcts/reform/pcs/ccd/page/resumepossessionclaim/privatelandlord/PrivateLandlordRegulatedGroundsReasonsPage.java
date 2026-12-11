package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGroundReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGroundReasonsFields;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory;
import uk.gov.hmcts.reform.pcs.ccd.page.CommonPageContent;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService.FieldValidation;

import java.util.List;
import java.util.Map;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.ENGLAND;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.and;
import static uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord.PrivateLandlordPageContent.REGULATED_TENANCY;
import static uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord.PrivateLandlordPageContent.reasonHeading;

/**
 * One "Reasons for possession" page for a regulated tenancy, with a section for each chosen ground but "Others",
 * mandatory grounds first, as the grounds page lists them.
 */
@Component
@AllArgsConstructor
public class PrivateLandlordRegulatedGroundsReasonsPage implements CcdPageConfiguration {

    public static final String PAGE_ID = "privateLandlordRegulatedGroundsReasons";

    private final TextAreaValidationService textAreaValidationService;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        var reasons = pageBuilder
            .page(PAGE_ID, this::midEvent)
            .pageLabel("Reasons for possession")
            .showCondition(and(REGULATED_TENANCY, "plGrounds_ShowRegulatedReasonsPage=\"Yes\"", ENGLAND))
            .label(PAGE_ID + "-lineSeparator", "---")
            .complex(PCSCase::getPrivateLandlordClaim)
            .complex(PrivateLandlordClaim::getRegulatedGroundReasons);

        for (Map.Entry<PrivateLandlordRegulatedGround, PrivateLandlordRegulatedGroundReasons.ReasonField> entry
            : PrivateLandlordRegulatedGroundReasonsFields.REASON_FIELDS.entrySet()) {
            PrivateLandlordRegulatedGround ground = entry.getKey();
            String showCondition = chosen(ground);
            reasons
                .label("reason-" + ground.name(), reasonHeading(ground.getLegalRepLabel()),
                       showCondition)
                .mandatory(entry.getValue(), showCondition);
        }

        reasons.done().done()
            .label(PAGE_ID + "-saveAndReturn", CommonPageContent.SAVE_AND_RETURN);
    }

    static String chosen(PrivateLandlordRegulatedGround ground) {
        String group = ground.getCategory() == ClaimGroundCategory.PRIVATE_LANDLORD_REGULATED_MANDATORY
            ? "MandatoryGrounds" : "DiscretionaryGrounds";
        return "plGrounds_Regulated%sCONTAINS\"%s\"".formatted(group, ground.name());
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> detailsBefore) {
        PCSCase caseData = details.getData();
        PrivateLandlordRegulatedGroundReasons reasons = caseData.privateLandlordClaim().getRegulatedGroundReasons();
        if (reasons == null) {
            return AboutToStartOrSubmitResponse.<PCSCase, State>builder().data(caseData).build();
        }

        List<String> errors = textAreaValidationService.validateMultipleTextAreas(
            PrivateLandlordRegulatedGroundReasonsFields.REASON_FIELDS.entrySet().stream()
                .map(entry -> FieldValidation.of(entry.getValue().get(reasons), entry.getKey().getLegalRepLabel(),
                                                 TextAreaValidationService.MEDIUM_TEXT_LIMIT))
                .toArray(FieldValidation[]::new));
        return textAreaValidationService.createValidationResponse(caseData, errors);
    }

}
