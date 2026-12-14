package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.wales;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WalesDocuments;
import uk.gov.hmcts.reform.pcs.ccd.page.CommonPageContent;
import uk.gov.hmcts.reform.pcs.ccd.service.FileUploadValidationService;
import uk.gov.hmcts.reform.pcs.ccd.service.FileUploadValidationService.ConditionalDocumentUpload;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;

import java.util.List;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.WALES;
import static uk.gov.hmcts.reform.pcs.ccd.domain.wales.WalesDocuments.NO_ELECTRICAL_INSTALLATION_CONDITION_REPORT_REASON_LABEL;
import static uk.gov.hmcts.reform.pcs.ccd.domain.wales.WalesDocuments.NO_ENERGY_PERFORMANCE_CERTIFICATE_REASON_LABEL;
import static uk.gov.hmcts.reform.pcs.ccd.domain.wales.WalesDocuments.NO_GAS_SAFETY_REPORT_REASON_LABEL;
import static uk.gov.hmcts.reform.pcs.ccd.service.FileUploadValidationService.ELECTRICAL_INSTALLATION_REPORT_REQUIRED;
import static uk.gov.hmcts.reform.pcs.ccd.service.FileUploadValidationService.ENERGY_PERFORMANCE_CERTIFICATE_REQUIRED;
import static uk.gov.hmcts.reform.pcs.ccd.service.FileUploadValidationService.GAS_SAFETY_REPORT_REQUIRED;

@AllArgsConstructor
@Component
public class UploadRequiredDocumentsWales implements CcdPageConfiguration {

    private final TextAreaValidationService textAreaValidationService;
    private final FileUploadValidationService fileUploadValidationService;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page("uploadRequiredDocumentsWales", this::midEvent)
            .showCondition(WALES)
            .pageLabel("Upload required documents")
            .label("uploadRequiredDocuments-information", """
                ---
                <p class="govuk-body">You must upload copies of the following documents:</p>
                <ul class="govuk-list govuk-list--bullet">
                    <li class="govuk-!-font-size-19">energy performance certificate</li>
                    <li class="govuk-!-font-size-19">current gas safety report</li>
                    <li class="govuk-!-font-size-19">current Electrical Installation Condition Report (EICR)</li>
                </ul>
                <p class="govuk-body">If you cannot upload a copy of a document, you must explain why.</p>
                """)
            .complex(PCSCase::getRequiredDocumentsWales)
            .mandatory(WalesDocuments::getHasEnergyPerformanceCertificate)
            .mandatory(
                WalesDocuments::getEnergyPerformance,
                "walesDocs_HasEnergyPerformanceCertificate=\"YES\""
            )
            .mandatory(
                WalesDocuments::getNoEpcReason,
                "walesDocs_HasEnergyPerformanceCertificate=\"NO\""
            )
            .mandatory(WalesDocuments::getHasGasSafetyReport)
            .mandatory(
                WalesDocuments::getGasSafetyReport,
                "walesDocs_HasGasSafetyReport=\"YES\""
            )
            .mandatory(
                WalesDocuments::getNoGasReportReason,
                "walesDocs_HasGasSafetyReport=\"NO\""
            )
            .mandatory(WalesDocuments::getHasElectricalInstallationConditionReport)
            .mandatory(
                WalesDocuments::getElectricalInstallation,
                "walesDocs_HasElectricalInstallationConditionReport=\"YES\""
            )
            .mandatory(
                WalesDocuments::getNoEicrReason,
                "walesDocs_HasElectricalInstallationConditionReport=\"NO\""
            )
            .done()
            .label("uploadRequiredDocumentsWales-saveAndReturn", CommonPageContent.SAVE_AND_RETURN);
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> detailsBefore) {
        PCSCase caseData = details.getData();
        List<String> validationErrors = textAreaValidationService.validateMultipleTextAreas(
            TextAreaValidationService.FieldValidation.of(
                caseData.getRequiredDocumentsWales().getNoEpcReason(),
                NO_ENERGY_PERFORMANCE_CERTIFICATE_REASON_LABEL,
                TextAreaValidationService.MEDIUM_TEXT_LIMIT
            ),
            TextAreaValidationService.FieldValidation.of(
                caseData.getRequiredDocumentsWales().getNoGasReportReason(),
                NO_GAS_SAFETY_REPORT_REASON_LABEL,
                TextAreaValidationService.MEDIUM_TEXT_LIMIT
            ),
            TextAreaValidationService.FieldValidation.of(
                caseData.getRequiredDocumentsWales().getNoEicrReason(),
                NO_ELECTRICAL_INSTALLATION_CONDITION_REPORT_REASON_LABEL,
                TextAreaValidationService.MEDIUM_TEXT_LIMIT
            )
        );

        WalesDocuments requiredDocumentsWales = caseData.getRequiredDocumentsWales();

        validationErrors.addAll(fileUploadValidationService.validateConditionalDocuments(List.of(
            new ConditionalDocumentUpload(
                VerticalYesNo.YES.equals(requiredDocumentsWales.getHasEnergyPerformanceCertificate()),
                requiredDocumentsWales.getEnergyPerformance(),
                ENERGY_PERFORMANCE_CERTIFICATE_REQUIRED),
            new ConditionalDocumentUpload(
                VerticalYesNo.YES.equals(requiredDocumentsWales.getHasGasSafetyReport()),
                requiredDocumentsWales.getGasSafetyReport(),
                GAS_SAFETY_REPORT_REQUIRED),
            new ConditionalDocumentUpload(
                VerticalYesNo.YES.equals(requiredDocumentsWales.getHasElectricalInstallationConditionReport()),
                requiredDocumentsWales.getElectricalInstallation(),
                ELECTRICAL_INSTALLATION_REPORT_REQUIRED))));

        return textAreaValidationService.createValidationResponse(caseData, validationErrors);
    }
}
