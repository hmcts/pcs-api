package uk.gov.hmcts.reform.pcs.ccd.page.claimantmakeanapplication;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppType;
import uk.gov.hmcts.reform.pcs.ccd.service.FileUploadValidationService;
import uk.gov.hmcts.reform.pcs.ccd.service.FileUploadValidationService.ConditionalDocumentUpload;
import uk.gov.hmcts.reform.pcs.ccd.util.ListValueUtils;

import java.util.List;
import java.util.Objects;

@AllArgsConstructor
@Component
public class UploadDocumentsOptional implements CcdPageConfiguration {

    private static final String INFO_MARKDOWN = """
        <p class="govuk-body govuk-!-margin-bottom-1">You can now upload copies of any supporting documents that you
        think are relevant to this application. This could include:</p>
        <ul class="govuk-list govuk-list--bullet">
          <li class="govuk-!-font-size-19">the letters you must have already sent to the defendants and occupiers
          warning them that you will make this application</li>
          <li class="govuk-!-font-size-19">evidence of any loss you’re experiencing due to a delay in eviction, such as
          a mortgage statement</li>
        </ul>
        """;

    private final FileUploadValidationService fileUploadValidationService;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page("uploadDocumentsOptional", this::midEvent)
            .pageLabel("Upload documents (optional)")
            .showCondition(ShowConditions.fieldEquals("xui_genapp_ApplicationType", GenAppType.TRANSFER_TO_HIGH_COURT))
            .label("cma-uploadDocumentsOptional-lineSeparator", "---")
            .label("cma-uploadDocumentsOptional-info", INFO_MARKDOWN)
            .list(PCSCase::getGenAppSupportingDocuments)
                .readonly(AdditionalDocument::getDocumentType, ShowConditions.NEVER_SHOW, true)
                .mandatory(AdditionalDocument::getDocumentTypeEngland,
                           ShowConditions.or(ShowConditions.ENGLAND, "documentTypeEngland=\"*\""))
                .mandatory(AdditionalDocument::getDocumentTypeWales,
                           ShowConditions.or(ShowConditions.WALES, "documentTypeWales=\"*\""))
                .mandatory(AdditionalDocument::getDocument)
                .done();
    }


    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> before) {

        List<String> uploadErrors = validateSupportingDocuments(details.getData());

        if (!uploadErrors.isEmpty()) {
            return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
                .errors(uploadErrors)
                .build();
        }

        return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
            .data(details.getData())
            .build();
    }

    private List<String> validateSupportingDocuments(PCSCase caseData) {
        return fileUploadValidationService.validateConditionalDocuments(
            List.of(
                new ConditionalDocumentUpload(false,
                                              supportingDocuments(caseData),
                                              null)
            ));
    }

    private static List<ListValue<Document>> supportingDocuments(PCSCase caseData) {
        return ListValueUtils.wrapListItems(ListValueUtils.unwrapListItems(caseData.getGenAppSupportingDocuments())
            .stream()
            .filter(Objects::nonNull)
            .map(AdditionalDocument::getDocument)
            .filter(Objects::nonNull)
            .toList());
    }

}
