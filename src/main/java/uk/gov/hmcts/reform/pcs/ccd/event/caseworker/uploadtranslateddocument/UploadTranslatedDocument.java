package uk.gov.hmcts.reform.pcs.ccd.event.caseworker.uploadtranslateddocument;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
import uk.gov.hmcts.ccd.sdk.api.DecentralisedConfigBuilder;
import uk.gov.hmcts.ccd.sdk.api.Event.EventBuilder;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.event.EventStates;
import uk.gov.hmcts.reform.pcs.ccd.page.caseworker.uploadtranslateddocument.TranslationRelatesToPage;
import uk.gov.hmcts.reform.pcs.ccd.page.caseworker.uploadtranslateddocument.UploadTranslationPage;

import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.TranslatedDocumentRoles.TRANSLATED_DOCUMENT_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.uploadTranslatedDocument;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.UPLOAD_TRANSLATED_DOCUMENT;

@Component
@RequiredArgsConstructor
public class UploadTranslatedDocument implements CCDConfig<PCSCase, State, UserRole> {

    /** Shown if the event is reached while the flag is off; the show condition only hides it in ExUI. */
    public static final String NOT_AVAILABLE = "Uploading a translated document is not available";

    private final UploadTranslatedDocumentStartHandler startHandler;
    private final UploadTranslatedDocumentSubmitHandler submitHandler;
    private final TranslationRelatesToPage translationRelatesToPage;
    private final UploadTranslationPage uploadTranslationPage;

    @Override
    public void configureDecentralised(DecentralisedConfigBuilder<PCSCase, State, UserRole> configBuilder) {
        EventBuilder<PCSCase, UserRole, State> eventBuilder = configBuilder
            .decentralisedEvent(uploadTranslatedDocument.name(), submitHandler, startHandler)
            .forStates(EventStates.uploadTranslatedDocument())
            .name("Upload translated document")
            .description("Upload a translated document to the case")
            .showCondition(ShowConditions.featureFlagsEnabled(UPLOAD_TRANSLATED_DOCUMENT))
            .showSummary()
            .grant(Permission.CRU, TRANSLATED_DOCUMENT_ROLES);

        new PageBuilder(eventBuilder)
            .add(translationRelatesToPage)
            .add(uploadTranslationPage);
    }
}
