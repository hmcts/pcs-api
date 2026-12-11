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
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGroundReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGroundReasonsFields;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory;
import uk.gov.hmcts.reform.pcs.ccd.page.CommonPageContent;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService.FieldValidation;

import java.util.List;
import java.util.Map;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.ENGLAND;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.and;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.or;
import static uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord.PrivateLandlordPageContent.ASSURED_TENANCY;
import static uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord.PrivateLandlordPageContent.reasonHeading;

/**
 * One "Reasons for possession" page for the private landlord's assured grounds, whichever grounds page they were
 * chosen on, with a section for each chosen ground that needs a reason, in the grounds pages' order.
 */
@Component
@AllArgsConstructor
public class PrivateLandlordAssuredGroundsReasonsPage implements CcdPageConfiguration {

    public static final String PAGE_ID = "privateLandlordAssuredGroundsReasons";

    private final TextAreaValidationService textAreaValidationService;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        var reasons = pageBuilder
            .page(PAGE_ID, this::midEvent)
            .pageLabel("Reasons for possession")
            .showCondition(and(
                ASSURED_TENANCY,
                "plGrounds_ShowAssuredReasonsPage=\"Yes\"",
                "(claimDueToRentArrears=\"No\" OR hasOtherAdditionalGrounds=\"Yes\")",
                ENGLAND))
            .label(PAGE_ID + "-lineSeparator", "---")
            .complex(PCSCase::getPrivateLandlordClaim)
            .complex(PrivateLandlordClaim::getAssuredGroundReasons);

        for (Map.Entry<PrivateLandlordAssuredGround, PrivateLandlordAssuredGroundReasons.ReasonField> entry
            : PrivateLandlordAssuredGroundReasonsFields.REASON_FIELDS.entrySet()) {
            PrivateLandlordAssuredGround ground = entry.getKey();
            String showCondition = chosen(ground);
            String heading = ground == PrivateLandlordAssuredGround.OTHER ? "Other grounds" : ground.getLegalRepLabel();
            reasons
                .label("reason-" + ground.name(), reasonHeading(heading), showCondition)
                .mandatory(entry.getValue(), showCondition);
        }

        reasons.done().done()
            .label(PAGE_ID + "-saveAndReturn", CommonPageContent.SAVE_AND_RETURN);
    }

    /**
     * The ground is ticked on the additional grounds page or on the no rent arrears grounds page. Only one of them
     * holds grounds, as the other route's answers are cleared.
     */
    static String chosen(PrivateLandlordAssuredGround ground) {
        if (ground == PrivateLandlordAssuredGround.OTHER) {
            return or("plGrounds_AdditionalOtherGroundCONTAINS\"OTHER\"",
                      "plGrounds_NoArrearsOtherGroundCONTAINS\"OTHER\"");
        }
        String group = ground.getCategory() == ClaimGroundCategory.PRIVATE_LANDLORD_ASSURED_MANDATORY
            ? "MandatoryGrounds" : "DiscretionaryGrounds";
        return or("plGrounds_Additional%sCONTAINS\"%s\"".formatted(group, ground.name()),
                  "plGrounds_NoArrears%sCONTAINS\"%s\"".formatted(group, ground.name()));
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> detailsBefore) {
        PCSCase caseData = details.getData();
        PrivateLandlordAssuredGroundReasons reasons = caseData.privateLandlordClaim().getAssuredGroundReasons();
        if (reasons == null) {
            return AboutToStartOrSubmitResponse.<PCSCase, State>builder().data(caseData).build();
        }

        List<String> errors = textAreaValidationService.validateMultipleTextAreas(
            PrivateLandlordAssuredGroundReasonsFields.REASON_FIELDS.entrySet().stream()
                .map(entry -> FieldValidation.of(
                    entry.getValue().get(reasons),
                    entry.getKey() == PrivateLandlordAssuredGround.OTHER
                        ? "Other grounds" : entry.getKey().getLegalRepLabel(),
                    TextAreaValidationService.MEDIUM_TEXT_LIMIT))
                .toArray(FieldValidation[]::new));
        return textAreaValidationService.createValidationResponse(caseData, errors);
    }

}
