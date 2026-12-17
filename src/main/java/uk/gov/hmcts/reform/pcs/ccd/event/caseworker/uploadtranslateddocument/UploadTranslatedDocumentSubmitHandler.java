package uk.gov.hmcts.reform.pcs.ccd.event.caseworker.uploadtranslateddocument;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.callback.Submit;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.translateddocument.TranslatedDocumentService;
import uk.gov.hmcts.reform.pcs.ccd.util.ConfirmationPanelBuilder;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;

import static uk.gov.hmcts.reform.pcs.ccd.event.caseworker.uploadtranslateddocument.UploadTranslatedDocument.NOT_AVAILABLE;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.UPLOAD_TRANSLATED_DOCUMENT;

@Component
@RequiredArgsConstructor
public class UploadTranslatedDocumentSubmitHandler implements Submit<PCSCase, State> {

    static final String NO_DOCUMENTS = "Upload at least one translated document";

    private final FeatureToggleService featureToggleService;
    private final TranslatedDocumentService translatedDocumentService;
    private final ConfirmationPanelBuilder confirmationPanelBuilder;

    @Override
    public SubmitResponse<State> submit(EventPayload<PCSCase, State> eventPayload) {
        if (!featureToggleService.isEnabled(UPLOAD_TRANSLATED_DOCUMENT)) {
            return SubmitResponse.<State>builder().errors(List.of(NOT_AVAILABLE)).build();
        }
        PCSCase caseData = eventPayload.caseData();
        List<DocumentEntity> saved = translatedDocumentService.saveTranslatedDocuments(
            eventPayload.caseReference(), caseData.getTranslatedDocumentDetails());
        if (saved.isEmpty()) {
            return SubmitResponse.<State>builder().errors(List.of(NO_DOCUMENTS)).build();
        }

        return SubmitResponse.<State>builder()
            .confirmationBody(confirmation(caseData, eventPayload.caseReference()))
            .build();
    }

    private String confirmation(PCSCase caseData, long caseReference) {
        String panel = confirmationPanelBuilder
            .buildStandardConfirmationPanel("Translated document uploaded", caseData, caseReference);
        return """
            ---
            %s

            <h3 class="govuk-heading-s">What happens next</h3>
            <p class="govuk-body">The translated documents have been added to the case.</p>
            <p class="govuk-body">A caseworker will check them and send them to the parties.</p>
            <p class="govuk-body govuk-!-margin-bottom-6">You do not need to do anything else.</p>
            """.formatted(panel);
    }
}
