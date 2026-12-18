package uk.gov.hmcts.reform.pcs.notify.service;

import io.pebbletemplates.pebble.PebbleEngine;
import io.pebbletemplates.pebble.template.PebbleTemplate;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.quality.Strictness;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.notify.PebbleEmailTemplate;
import uk.gov.hmcts.reform.pcs.notify.exception.EmailServiceException;
import uk.gov.hmcts.reform.pcs.notify.model.EmailNotificationResponse;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationClaimType;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationRecipient;
import uk.gov.hmcts.reform.pcs.notify.template.EmailTemplate;
import uk.gov.hmcts.reform.pcs.notify.template.EmailTemplateLanguage;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.TemplatePersonalisation;

import java.io.IOException;
import java.io.StringWriter;
import java.io.Writer;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isA;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;
import static uk.gov.hmcts.reform.pcs.notify.model.NotificationClaimType.ENFORCEMENT;

@ExtendWith(MockitoExtension.class)
class EmailServiceTest {

    @Mock
    private NotificationService notificationService;
    @Mock
    private PebbleEngine emailPebbleEngine;
    @Captor
    private ArgumentCaptor<Map<String, Object>> templateContextCaptor;

    private EmailService underTest;

    @BeforeEach
    void setUp() {
        underTest = new EmailService(notificationService, emailPebbleEngine);
    }

