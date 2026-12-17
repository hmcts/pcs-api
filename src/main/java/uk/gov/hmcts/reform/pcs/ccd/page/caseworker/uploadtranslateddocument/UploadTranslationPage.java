package uk.gov.hmcts.reform.pcs.ccd.page.caseworker.uploadtranslateddocument;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentDetails;
import uk.gov.hmcts.reform.pcs.ccd.page.CcdPage;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.NEVER_SHOW;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.and;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.fieldEquals;
import static uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslationRelatesToKind.COUNTERCLAIM;
import static uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslationRelatesToKind.GEN_APP;
import static uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslationRelatesToKind.MAIN_CLAIM;
import static uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslationRelatesToKind.OTHER;
import static uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslationRelatesToKind.RESPONSE;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.uploadTranslatedDocument;
import static uk.gov.hmcts.reform.pcs.ccd.event.caseworker.uploadtranslateddocument.UploadTranslatedDocument.NOT_AVAILABLE;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.UPLOAD_TRANSLATED_DOCUMENT;

/**
 * The "Upload a translated document-upload" page: the first translated document, then any more added with
 * "Add new". Which "What have you translated?" field and which collection show depends on the page 1 answer.
 */
@AllArgsConstructor
@Component
public class UploadTranslationPage implements CcdPageConfiguration, CcdPage {

    static final String PAGE_LABEL = "Upload a translated document";

    static final String KIND_FIELD = "translatedDoc_RelatesToKind";
    static final String ADD_ANOTHER_FIELD = "translatedDoc_AddAnother";

    // ExUI reloads the page for a link inside an event, so this starts the event again at page 1.
    static final String NOTICE = """
        <div class="govuk-inset-text">
          <p class="govuk-body govuk-!-font-size-19">You are uploading a translation for:
            <strong class="govuk-!-font-size-19">${translatedDoc_RelatesToSummary}</strong></p>
          <p class="govuk-body govuk-!-font-size-19"><a class="govuk-link"
            href="/cases/case-details/${[CASE_REFERENCE]}/trigger/%s">Change what the translation relates to</a></p>
        </div>
        """.formatted(uploadTranslatedDocument.name());

    static final String BEFORE_YOU_UPLOAD = """
        <h3 class="govuk-heading-m govuk-!-font-size-19">Before you upload the document</h3>
        <p class="govuk-body govuk-!-font-size-19">
        You must rename the file on your computer before uploading it here if it contains profanity, or there are
        other exceptional circumstances for why it should be renamed.
        </p>
        """;

    static final String ADDITIONAL_HEADING = "## Additional translated documents";

    private final UploadTranslationValidator validator;
    private final TextAreaValidationService textAreaValidationService;
    private final FeatureToggleService featureToggleService;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        String pageKey = getPageKey();
        String addAnother = fieldEquals(ADD_ANOTHER_FIELD, VerticalYesNo.YES);

        pageBuilder
            .page(pageKey, this::midEvent)
            .pageLabel(PAGE_LABEL)
            .label(pageKey + "-lineSeparator", "---")
            .label(pageKey + "-notice", NOTICE)
            .label(pageKey + "-beforeYouUpload", BEFORE_YOU_UPLOAD)
            .complex(PCSCase::getTranslatedDocumentDetails)
                .readonly(TranslatedDocumentDetails::getRelatesToKind, NEVER_SHOW, true)
                .readonly(TranslatedDocumentDetails::getRelatesToSummary, NEVER_SHOW, true)
                .mandatory(TranslatedDocumentDetails::getDocument)
                .mandatory(TranslatedDocumentDetails::getLanguage)
                .mandatory(TranslatedDocumentDetails::getClaimTranslationType, kindIs(MAIN_CLAIM))
                .mandatory(TranslatedDocumentDetails::getGenAppTranslationType, kindIs(GEN_APP))
                .mandatory(TranslatedDocumentDetails::getCounterclaimTranslationType, kindIs(COUNTERCLAIM))
                .mandatory(TranslatedDocumentDetails::getResponseTranslationType, kindIs(RESPONSE))
            .done()
            .label(pageKey + "-additionalHeading", ADDITIONAL_HEADING)
            .complex(PCSCase::getTranslatedDocumentDetails)
                .mandatory(TranslatedDocumentDetails::getAddAnother)
                .mandatory(TranslatedDocumentDetails::getAdditionalClaimDocuments, and(kindIs(MAIN_CLAIM), addAnother))
                .mandatory(TranslatedDocumentDetails::getAdditionalGenAppDocuments, and(kindIs(GEN_APP), addAnother))
                .mandatory(TranslatedDocumentDetails::getAdditionalCounterclaimDocuments,
                           and(kindIs(COUNTERCLAIM), addAnother))
                .mandatory(TranslatedDocumentDetails::getAdditionalResponseDocuments,
                           and(kindIs(RESPONSE), addAnother))
                .mandatory(TranslatedDocumentDetails::getAdditionalOtherDocuments, and(kindIs(OTHER), addAnother))
            .done();
    }

    @Override
    public String getPageKey() {
        return CcdPage.derivePageKey(this.getClass());
    }

    private static String kindIs(Enum<?> kind) {
        return fieldEquals(KIND_FIELD, kind);
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> detailsBefore) {
        PCSCase caseData = details.getData();
        if (!featureToggleService.isEnabled(UPLOAD_TRANSLATED_DOCUMENT)) {
            return textAreaValidationService.createValidationResponse(caseData, List.of(NOT_AVAILABLE));
        }
        return textAreaValidationService.createValidationResponse(
            caseData, validator.validate(caseData.getTranslatedDocumentDetails()));
    }
}
