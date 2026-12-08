package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.CanUploadNoticeServedDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.page.CommonPageContent;
import uk.gov.hmcts.reform.pcs.ccd.service.FileUploadValidationService;
import uk.gov.hmcts.reform.pcs.ccd.service.FileUploadValidationService.ConditionalDocumentUpload;
import uk.gov.hmcts.reform.pcs.ccd.service.NoticeDetailsService;
import uk.gov.hmcts.reform.pcs.ccd.service.PrivateLandlordNoticeMethods;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;

import java.util.List;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.NOT_PRIVATE_LANDLORD;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.PRIVATE_LANDLORD;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.and;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.fieldContains;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.fieldEquals;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.or;
import static uk.gov.hmcts.reform.pcs.ccd.service.FileUploadValidationService.NOTICE_DOCUMENT_REQUIRED;

@Component
@RequiredArgsConstructor
public class NoticeDetails implements CcdPageConfiguration {

    private final NoticeDetailsService noticeDetailsService;
    private final TextAreaValidationService textAreaValidationService;
    private final FileUploadValidationService fileUploadValidationService;

    private static final String NOTICE_SERVICE_METHOD_CONDITION = "notice_ServiceMethod=\"";
    private static final String NOTICE_SERVICE_METHODS_FIELD = "notice_ServiceMethods";
    private static final String PRIVATE_LANDLORD_UPLOAD_FIELD = "notice_PrivateLandlordAbleToUploadDocument";

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page("noticeDetails", this::midEvent)
            .pageLabel("Notice details")
            .showCondition("noticeServed=\"Yes\""
                               + " OR walesNoticeServed=\"Yes\"")
            .label("noticeDetails-separator", "---")
            .complex(PCSCase::getNoticeServedDetails)
            .mandatory(NoticeServedDetails::getServiceMethod, NOT_PRIVATE_LANDLORD)
            .mandatory(NoticeServedDetails::getServiceMethods, PRIVATE_LANDLORD)

            // First class post
            .label("noticeDetails-firstClassPost-section", """
                <h3 class="govuk-heading-s">By first class post or other service which provides for
                delivery on the next business day</h3>
                """, methodChosen(NoticeServiceMethod.FIRST_CLASS_POST))
            .optional(NoticeServedDetails::getPostedDate, methodChosen(NoticeServiceMethod.FIRST_CLASS_POST))

            // Delivered to permitted place
            .label("noticeDetails-deliveredPermittedPlace-section", """
                <h3 class="govuk-heading-s">By delivering it to or leaving it at a permitted place</h3>
                """, methodChosen(NoticeServiceMethod.DELIVERED_PERMITTED_PLACE))
            .optional(
                NoticeServedDetails::getDeliveredDate,
                methodChosen(NoticeServiceMethod.DELIVERED_PERMITTED_PLACE)
            )

            // Personally handed
            .label("noticeDetails-personallyHanded-section", """
                <h3 class="govuk-heading-s">By personally handing it to or leaving it with someone</h3>
                """, methodChosen(NoticeServiceMethod.PERSONALLY_HANDED))
            .optional(NoticeServedDetails::getPersonName, methodChosen(NoticeServiceMethod.PERSONALLY_HANDED))
            .optional(
                NoticeServedDetails::getHandedOverDateTime,
                singleChosen(NoticeServiceMethod.PERSONALLY_HANDED)
            )
            .optional(
                NoticeServedDetails::getHandedOverDate,
                methodTicked(NoticeServiceMethod.PERSONALLY_HANDED)
            )

            // Email
            .label("noticeDetails-email-section", """
                <h3 class="govuk-heading-s">By email</h3>
                """, methodChosen(NoticeServiceMethod.EMAIL))
            .optional(NoticeServedDetails::getEmailAddress, methodChosen(NoticeServiceMethod.EMAIL))
            .optional(
                NoticeServedDetails::getEmailSentDateTime,
                singleChosen(NoticeServiceMethod.EMAIL)
            )
            .optional(NoticeServedDetails::getEmailSentDate, methodTicked(NoticeServiceMethod.EMAIL))

            // Other electronic method
            .label("noticeDetails-otherElectronic-section", """
                <h3 class="govuk-heading-s">By other electronic method</h3>
                """, methodChosen(NoticeServiceMethod.OTHER_ELECTRONIC))
            .optional(
                NoticeServedDetails::getOtherElectronicExplanation,
                methodChosen(NoticeServiceMethod.OTHER_ELECTRONIC)
            )
            .optional(
                NoticeServedDetails::getOtherElectronicDateTime,
                singleChosen(NoticeServiceMethod.OTHER_ELECTRONIC)
            )
            .optional(
                NoticeServedDetails::getOtherElectronicDate,
                methodTicked(NoticeServiceMethod.OTHER_ELECTRONIC)
            )

