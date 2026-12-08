package uk.gov.hmcts.reform.pcs.ccd.event.caseworker.uploadtranslateddocument;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.event.BaseEventTest;
import uk.gov.hmcts.reform.pcs.ccd.page.caseworker.uploadtranslateddocument.TranslationRelatesToPage;
import uk.gov.hmcts.reform.pcs.ccd.page.caseworker.uploadtranslateddocument.UploadTranslationPage;
import uk.gov.hmcts.reform.pcs.ccd.page.caseworker.uploadtranslateddocument.UploadTranslationValidator;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class UploadTranslatedDocumentTest extends BaseEventTest {

    @Mock
    private UploadTranslatedDocumentStartHandler startHandler;
    @Mock
    private UploadTranslatedDocumentSubmitHandler submitHandler;

    @Captor
    private ArgumentCaptor<EventPayload<PCSCase, State>> eventPayloadCaptor;

    @BeforeEach
    void setUp() {
        setEventUnderTest(new UploadTranslatedDocument(
            startHandler,
            submitHandler,
            new TranslationRelatesToPage(new TextAreaValidationService(), mock(FeatureToggleService.class)),
            new UploadTranslationPage(new UploadTranslationValidator(), new TextAreaValidationService(),
                                      mock(FeatureToggleService.class))
        ));
    }

    @Test
    void shouldBeAvailableFromIssuedOnwards() {
        assertConfiguredForStates(
            State.CASE_ISSUED,
            State.CASE_PROGRESSION,
            State.CASE_STAYED,
            State.BREATHING_SPACE,
            State.JUDICIAL_REFERRAL,
            State.HEARING_READINESS,
            State.PREPARE_FOR_HEARING_CONDUCT_HEARING,
            State.DECISION_OUTCOME,
            State.ALL_FINAL_ORDERS_ISSUED,
            State.CLOSED
        );
    }

    @Test
    void shouldGrantOnlyHearingCentreAndWluRoles() {
        assertThat(configuredEvent.getGrants().keySet()).containsExactlyInAnyOrder(
            UserRole.HEARING_CENTRE_TEAM_LEADER,
            UserRole.HEARING_CENTRE_ADMIN,
            UserRole.WLU_TEAM_LEADER,
            UserRole.WLU_ADMIN
        );
        configuredEvent.getGrants().keySet().forEach(role ->
            assertThat(configuredEvent.getGrants().get(role))
                .containsExactlyInAnyOrder(Permission.C, Permission.R, Permission.U));
    }

    @Test
    void shouldBeHiddenBehindFeatureFlag() {
        assertConfiguredShowConditions(ShowConditions.featureFlagsEnabled(FeatureFlag.UPLOAD_TRANSLATED_DOCUMENT));
    }

    @Test
    void shouldBeNamedUploadTranslatedDocument() {
        assertThat(configuredEvent.getName()).isEqualTo("Upload translated document");
    }

    @Test
    void shouldCallStartHandler() {
        PCSCase caseData = mock(PCSCase.class);

        callStartHandler(caseData);

        verify(startHandler).start(eventPayloadCaptor.capture());
        assertThat(eventPayloadCaptor.getValue().caseData()).isEqualTo(caseData);
    }

    @Test
    void shouldCallSubmitHandler() {
        PCSCase caseData = mock(PCSCase.class);

        callSubmitHandler(caseData);

        verify(submitHandler).submit(eventPayloadCaptor.capture());
        assertThat(eventPayloadCaptor.getValue().caseData()).isEqualTo(caseData);
    }
}
