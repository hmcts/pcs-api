package uk.gov.hmcts.reform.pcs.hearings.notice;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.config.NotificationTemplateConfiguration;
import uk.gov.hmcts.reform.pcs.hearings.notice.NewHearingNoticeEmailTaskData.NoticeEmail;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationClaimType;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationRecipient;
import uk.gov.hmcts.reform.pcs.notify.service.NotificationService;
import uk.gov.hmcts.reform.pcs.notify.template.EmailTemplate;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.hearings.notice.NewHearingNoticeTestData.CASE_REFERENCE;
import static uk.gov.hmcts.reform.pcs.hearings.notice.NewHearingNoticeTestData.caseWithClaim;
import static uk.gov.hmcts.reform.pcs.hearings.notice.NewHearingNoticeTestData.person;

@ExtendWith(MockitoExtension.class)
class NewHearingNoticeEmailServiceTest {

    @Mock
    private PcsCaseRepository pcsCaseRepository;
    @Mock
    private NewHearingNoticeRecipientResolver recipientResolver;
    @Mock
    private NotificationService notificationService;
    @Mock
    private NotificationTemplateConfiguration templateConfiguration;
    @Mock
    private FeatureToggleService featureToggleService;
    @InjectMocks
    private NewHearingNoticeEmailService service;

    private final PartyEntity english = person("Dan", "Defendant", "dan@example.com", true);
    private final PartyEntity welsh = person("Second", "Defendant", "second@example.com", true);
    private final PartyEntity notEmailed = person("Third", "Defendant", null, false);
    private final Map<String, Object> englishFields = Map.of("recipientName", "Dan Defendant");
    private final Map<String, Object> welshFields = Map.of("recipientName", "Second Defendant");
    private final NewHearingNoticeEmailTaskData task = NewHearingNoticeEmailTaskData.builder()
        .caseReference(CASE_REFERENCE)
        .hmcHearingId("2000000001")
        .plannedHearingVersion(1)
        .notices(List.of(new NoticeEmail(english.getId(), false, englishFields),
                         new NoticeEmail(welsh.getId(), true, welshFields),
                         new NoticeEmail(notEmailed.getId(), false, Map.of())))
        .build();
    private PcsCaseEntity pcsCase;

    @BeforeEach
    void setUp() {
        pcsCase = caseWithClaim();
    }

    @Test
    void shouldSendNothingWhenHmcIntegrationIsOff() {
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(false);

        service.sendEmails(task);

        verifyNoInteractions(pcsCaseRepository, recipientResolver, notificationService);
    }

    @Test
    void shouldSendNothingUntilTheTemplatesAreConfigured() {
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(true);
        when(templateConfiguration.isConfigured(EmailTemplate.NEW_HEARING_NOTICE)).thenReturn(true);
        when(templateConfiguration.isConfigured(EmailTemplate.NEW_HEARING_NOTICE_WELSH)).thenReturn(false);

        service.sendEmails(task);

        verifyNoInteractions(pcsCaseRepository, recipientResolver, notificationService);
    }

    @Test
    void shouldEmailEachRecipientTheirNoticeInItsLanguage() {
        givenEnabledAndConfigured();
        when(recipientResolver.resolve(pcsCase, english.getId()))
            .thenReturn(Optional.of(new NewHearingNoticeRecipient(english, PartyRole.DEFENDANT, "dan@example.com")));
        when(recipientResolver.resolve(pcsCase, welsh.getId()))
            .thenReturn(Optional.of(new NewHearingNoticeRecipient(welsh, PartyRole.DEFENDANT, "lr@example.com")));
        when(recipientResolver.resolve(pcsCase, notEmailed.getId())).thenReturn(Optional.empty());

        service.sendEmails(task);

        ArgumentCaptor<NotificationRecipient> englishTo = ArgumentCaptor.forClass(NotificationRecipient.class);
        ArgumentCaptor<NotificationRecipient> welshTo = ArgumentCaptor.forClass(NotificationRecipient.class);
        verify(notificationService).sendEmail(englishTo.capture(), eq(EmailTemplate.NEW_HEARING_NOTICE),
            eq(NotificationClaimType.HEARING), eq(new NewHearingNoticePersonalisation(englishFields)));
        verify(notificationService).sendEmail(welshTo.capture(), eq(EmailTemplate.NEW_HEARING_NOTICE_WELSH),
            eq(NotificationClaimType.HEARING), eq(new NewHearingNoticePersonalisation(welshFields)));
        verifyNoMoreInteractions(notificationService);
        assertThat(englishTo.getValue())
            .extracting(NotificationRecipient::email, NotificationRecipient::party,
                        NotificationRecipient::recipientRole)
            .containsExactly("dan@example.com", english, null);
        assertThat(welshTo.getValue().email()).isEqualTo("lr@example.com");
    }

    @Test
    void shouldSendNothingWhenNoNoticeWasBuilt() {
        givenEnabledAndConfigured();

        service.sendEmails(NewHearingNoticeEmailTaskData.builder().caseReference(CASE_REFERENCE)
                               .hmcHearingId("2000000001").plannedHearingVersion(1).notices(null).build());

        verifyNoInteractions(recipientResolver, notificationService);
    }

    @Test
    void shouldFailSoTheTaskRetriesWhenTheCaseIsMissing() {
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(true);
        when(templateConfiguration.isConfigured(any())).thenReturn(true);
        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.sendEmails(task)).isInstanceOf(IllegalStateException.class);
    }

    private void givenEnabledAndConfigured() {
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(true);
        when(templateConfiguration.isConfigured(any())).thenReturn(true);
        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(pcsCase));
    }
}
