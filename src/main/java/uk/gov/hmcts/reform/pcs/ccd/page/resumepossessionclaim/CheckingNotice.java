package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.page.CommonPageContent;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.RentSectionRoutingService;

import java.util.List;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.ENGLAND;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.PRIVATE_LANDLORD;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.and;

@Component
@RequiredArgsConstructor
public class CheckingNotice implements CcdPageConfiguration {

    private final RentSectionRoutingService rentSectionRoutingService;
    private final TextAreaValidationService textAreaValidationService;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
                .page("checkingNotice", this::midEvent)
                .pageLabel("Notice of your intention to begin possession proceedings")
                .showCondition(ENGLAND)
                .label("checkingNotice-info",
                        """
                        ---
                        <section tabindex="0">
                        <p class="govuk-body">
                            You may have already served the defendants with notice of your intention to begin
                            possession proceedings. Notice periods vary between grounds and some do not
                            require any notice to be served. You should read the
                            <a href="https://www.gov.uk/government/publications/understanding-the-possession-action-process-guidance-for-landlords-and-tenants/understanding-the-possession-action-process-a-guide-for-private-landlords-in-england-and-wales"
                             rel="noreferrer noopener" target="_blank" class="govuk-link"> guidance on
                            possession notice periods (opens in new tab)</a>
                            to make sure your claim is valid.
                        </p>

                        <div class="govuk-warning-text">
                          <span class="govuk-warning-text__icon" aria-hidden="true">!</span>
                          <strong class="govuk-warning-text__text">
                            <span class="govuk-visually-hidden">Warning</span>
                                  A judge might not grant a possession order if you have not
                                  followed the correct notice procedure
                          </strong>
                        </div>
                        </section>
                        """)
                .mandatory(PCSCase::getNoticeServed)
                .complex(PCSCase::getPrivateLandlordClaim)
                    .mandatory(PrivateLandlordClaim::getNoticeNotServedReason,
                               and("noticeServed=\"No\"", PRIVATE_LANDLORD))
                .done()
                .label("checkingNotice-saveAndReturn", CommonPageContent.SAVE_AND_RETURN);
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> detailsBefore) {
        PCSCase caseData = details.getData();
        caseData.setShowRentSectionPage(rentSectionRoutingService.shouldShowRentSection(caseData));

        if (caseData.isPrivateLandlordCase()) {
            if (caseData.getNoticeServed() == YesOrNo.YES) {
                caseData.privateLandlordClaim().setNoticeNotServedReason(null);
            } else if (caseData.getNoticeServed() == YesOrNo.NO) {
                caseData.setNoticeServedDetails(new NoticeServedDetails());
                List<String> errors = textAreaValidationService.validateSingleTextArea(
                    caseData.privateLandlordClaim().getNoticeNotServedReason(),
                    PCSCase.NOTICE_NOT_SERVED_REASON_LABEL,
                    TextAreaValidationService.MEDIUM_TEXT_LIMIT
                );
                if (!errors.isEmpty()) {
                    return textAreaValidationService.createValidationResponse(caseData, errors);
                }
            }
        }

        return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
                .data(caseData)
                .build();
    }
}
