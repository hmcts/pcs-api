package uk.gov.hmcts.reform.pcs.ccd.event.caseworker.uploadtranslateddocument;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.callback.Submit;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;

import static uk.gov.hmcts.reform.pcs.ccd.event.caseworker.uploadtranslateddocument.UploadTranslatedDocument.NOT_AVAILABLE;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.UPLOAD_TRANSLATED_DOCUMENT;

/**
 * Nothing is saved yet. Uploading and persisting the translated document is HDPI-9693;
 * until then the event stays behind the upload-translated-document-enabled flag.
 */
@Component
@RequiredArgsConstructor
public class UploadTranslatedDocumentSubmitHandler implements Submit<PCSCase, State> {

    private final FeatureToggleService featureToggleService;

    @Override
    public SubmitResponse<State> submit(EventPayload<PCSCase, State> eventPayload) {
        if (!featureToggleService.isEnabled(UPLOAD_TRANSLATED_DOCUMENT)) {
            return SubmitResponse.<State>builder().errors(List.of(NOT_AVAILABLE)).build();
        }
        return SubmitResponse.<State>builder().build();
    }
}
