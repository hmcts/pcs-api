package uk.gov.hmcts.reform.pcs.notify.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationClaimType;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationRecipient;
import uk.gov.hmcts.reform.pcs.notify.template.EmailTemplate;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.TemplatePersonalisation;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class EvictionScheduledNotificationServiceTest {

    private static final long TEST_CASE_REFERENCE = 1234567812345678L;
    private static final String FORMATTED_CASE_REFERENCE = "1234-5678-1234-5678";
    private static final String MANAGE_CASE_URL = "http://manage-case";
    private static final String CASE_NAME = "Org Ltd v John Smith";

    @Mock
    private NotificationService notificationService;

    @Mock
    private NotificationPersonalisationFactory notificationPersonalisationFactory;

    @Captor
    private ArgumentCaptor<NotificationRecipient> recipientCaptor;

    @Captor
    private ArgumentCaptor<TemplatePersonalisation> personalisationCaptor;

    @InjectMocks
    private EvictionScheduledNotificationService evictionScheduledNotificationService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(evictionScheduledNotificationService, "manageCaseUrl", MANAGE_CASE_URL);
    }

    @Test
    void shouldSendNotificationToOrganisationClaimant() {
        // Given
        PartyEntity claimant = PartyEntity.builder()
            .orgName("Org Ltd")
            .emailAddress("org@example.com")
            .build();
        ClaimEntity claim = ClaimEntity.builder().build();
        claim.addParty(claimant, PartyRole.CLAIMANT);

        PcsCaseEntity pcsCase = PcsCaseEntity.builder().caseReference(TEST_CASE_REFERENCE).build();
        pcsCase.addClaim(claim);

        when(notificationPersonalisationFactory.getFormattedCaseName(pcsCase)).thenReturn(CASE_NAME);

        // When
        evictionScheduledNotificationService.sendClaimantEvictionScheduledEmailNotification(pcsCase);

        // Then
        verify(notificationService).sendEmail(
            recipientCaptor.capture(),
            eq(EmailTemplate.EVICTION_DATE_SCHEDULED),
            eq(NotificationClaimType.ENFORCEMENT),
            personalisationCaptor.capture()
        );
        assertThat(recipientCaptor.getValue()).isEqualTo(
            new NotificationRecipient("org@example.com", claimant, pcsCase, null, PartyRole.CLAIMANT)
        );
        assertThat(personalisationCaptor.getValue().toMap()).isEqualTo(Map.of(
            "caseNumber", FORMATTED_CASE_REFERENCE,
            "caseName", CASE_NAME,
            "claimantName", "Org Ltd",
            "nextStepUrl", MANAGE_CASE_URL + "/cases/case-details/PCS/PCS/" + TEST_CASE_REFERENCE
        ));
    }

    @Test
    void shouldSendNotificationToIndividualClaimant() {
        // Given
        PartyEntity claimant = PartyEntity.builder()
            .firstName("John")
            .lastName("Smith")
            .emailAddress("john.smith@example.com")
            .build();
        ClaimEntity claim = ClaimEntity.builder().build();
        claim.addParty(claimant, PartyRole.CLAIMANT);
        PcsCaseEntity pcsCase = PcsCaseEntity.builder().caseReference(TEST_CASE_REFERENCE).build();
        pcsCase.addClaim(claim);

        when(notificationPersonalisationFactory.getFormattedCaseName(pcsCase)).thenReturn(CASE_NAME);

        // When
        evictionScheduledNotificationService.sendClaimantEvictionScheduledEmailNotification(pcsCase);

        // Then
        verify(notificationService).sendEmail(
            recipientCaptor.capture(),
            eq(EmailTemplate.EVICTION_DATE_SCHEDULED),
            eq(NotificationClaimType.ENFORCEMENT),
            personalisationCaptor.capture()
        );
        assertThat(recipientCaptor.getValue()).isEqualTo(
            new NotificationRecipient("john.smith@example.com", claimant, pcsCase, null, PartyRole.CLAIMANT)
        );
        assertThat(personalisationCaptor.getValue().toMap()).isEqualTo(Map.of(
            "caseNumber", FORMATTED_CASE_REFERENCE,
            "caseName", CASE_NAME,
            "claimantName", "John Smith",
            "nextStepUrl", MANAGE_CASE_URL + "/cases/case-details/PCS/PCS/" + TEST_CASE_REFERENCE
        ));
    }

    @Test
    void shouldSendNotificationToMultipleClaimants() {
        // Given
        PartyEntity orgClaimant = PartyEntity.builder()
            .orgName("Org Ltd")
            .emailAddress("org@example.com")
            .build();
        PartyEntity individualClaimant = PartyEntity.builder()
            .firstName("John")
            .lastName("Smith")
            .emailAddress("john.smith@example.com")
            .build();
        ClaimEntity claim = ClaimEntity.builder().build();
        claim.addParty(orgClaimant, PartyRole.CLAIMANT);
        claim.addParty(individualClaimant, PartyRole.CLAIMANT);

        PcsCaseEntity pcsCase = PcsCaseEntity.builder().caseReference(TEST_CASE_REFERENCE).build();
        pcsCase.addClaim(claim);

        when(notificationPersonalisationFactory.getFormattedCaseName(pcsCase)).thenReturn(CASE_NAME);

        // When
        evictionScheduledNotificationService.sendClaimantEvictionScheduledEmailNotification(pcsCase);

        // Then
        verify(notificationService, times(2)).sendEmail(
            recipientCaptor.capture(),
            eq(EmailTemplate.EVICTION_DATE_SCHEDULED),
            eq(NotificationClaimType.ENFORCEMENT),
            personalisationCaptor.capture()
        );
        assertThat(recipientCaptor.getAllValues()).containsExactly(
            new NotificationRecipient("org@example.com", orgClaimant, pcsCase, null, PartyRole.CLAIMANT),
            new NotificationRecipient("john.smith@example.com", individualClaimant, pcsCase, null, PartyRole.CLAIMANT)
        );
        assertThat(personalisationCaptor.getAllValues())
            .extracting(personalisation -> personalisation.toMap().get("claimantName"))
            .containsExactly("Org Ltd", "John Smith");
    }
}
