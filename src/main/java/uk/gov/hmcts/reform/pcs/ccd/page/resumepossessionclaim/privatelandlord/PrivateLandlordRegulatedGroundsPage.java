package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.page.CommonPageContent;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.util.PossessionGroundsValidationUtil;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.ENGLAND;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.NEVER_SHOW;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.and;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.or;
import static uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession.OTHER_GROUNDS_DETAILS_LABEL;
import static uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord.PrivateLandlordPageContent.GROUNDS_INFO;
import static uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord.PrivateLandlordPageContent.PLEASE_SELECT_AT_LEAST_ONE_GROUND;
import static uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord.PrivateLandlordPageContent.REGULATED_TENANCY;

/**
 * The grounds for a private landlord's regulated tenancy (Rent Act 1977), straight after the tenancy page.
 */
@Component
@AllArgsConstructor
public class PrivateLandlordRegulatedGroundsPage implements CcdPageConfiguration {

    public static final String PAGE_ID = "privateLandlordRegulatedGrounds";

    private final TextAreaValidationService textAreaValidationService;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page(PAGE_ID, this::midEvent)
            .pageLabel("What are your grounds for possession?")
            .showCondition(and(REGULATED_TENANCY, ENGLAND))
            .label(PAGE_ID + "-info", GROUNDS_INFO)
            .complex(PCSCase::getPrivateLandlordClaim)
            .complex(PrivateLandlordClaim::getGroundsForPossession)
                .readonly(PrivateLandlordGroundsForPossession::getShowRegulatedReasonsPage, NEVER_SHOW, true)
                .optional(PrivateLandlordGroundsForPossession::getRegulatedMandatoryGrounds)
                .optional(PrivateLandlordGroundsForPossession::getRegulatedDiscretionaryGrounds)
                .mandatory(PrivateLandlordGroundsForPossession::getRegulatedOtherGroundDescription,
                           or("plGrounds_RegulatedMandatoryGroundsCONTAINS\"OTHERS\"",
                              "plGrounds_RegulatedDiscretionaryGroundsCONTAINS\"OTHERS\""))
            .done()
            .done()
            .label(PAGE_ID + "-saveAndReturn", CommonPageContent.SAVE_AND_RETURN);
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> detailsBefore) {
        PCSCase caseData = details.getData();
        PrivateLandlordGroundsForPossession grounds = caseData.privateLandlordClaim().getGroundsForPossession();
        if (grounds == null || !PossessionGroundsValidationUtil.hasAtLeastOneGround(
            grounds.getRegulatedMandatoryGrounds(), grounds.getRegulatedDiscretionaryGrounds(), null)) {
            return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
                .errorMessageOverride(PLEASE_SELECT_AT_LEAST_ONE_GROUND)
                .build();
        }

        List<String> errors = textAreaValidationService.validateSingleTextArea(
            grounds.getRegulatedOtherGroundDescription(), OTHER_GROUNDS_DETAILS_LABEL,
            TextAreaValidationService.MEDIUM_TEXT_LIMIT);
        if (!errors.isEmpty()) {
            return textAreaValidationService.createValidationResponse(caseData, errors);
        }

        if (!grounds.hasRegulatedOthers()) {
            grounds.setRegulatedOtherGroundDescription(null);
        }
        if (!grounds.hasRegulatedGround1()) {
            clearOwedRent(caseData, grounds);
        }

        boolean groundNeedingReason = Stream.concat(
                valuesOf(grounds.getRegulatedMandatoryGrounds()).stream()
                    .map(PrivateLandlordRegulatedMandatoryGround::getGround),
                valuesOf(grounds.getRegulatedDiscretionaryGrounds()).stream()
                    .map(PrivateLandlordRegulatedDiscretionaryGround::getGround))
            .anyMatch(Objects::nonNull);
        grounds.setShowRegulatedReasonsPage(YesOrNo.from(groundNeedingReason));

        return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
            .data(caseData)
            .build();
    }

    // Without Ground 1 the claim is not for rent arrears, so the owed rent answer and the rent answers go.
    private static void clearOwedRent(PCSCase caseData, PrivateLandlordGroundsForPossession grounds) {
        if (grounds.getRegulatedOwedRent() == VerticalYesNo.YES) {
            caseData.setRentDetails(new RentDetails());
            caseData.setRentArrears(new RentArrearsSection());
        }
        grounds.setRegulatedOwedRent(null);
    }

    private static <T> Set<T> valuesOf(Set<T> values) {
        return values == null ? Set.of() : values;
    }

}