    @ParameterizedTest
    @EnumSource(EmailTemplateLanguage.class)
    void shouldRenderTemplateSpecificToTemplateLanguage(EmailTemplateLanguage templateLanguage) throws IOException {
        NotificationRecipient recipient = mock(NotificationRecipient.class);
        TemplatePersonalisation personalisation = mock(TemplatePersonalisation.class);
        TestEmailTemplate emailTemplate = TestEmailTemplate.TEST_TEMPLATE;

        stubPebbleTemplate("some rendered content");

        // When
        underTest.sendEmail(recipient, emailTemplate, templateLanguage, personalisation, ENFORCEMENT);

        // Then
        ArgumentCaptor<String> templateNameCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailPebbleEngine).getTemplate(templateNameCaptor.capture());
        assertThat(templateNameCaptor.getValue())
            .isEqualTo("notify/%s/test/template/path", templateLanguage.getFolderName());
    }


    @Test
    void shouldRenderTemplateWithPersonalisation() throws IOException {
        NotificationRecipient recipient = mock(NotificationRecipient.class);
        TemplatePersonalisation personalisation = mock(TemplatePersonalisation.class);
        Map<String, Object> expectedTemplateContextMap = Map.of("A", 1);
        when(personalisation.toMap()).thenReturn(expectedTemplateContextMap);

        PebbleTemplate pebbleTemplate = stubPebbleTemplate("some rendered content");

        // When
        underTest.sendEmail(
            recipient,
            TestEmailTemplate.TEST_TEMPLATE,
            EmailTemplateLanguage.WELSH,
            personalisation,
            ENFORCEMENT
        );

        // Then
        verify(pebbleTemplate).evaluate(any(Writer.class), templateContextCaptor.capture());
        assertThat(templateContextCaptor.getValue()).isEqualTo(expectedTemplateContextMap);
    }

    @Test
    void shouldSendEmailViaNotificationService() throws IOException {
        NotificationRecipient recipient = mock(NotificationRecipient.class);
        TemplatePersonalisation personalisation = mock(TemplatePersonalisation.class);
        NotificationClaimType notificationType = ENFORCEMENT;

        String expectedRenderedContent = "some rendered content";
        stubPebbleTemplate(expectedRenderedContent);

        // When
        underTest.sendEmail(
            recipient,
            TestEmailTemplate.TEST_TEMPLATE,
            EmailTemplateLanguage.WELSH,
            personalisation,
            notificationType
        );

        // Then
        ArgumentCaptor<TemplatePersonalisation> templatePersonalisationCaptor
            = ArgumentCaptor.forClass(TemplatePersonalisation.class);

        verify(notificationService).sendEmail(eq(recipient),
                                              eq(EmailTemplate.GENERIC_PRE_RENDERED_CONTENT),
                                              eq(notificationType),
                                              templatePersonalisationCaptor.capture());

        assertThat(templatePersonalisationCaptor.getValue().toMap())
            .containsEntry("emailContent", expectedRenderedContent);
    }

    @ParameterizedTest
    @MethodSource("subjectLanguageScenarios")
    void shouldSetSubjectBasedOnTemplateLanguage(EmailTemplateLanguage templateLanguage,
                                                 PebbleEmailTemplate emailTemplate,
                                                 String expectedSubject) throws IOException {

        NotificationRecipient recipient = mock(NotificationRecipient.class);
        TemplatePersonalisation personalisation = mock(TemplatePersonalisation.class);

        stubPebbleTemplate("some rendered content");

        // When
        underTest.sendEmail(
            recipient,
            emailTemplate,
            templateLanguage,
            personalisation,
            ENFORCEMENT
        );

        // Then
        ArgumentCaptor<TemplatePersonalisation> templatePersonalisationCaptor
            = ArgumentCaptor.forClass(TemplatePersonalisation.class);

        verify(notificationService).sendEmail(any(NotificationRecipient.class),
                                              any(EmailTemplate.class),
                                              any(NotificationClaimType.class),
                                              templatePersonalisationCaptor.capture());

        assertThat(templatePersonalisationCaptor.getValue().toMap())
            .containsEntry("subject", expectedSubject);
    }

    @ParameterizedTest
    @EnumSource(value = TestEmailTemplate.class, names = {"NULL_ENGLISH_SUBJECT", "BLANK_ENGLISH_SUBJECT"})
    void shouldThrowExceptionIfEnglishSubjectIsNullOrBlank(TestEmailTemplate emailTemplate) throws IOException {
        NotificationRecipient recipient = mock(NotificationRecipient.class);
        TemplatePersonalisation personalisation = mock(TemplatePersonalisation.class);

        stubPebbleTemplate("some rendered content");

        // When
        Throwable throwable = catchThrowable(() -> underTest.sendEmail(
            recipient,
            emailTemplate,
            EmailTemplateLanguage.ENGLISH,
            personalisation,
            ENFORCEMENT
        ));

        // Then
        assertThat(throwable)
            .isInstanceOf(EmailServiceException.class)
            .hasMessage("No English email subject set for %s", emailTemplate.name());
    }

    @ParameterizedTest
    @EnumSource(value = TestEmailTemplate.class, names = {"NULL_WELSH_SUBJECT", "BLANK_WELSH_SUBJECT"})
    void shouldThrowExceptionIfWelshSubjectIsNullOrBlank(TestEmailTemplate emailTemplate) throws IOException {
        NotificationRecipient recipient = mock(NotificationRecipient.class);
        TemplatePersonalisation personalisation = mock(TemplatePersonalisation.class);

        stubPebbleTemplate("some rendered content");

        // When
        Throwable throwable = catchThrowable(() -> underTest.sendEmail(
            recipient,
            emailTemplate,
            EmailTemplateLanguage.WELSH,
            personalisation,
            ENFORCEMENT
        ));

        // Then
        assertThat(throwable)
            .isInstanceOf(EmailServiceException.class)
            .hasMessage("No Welsh email subject set for %s", emailTemplate.name());
    }

    private static Stream<Arguments> subjectLanguageScenarios() {
        return Stream.of(
            arguments(
                EmailTemplateLanguage.ENGLISH,
                TestEmailTemplate.TEST_TEMPLATE,
                "Test English subject"
            ),
            arguments(
                EmailTemplateLanguage.WELSH,
                TestEmailTemplate.TEST_TEMPLATE,
                "Test English subject / Test Welsh subject"
            )
        );
    }

    @Test
    void shouldRecordTheRenderedTemplateAndEnforcementApplicationWhenGiven() throws IOException {
        // Given
        NotificationRecipient recipient = mock(NotificationRecipient.class);
        EnforcementApplicationEntity enfApplication = EnforcementApplicationEntity.builder().build();
        EmailNotificationResponse expectedResponse = new EmailNotificationResponse();
        stubPebbleTemplate("rendered");
        when(notificationService.sendEmail(eq(recipient), eq(EmailTemplate.GENERIC_PRE_RENDERED_CONTENT),
                                           eq(ENFORCEMENT), any(TemplatePersonalisation.class),
                                           eq("cy/test/template/path"), eq(enfApplication)))
            .thenReturn(expectedResponse);

        // When
        EmailNotificationResponse response = underTest.sendEmail(
            recipient,
            TestEmailTemplate.TEST_TEMPLATE,
            EmailTemplateLanguage.WELSH,
            mock(TemplatePersonalisation.class),
            ENFORCEMENT,
            enfApplication
        );

        // Then
        assertThat(response).isSameAs(expectedResponse);
        verify(emailPebbleEngine).getTemplate("notify/cy/test/template/path");
    }

    private PebbleTemplate stubPebbleTemplate(String renderedContent) throws IOException {
        PebbleTemplate pebbleTemplate = mock(PebbleTemplate.class, withSettings().strictness(Strictness.LENIENT));
        when(emailPebbleEngine.getTemplate(anyString())).thenReturn(pebbleTemplate);
        doAnswer(invocationOnMock -> {
            StringWriter stringWriter = invocationOnMock.getArgument(0);
            stringWriter.write(renderedContent);
            return null;
        }).when(pebbleTemplate).evaluate(isA(StringWriter.class), anyMap());

        return pebbleTemplate;
    }

    @Getter
    @RequiredArgsConstructor
    private enum TestEmailTemplate implements PebbleEmailTemplate {
        TEST_TEMPLATE("Test English subject", "Test Welsh subject", "test/template/path"),
        NULL_ENGLISH_SUBJECT(null, "Test Welsh subject", "test/template/path"),
        BLANK_ENGLISH_SUBJECT("", "Test Welsh subject", "test/template/path"),
        NULL_WELSH_SUBJECT("Test English subject", null, "test/template/path"),
        BLANK_WELSH_SUBJECT("Test English subject", "", "test/template/path");

        final String englishSubject;
        final String welshSubject;
        final String bodyTemplatePath;
    }

}
