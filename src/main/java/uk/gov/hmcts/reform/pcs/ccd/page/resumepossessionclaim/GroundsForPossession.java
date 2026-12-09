package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.page.CommonPageContent;
import uk.gov.hmcts.reform.pcs.ccd.service.PrivateLandlordTenancyAnswersCleaner;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.ENGLAND;

import java.util.Set;


@AllArgsConstructor
@Component
@Slf4j
public class GroundsForPossession implements CcdPageConfiguration {

    private final PrivateLandlordTenancyAnswersCleaner privateLandlordTenancyAnswersCleaner;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page("groundsForPossession", this::midEvent)
            .pageLabel("Grounds for possession")
            .showCondition("tenancy_TypeOfTenancyLicence!=\"SECURE_TENANCY\" "
                    + "AND tenancy_TypeOfTenancyLicence!=\"FLEXIBLE_TENANCY\" "
                    + "AND tenancy_TypeOfTenancyLicence!=\"INTRODUCTORY_TENANCY\" "
                    + "AND tenancy_TypeOfTenancyLicence!=\"DEMOTED_TENANCY\" "
                    + "AND tenancy_TypeOfTenancyLicence!=\"OTHER\" "
                    + "AND tenancy_PrivateLandlordTypeOfTenancyLicence!=\"REGULATED_TENANCY\" "
                    + "AND tenancy_PrivateLandlordTypeOfTenancyLicence!=\"EXCLUDED_TENANCY\" "
                    + "AND tenancy_PrivateLandlordTypeOfTenancyLicence!=\"OTHER\""
                    + " AND " + ENGLAND)
            .label("groundsForPossession-lineSeparator", "---")
            .mandatory(PCSCase::getClaimDueToRentArrears)
            .label("groundsForPossession-saveAndReturn", CommonPageContent.SAVE_AND_RETURN);
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> detailsBefore) {
        PCSCase caseData = details.getData();

        //resetting options
        if (caseData.isLegalRepPrivateLandlordClaim()) {
            privateLandlordTenancyAnswersCleaner.clearAssuredRouteNotTaken(caseData);
        } else if (caseData.getClaimDueToRentArrears() == YesOrNo.YES) {
            caseData.getNoRentArrearsGroundsOptions().setMandatoryGrounds(Set.of());
            caseData.getNoRentArrearsGroundsOptions().setDiscretionaryGrounds(Set.of());
        }
        return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
            .data(caseData)
            .build();
    }
}
