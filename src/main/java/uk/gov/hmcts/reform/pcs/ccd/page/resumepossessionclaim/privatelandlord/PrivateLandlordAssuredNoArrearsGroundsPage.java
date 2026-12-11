package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGroundOption;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.page.CommonPageContent;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.util.PossessionGroundsValidationUtil;

import java.util.Collection;
import java.util.stream.Stream;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.ENGLAND;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.NEVER_SHOW;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.and;
import static uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord.PrivateLandlordPageContent.ASSURED_TENANCY;
import static uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord.PrivateLandlordPageContent.GROUNDS_INFO;
import static uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord.PrivateLandlordPageContent.PLEASE_SELECT_AT_LEAST_ONE_GROUND;

/**
 * The private landlord's assured tenancy grounds when the claim is not for rent arrears. The rent arrears grounds
 * are offered here too, and need no reason.
 */
@Component
@AllArgsConstructor
public class PrivateLandlordAssuredNoArrearsGroundsPage implements CcdPageConfiguration {

    public static final String PAGE_ID = "privateLandlordAssuredNoArrearsGrounds";

    private final PossessionGroundsValidationUtil possessionGroundsValidationUtil;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page(PAGE_ID, this::midEvent)
            .pageLabel("What are your grounds for possession?")
            .showCondition(and("claimDueToRentArrears=\"No\"", ASSURED_TENANCY, ENGLAND))
            .label(PAGE_ID + "-info", GROUNDS_INFO)
            .complex(PCSCase::getPrivateLandlordClaim)
            .complex(PrivateLandlordClaim::getGroundsForPossession)
                .readonly(PrivateLandlordGroundsForPossession::getShowAssuredReasonsPage, NEVER_SHOW, true)
                .optional(PrivateLandlordGroundsForPossession::getNoArrearsMandatoryGrounds)
                .optional(PrivateLandlordGroundsForPossession::getNoArrearsDiscretionaryGrounds)
                .optional(PrivateLandlordGroundsForPossession::getNoArrearsOtherGround)
                .mandatory(PrivateLandlordGroundsForPossession::getNoArrearsOtherGroundDescription,
                           "plGrounds_NoArrearsOtherGroundCONTAINS\"OTHER\"")
            .done()
            .done()
            .label(PAGE_ID + "-saveAndReturn", CommonPageContent.SAVE_AND_RETURN);
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> detailsBefore) {
        PCSCase caseData = details.getData();
        PrivateLandlordGroundsForPossession grounds = caseData.privateLandlordClaim().getGroundsForPossession();

        if (grounds == null || !PossessionGroundsValidationUtil.hasAtLeastOneGround(
            grounds.getNoArrearsMandatoryGrounds(), grounds.getNoArrearsDiscretionaryGrounds(),
            grounds.getNoArrearsOtherGround())) {
            return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
                .errorMessageOverride(PLEASE_SELECT_AT_LEAST_ONE_GROUND)
                .build();
        }

        boolean groundNeedingReason = Stream.of(grounds.getNoArrearsMandatoryGrounds(),
                                                grounds.getNoArrearsDiscretionaryGrounds())
            .flatMap(PrivateLandlordAssuredNoArrearsGroundsPage::stream)
            .anyMatch(option -> !option.getGround().isRentArrears());
        boolean otherGround = !CollectionUtils.isEmpty(grounds.getNoArrearsOtherGround());
        grounds.setShowAssuredReasonsPage(YesOrNo.from(groundNeedingReason || otherGround));

        return possessionGroundsValidationUtil.validateOtherGroundDescription(
            caseData, grounds.getNoArrearsOtherGroundDescription());
    }

    private static Stream<? extends PrivateLandlordAssuredGroundOption> stream(
        Collection<? extends PrivateLandlordAssuredGroundOption> options) {
        return options == null ? Stream.empty() : options.stream();
    }

}
