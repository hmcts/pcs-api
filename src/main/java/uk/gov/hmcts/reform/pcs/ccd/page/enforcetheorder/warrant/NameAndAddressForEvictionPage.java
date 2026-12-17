package uk.gov.hmcts.reform.pcs.ccd.page.enforcetheorder.warrant;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.NameAndAddressForEviction;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.WarrantDetails;
import uk.gov.hmcts.reform.pcs.ccd.page.enforcetheorder.ShowConditionsEnforcementType;

import static uk.gov.hmcts.reform.pcs.ccd.page.CommonPageContent.SAVE_AND_RETURN;

@Component
@AllArgsConstructor
public class NameAndAddressForEvictionPage implements CcdPageConfiguration {

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page("nameAndAddressForEviction", this::midEvent)
            .pageLabel("The name and address for the eviction")
            .showCondition(ShowConditionsEnforcementType.WARRANT_FLOW)
            .complex(PCSCase::getEnforcementOrder)
            .label("nameAndAddressForEviction-caption-hr", "<hr>")
            .label("nameAndAddressForEviction-caption",
                   "<h2 class=\"govuk-!-font-size-19\">Check the name and address for the eviction</h2>")
            .label("nameAndAddressForEviction-defendants-heading",
                   "<h3 class=\"govuk-!-font-size-19\">Defendants</h3>")
            .label("nameAndAddressForEviction-defendants-value", "${formattedDefendantNames}")
            .label("nameAndAddressForEviction-defendants-unknown",
                   "<div class=\"govuk-!-margin-bottom-2 govuk-!-font-size-19\">Person(s) unknown</div>",
                   "hasUnknownDefendants=\"Yes\"")
            .label("nameAndAddressForEviction-defendants-hr", "<hr>")
            .label("nameAndAddressForEviction-address-heading",
                   "<h3 class=\"govuk-!-font-size-19\">Address</h3>")
            .label("nameAndAddressForEviction-address-value", "${formattedPropertyAddress}")
            .label("nameAndAddressForEviction-address-hr", "<hr>")
            .complex(EnforcementOrder::getWarrantDetails)
            .complex(WarrantDetails::getNameAndAddressForEviction)
            .mandatory(NameAndAddressForEviction::getCorrectNameAndAddress)
            .done()
            .done()
            .done()
            .label("nameAndAddressForEviction-save-and-return", SAVE_AND_RETURN);
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(
        CaseDetails<PCSCase, State> details,
        CaseDetails<PCSCase, State> before) {

        PCSCase caseData = details.getData();

        // Set navigation flags based on user selection
        NameAndAddressForEviction nameAndAddress =
            caseData.getEnforcementOrder().getWarrantDetails().getNameAndAddressForEviction();

        VerticalYesNo correctNameAndAddress = nameAndAddress.getCorrectNameAndAddress();

        WarrantDetails warrantDetails = caseData.getEnforcementOrder().getWarrantDetails();

        if (correctNameAndAddress == VerticalYesNo.NO) {
            // Navigate to ChangeNameAddressPage
            warrantDetails.setShowChangeNameAddressPage(YesOrNo.YES);
            warrantDetails.setShowPeopleWhoWillBeEvictedPage(YesOrNo.NO);
        } else if (correctNameAndAddress == VerticalYesNo.YES) {
            warrantDetails.setShowChangeNameAddressPage(YesOrNo.NO);
        }

        // This is a 'temp' fix as the SuspendOrder page has been removed so the SOT page does not have a means of
        //  identifying which messaging to display until the business logic has been finalised.
        warrantDetails.setIsSuspendedOrder(VerticalYesNo.NO);

        return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
            .data(caseData)
            .build();
    }

}
