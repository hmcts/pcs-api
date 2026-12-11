package uk.gov.hmcts.reform.pcs.ccd.page.caseworker.uploadtranslateddocument;

import lombok.AllArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslationRelatesToKind;
import uk.gov.hmcts.reform.pcs.ccd.page.CcdPage;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;
import uk.gov.hmcts.reform.pcs.ccd.service.translateddocument.TranslationRelatesToListService;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.NEVER_SHOW;
import static uk.gov.hmcts.reform.pcs.ccd.event.caseworker.uploadtranslateddocument.UploadTranslatedDocument.NOT_AVAILABLE;
import static uk.gov.hmcts.reform.pcs.ccd.service.translateddocument.TranslationRelatesToListService.OTHER_CODE;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.UPLOAD_TRANSLATED_DOCUMENT;

@AllArgsConstructor
@Component
public class TranslationRelatesToPage implements CcdPageConfiguration, CcdPage {

    static final String PAGE_LABEL = "Upload a translated document";
    static final String SELECT_RELATES_TO_ERROR = "Select what the translation relates to";
    static final String ENTER_DOCUMENT_TYPE_ERROR = "Enter the type of document";
    static final String OTHER_FIELD_LABEL = "Other";
    static final int OTHER_DOCUMENT_TYPE_LIMIT = 75;
    static final String OTHER_SUMMARY_PREFIX = "Other - ";

    private static final String OTHER_SELECTED = "translatedDoc_RelatesTo=\"" + OTHER_CODE + "\"";

    private final TextAreaValidationService textAreaValidationService;
    private final FeatureToggleService featureToggleService;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        String pageKey = getPageKey();
        pageBuilder
            .page(pageKey, this::midEvent)
            .pageLabel(PAGE_LABEL)
            .label(pageKey + "-lineSeparator", "---")
            .complex(PCSCase::getTranslatedDocumentDetails)
                .mandatory(TranslatedDocumentDetails::getRelatesTo)
                .mandatory(TranslatedDocumentDetails::getOtherDocumentType, OTHER_SELECTED)
                // Set by midEvent for the upload page. ExUI only keeps a mid-event value for a field on the page.
                .readonly(TranslatedDocumentDetails::getRelatesToKind, NEVER_SHOW, true)
                .readonly(TranslatedDocumentDetails::getRelatesToSummary, NEVER_SHOW, true)
            .done();
    }

    @Override
    public String getPageKey() {
        return CcdPage.derivePageKey(this.getClass());
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> detailsBefore) {
        PCSCase caseData = details.getData();
        if (!featureToggleService.isEnabled(UPLOAD_TRANSLATED_DOCUMENT)) {
            return textAreaValidationService.createValidationResponse(caseData, List.of(NOT_AVAILABLE));
        }
        List<String> errors = validate(caseData);
        if (errors.isEmpty()) {
            setRelatesTo(caseData.getTranslatedDocumentDetails());
        }
        return textAreaValidationService.createValidationResponse(caseData, errors);
    }

    // Tells the upload page which fields to show and what its notice names.
    static void setRelatesTo(TranslatedDocumentDetails details) {
        DynamicStringList relatesTo = details.getRelatesTo();
        TranslationRelatesToKind kind = TranslationRelatesToListService.kindOf(relatesTo.getValueCode());
        details.setRelatesToKind(kind);
        details.setRelatesToSummary(kind == TranslationRelatesToKind.OTHER
            ? OTHER_SUMMARY_PREFIX + details.getOtherDocumentType().trim()
            : selectedLabel(relatesTo));
    }

    private static String selectedLabel(DynamicStringList list) {
        DynamicStringListElement selected = list.getValue();
        if (selected.getLabel() != null) {
            return selected.getLabel();
        }
        return Optional.ofNullable(list.getListItems()).orElse(List.of()).stream()
            .filter(item -> selected.getCode().equals(item.getCode()))
            .map(DynamicStringListElement::getLabel)
            .findFirst()
            .orElse(selected.getCode());
    }

    List<String> validate(PCSCase caseData) {
        List<String> errors = new ArrayList<>();
        TranslatedDocumentDetails translatedDocumentDetails = caseData.getTranslatedDocumentDetails();
        DynamicStringList relatesTo = translatedDocumentDetails == null ? null
            : translatedDocumentDetails.getRelatesTo();

        if (relatesTo == null || relatesTo.getValue() == null) {
            errors.add(SELECT_RELATES_TO_ERROR);
            return errors;
        }

        if (OTHER_CODE.equals(relatesTo.getValueCode())) {
            String otherDocumentType = translatedDocumentDetails.getOtherDocumentType();
            if (StringUtils.isBlank(otherDocumentType)) {
                errors.add(ENTER_DOCUMENT_TYPE_ERROR);
            } else {
                textAreaValidationService.validateTextArea(
                    otherDocumentType, OTHER_FIELD_LABEL, OTHER_DOCUMENT_TYPE_LIMIT, errors);
            }
        }

        return errors;
    }
}