            // Other
            .label("noticeDetails-other-section", """
                <h3 class="govuk-heading-s">Other</h3>
                """, methodChosen(NoticeServiceMethod.OTHER))
            .optional(NoticeServedDetails::getOtherExplanation, methodChosen(NoticeServiceMethod.OTHER))
            .optional(
                NoticeServedDetails::getOtherDateTime,
                singleChosen(NoticeServiceMethod.OTHER)
            )
            .optional(NoticeServedDetails::getOtherDate, methodTicked(NoticeServiceMethod.OTHER))

            // Document upload section
            .label("noticeDetails-document-separator", "---")
            .mandatory(NoticeServedDetails::getAbleToUploadDocument, NOT_PRIVATE_LANDLORD)
            .mandatory(NoticeServedDetails::getPrivateLandlordAbleToUploadDocument, PRIVATE_LANDLORD)
            .optional(NoticeServedDetails::getDocuments,
                    or("notice_AbleToUploadDocument=\"Yes\"",
                       fieldEquals(PRIVATE_LANDLORD_UPLOAD_FIELD, VerticalYesNo.YES)))
            .mandatory(NoticeServedDetails::getUnableToUploadReason,
                    or("notice_AbleToUploadDocument=\"No\"",
                       fieldEquals(PRIVATE_LANDLORD_UPLOAD_FIELD, VerticalYesNo.NO)))
            .label("noticeDetails-saveAndReturn", CommonPageContent.SAVE_AND_RETURN);
    }

    private static String methodTicked(NoticeServiceMethod method) {
        return and(PRIVATE_LANDLORD, fieldContains(NOTICE_SERVICE_METHODS_FIELD, method));
    }

    private static String singleChosen(NoticeServiceMethod method) {
        return and(NOT_PRIVATE_LANDLORD, NOTICE_SERVICE_METHOD_CONDITION + method + "\"");
    }

    // CCD rejects an OR of AND groups, so the shared fields show on either model's answer. Changing the claimant
    // type clears the other model's answers (SelectClaimantType), so only one of them can be set.
    private static String methodChosen(NoticeServiceMethod method) {
        return or(NOTICE_SERVICE_METHOD_CONDITION + method + "\"", fieldContains(NOTICE_SERVICE_METHODS_FIELD, method));
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> detailsBefore) {
        PCSCase caseData = details.getData();

        if (caseData.getClaimantTypePrivateLandlord() == YesOrNo.YES) {
            return privateLandlordMidEvent(caseData);
        }

        NoticeServedDetails noticeServedDetails = caseData.getNoticeServedDetails();
        boolean ableToUploadDocument =
            CanUploadNoticeServedDocument.Yes.equals(noticeServedDetails.getAbleToUploadDocument());

        if (ableToUploadDocument) {
            noticeServedDetails.setUnableToUploadReason(null);
        }

        List<String> validationErrors = noticeDetailsService.validateNoticeDetails(caseData);

        if (ableToUploadDocument) {
            validationErrors.addAll(
                fileUploadValidationService.validateConditionalDocuments(List.of(
                    new ConditionalDocumentUpload(true, noticeServedDetails.getDocuments(),
                        NOTICE_DOCUMENT_REQUIRED)))
            );
        }

        return textAreaValidationService.createValidationResponse(caseData, validationErrors);
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> privateLandlordMidEvent(PCSCase caseData) {
        NoticeServedDetails noticeServedDetails = caseData.getNoticeServedDetails();
        PrivateLandlordNoticeMethods.clearUntickedMethods(noticeServedDetails);

        boolean ableToUploadDocument =
            noticeServedDetails.getPrivateLandlordAbleToUploadDocument() == VerticalYesNo.YES;
        if (ableToUploadDocument) {
            noticeServedDetails.setUnableToUploadReason(null);
        } else if (noticeServedDetails.getPrivateLandlordAbleToUploadDocument() == VerticalYesNo.NO) {
            noticeServedDetails.setDocuments(null);
        }

        List<String> validationErrors =
            noticeDetailsService.validatePrivateLandlordNoticeDetails(noticeServedDetails);

        if (ableToUploadDocument) {
            validationErrors.addAll(
                fileUploadValidationService.validateConditionalDocuments(List.of(
                    new ConditionalDocumentUpload(true, noticeServedDetails.getDocuments(),
                        NOTICE_DOCUMENT_REQUIRED)))
            );
        }

        return textAreaValidationService.createValidationResponse(caseData, validationErrors);
    }
}
