package uk.gov.hmcts.reform.pcs.ccd.event.caseworker.uploadtranslateddocument;

import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.callback.Submit;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;

/**
 * Nothing is saved yet. Uploading and persisting the translated document is HDPI-9693;
 * until then the event stays behind the upload-translated-document-enabled flag.
 */
@Component
public class UploadTranslatedDocumentSubmitHandler implements Submit<PCSCase, State> {

    @Override
    public SubmitResponse<State> submit(EventPayload<PCSCase, State> eventPayload) {
        return SubmitResponse.<State>builder().build();
    }
}
