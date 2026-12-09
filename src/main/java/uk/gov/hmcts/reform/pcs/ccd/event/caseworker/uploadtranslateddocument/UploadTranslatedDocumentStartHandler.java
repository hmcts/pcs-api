package uk.gov.hmcts.reform.pcs.ccd.event.caseworker.uploadtranslateddocument;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.callback.Start;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.translateddocument.TranslationRelatesToListService;
import uk.gov.hmcts.reform.pcs.exception.CaseAccessException;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import static uk.gov.hmcts.reform.pcs.ccd.event.caseworker.uploadtranslateddocument.UploadTranslatedDocument.NOT_AVAILABLE;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.UPLOAD_TRANSLATED_DOCUMENT;

@Component
@RequiredArgsConstructor
public class UploadTranslatedDocumentStartHandler implements Start<PCSCase, State> {

    private final PcsCaseService pcsCaseService;
    private final TranslationRelatesToListService translationRelatesToListService;
    private final FeatureToggleService featureToggleService;

    @Override
    public PCSCase start(EventPayload<PCSCase, State> eventPayload) {
        if (!featureToggleService.isEnabled(UPLOAD_TRANSLATED_DOCUMENT)) {
            throw new CaseAccessException(NOT_AVAILABLE);
        }
        PCSCase caseData = eventPayload.caseData();
        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(eventPayload.caseReference());

        caseData.setTranslatedDocumentDetails(TranslatedDocumentDetails.builder()
            .relatesTo(translationRelatesToListService.buildRelatesToList(pcsCaseEntity))
            .build());

        return caseData;
    }
}
