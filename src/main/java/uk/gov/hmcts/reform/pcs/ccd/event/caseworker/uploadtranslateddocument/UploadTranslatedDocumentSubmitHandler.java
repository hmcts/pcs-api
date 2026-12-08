package uk.gov.hmcts.reform.pcs.ccd.event.caseworker.uploadtranslateddocument;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.callback.Submit;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.service.translateddocument.TranslatedDocumentService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;

import static uk.gov.hmcts.reform.pcs.ccd.event.caseworker.uploadtranslateddocument.UploadTranslatedDocument.NOT_AVAILABLE;
import static uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter.COMMA_DELIMITER;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.UPLOAD_TRANSLATED_DOCUMENT;

@Component
@RequiredArgsConstructor
public class UploadTranslatedDocumentSubmitHandler implements Submit<PCSCase, State> {

    private final FeatureToggleService featureToggleService;
    private final TranslatedDocumentService translatedDocumentService;
    private final AddressFormatter addressFormatter;

    @Override
    public SubmitResponse<State> submit(EventPayload<PCSCase, State> eventPayload) {
        if (!featureToggleService.isEnabled(UPLOAD_TRANSLATED_DOCUMENT)) {
            return SubmitResponse.<State>builder().errors(List.of(NOT_AVAILABLE)).build();
        }
        PCSCase caseData = eventPayload.caseData();
        translatedDocumentService.saveTranslatedDocuments(
            eventPayload.caseReference(), caseData.getTranslatedDocumentDetails());

        return SubmitResponse.<State>builder()
            .confirmationBody(confirmation(caseData, eventPayload.caseReference()))
            .build();
    }

    // The ticket gives no confirmation wording; this follows the iteration 4 design until the BA confirms it.
    private String confirmation(PCSCase caseData, long caseReference) {
        String address = addressFormatter.formatShortAddress(caseData.getPropertyAddress(), COMMA_DELIMITER);
        return """
            ---
            <div class="govuk-panel govuk-panel--confirmation govuk-!-padding-top-3 govuk-!-padding-bottom-3">
            <span class="govuk-panel__title govuk-!-font-size-36">Translated document uploaded</span><br>
            <span class="govuk-panel__body">Case number: %s</span><br>
            <span class="govuk-panel__body">%s</span>
            <span class="govuk-panel__body">%s</span>
            </div>

            <h3 class="govuk-heading-s">What happens next</h3>
            <p class="govuk-body">The translated documents have been added to the case.</p>
            <p class="govuk-body">A caseworker will check them and send them to the parties.</p>
            <p class="govuk-body govuk-!-margin-bottom-6">You do not need to do anything else.</p>
            """.formatted(caseReference, address, caseData.getCaseNameHmctsInternal());
    }
}
