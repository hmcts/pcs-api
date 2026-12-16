package uk.gov.hmcts.reform.pcs.notify.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.config.NotificationTemplateConfiguration;
import uk.gov.hmcts.reform.pcs.exception.PartyNotFoundException;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationClaimType;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationRecipient;
import uk.gov.hmcts.reform.pcs.notify.template.EmailTemplateLanguage;
import uk.gov.hmcts.reform.pcs.notify.template.PrivateLandlordEmailTemplate;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.BasePersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.CitizenClaimSavedForLaterPersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.ClaimBasePersonalisation;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PrivateLandlordClaimEmailServiceTest {

    private static final long CASE_REFERENCE = 1234567890123456L;

    @Mock
    private EmailService emailService;
    @Mock
    private NotificationPersonalisationFactory notificationPersonalisationFactory;
    @Mock
    private PartyService partyService;
    @Mock
    private NotificationService notificationService;
    @Mock
    private NotificationTemplateConfiguration templateConfiguration;

    @InjectMocks
    private PrivateLandlordClaimEmailService underTest;

    private final ArgumentCaptor<NotificationRecipient> recipient =
        ArgumentCaptor.forClass(NotificationRecipient.class);

    @BeforeEach
    void release14IsOn() {
        lenient().when(templateConfiguration.isRelease14Enabled()).thenReturn(true);
    }

    private static PcsCaseEntity pcsCase() {
        return PcsCaseEntity.builder().caseReference(CASE_REFERENCE).build();
    }

    @Nested
    class ClaimSavedForLater {

        private static final UserInfo ACCOUNT = UserInfo.builder()
            .sub("account@example.com").givenName("Lee").familyName("Landlord").build();

        private final CitizenClaimSavedForLaterPersonalisation personalisation =
            CitizenClaimSavedForLaterPersonalisation.builder()
                .toLineClaimantName("Lee Landlord")
                .caseNumber("1234-5678-9012-3456")
                .caseName("Lee Landlord vs Persons unknown")
                .build();

        private void givenPersonalisation() {
            lenient().when(notificationPersonalisationFactory.forCitizenClaimSavedForLater(
                    eq(CASE_REFERENCE), any(), any()))
                .thenReturn(personalisation);
        }

        private String sentTo() {
            verify(emailService).sendEmail(recipient.capture(), eq(PrivateLandlordEmailTemplate.CLAIM_SAVED_FOR_LATER),
                eq(EmailTemplateLanguage.ENGLISH), eq(personalisation), eq(NotificationClaimType.POSSESSION_CLAIM));
            return recipient.getValue().email();
        }

        @Test
        void sendsThePebbleEmailToTheAccountEmailBeforeTheEmailQuestion() {
            givenPersonalisation();
            CitizenPossessionClaim claim = CitizenPossessionClaim.builder().build();

            underTest.sendClaimSavedForLater(pcsCase(), claim, ACCOUNT);

            assertThat(sentTo()).isEqualTo("account@example.com");
            assertThat(recipient.getValue().recipientRole()).isEqualTo(PartyRole.CLAIMANT);
            verify(notificationPersonalisationFactory).forCitizenClaimSavedForLater(CASE_REFERENCE, claim, ACCOUNT);
        }

        @Test
        void sendsToTheAccountEmailWhenTheClaimantChoseIt() {
            givenPersonalisation();

            underTest.sendClaimSavedForLater(pcsCase(), claimWithEmail(VerticalYesNo.YES, "copied@example.com"),
                ACCOUNT);

            assertThat(sentTo()).isEqualTo("account@example.com");
        }

        @Test
        void sendsToTheEmailAddressTheClaimantGaveInsteadOfTheAccounts() {
            givenPersonalisation();

            underTest.sendClaimSavedForLater(pcsCase(), claimWithEmail(VerticalYesNo.NO, "lettings@example.com"),
                ACCOUNT);

            assertThat(sentTo()).isEqualTo("lettings@example.com");
        }

        @Test
        void sendsToTheAccountEmailWhenTheClaimantSaidNoButGaveNoAddress() {
            givenPersonalisation();

            underTest.sendClaimSavedForLater(pcsCase(), claimWithEmail(VerticalYesNo.NO, " "), ACCOUNT);

            assertThat(sentTo()).isEqualTo("account@example.com");
        }

        @Test
        void skipsWhenThereIsNoEmailAddress() {
            underTest.sendClaimSavedForLater(pcsCase(), CitizenPossessionClaim.builder().build(),
                UserInfo.builder().build());

            verifyNoInteractions(emailService);
        }

        @Test
        void doesNotThrowWhenTheEmailFails() {
            givenPersonalisation();
            doThrow(new IllegalStateException("notify down")).when(emailService)
                .sendEmail(any(), any(), any(), any(), any());

            assertThatCode(() -> underTest.sendClaimSavedForLater(
                pcsCase(), CitizenPossessionClaim.builder().build(), ACCOUNT))
                .doesNotThrowAnyException();
        }

        @Test
        void sendsTheOldNotifyEmailUntilRelease14IsOn() {
            when(templateConfiguration.isRelease14Enabled()).thenReturn(false);
            PcsCaseEntity pcsCase = pcsCase();
            CitizenPossessionClaim claim = CitizenPossessionClaim.builder().build();

            underTest.sendClaimSavedForLater(pcsCase, claim, ACCOUNT);

            verify(notificationService).sendCitizenClaimSavedForLaterEmailNotification(pcsCase, claim, ACCOUNT);
            verifyNoInteractions(emailService);
        }

        private CitizenPossessionClaim claimWithEmail(VerticalYesNo contactByEmail, String emailAddress) {
            return CitizenPossessionClaim.builder()
                .claimant(ClientClaimantDetails.builder()
                              .contactByEmail(contactByEmail)
                              .emailAddress(emailAddress)
                              .build())
                .build();
        }
    }

    @Nested
    class ClaimIssued {

        @Test
        void sendsThePebbleEmailToTheClaimantWithTheLinkToTheirDashboard() {
            PartyEntity claimant = new PartyEntity();
            claimant.setEmailAddress("claimant@example.com");
            ClaimEntity claim = ClaimEntity.builder().pcsCase(pcsCase()).build();
            ClaimBasePersonalisation personalisation = ClaimBasePersonalisation.builder()
                .base(BasePersonalisation.builder()
                          .firstName("Jane").lastName("Smith")
                          .caseNumber("1234-5678-9012-3456").caseName("Jane Smith vs John Doe")
                          .claimantName("JANE SMITH").primaryDefendantName("JOHN DOE")
                          .build())
                .nextStepUrl("https://frontend/case/1234567890123456/claimant-dashboard")
                .build();
            when(partyService.getPrimaryClaimantPartyEntity(claim.getPcsCase())).thenReturn(claimant);
            when(notificationPersonalisationFactory.forCitizenClaimant(claim)).thenReturn(personalisation);

            underTest.sendClaimIssued(claim);

            verify(emailService).sendEmail(recipient.capture(), eq(PrivateLandlordEmailTemplate.CLAIM_ISSUED),
                eq(EmailTemplateLanguage.ENGLISH), eq(personalisation), eq(NotificationClaimType.POSSESSION_CLAIM));
            assertThat(recipient.getValue().email()).isEqualTo("claimant@example.com");
            assertThat(recipient.getValue().party()).isEqualTo(claimant);
            assertThat(recipient.getValue().claim()).isEqualTo(claim);
        }

        @Test
        void sendsTheOldNotifyEmailUntilRelease14IsOn() {
            when(templateConfiguration.isRelease14Enabled()).thenReturn(false);
            ClaimEntity claim = ClaimEntity.builder().pcsCase(pcsCase()).build();

            underTest.sendClaimIssued(claim);

            verify(notificationService).sendClaimantClaimIssuedEmailNotification(claim);
            verifyNoInteractions(emailService, partyService);
        }

        @Test
        void throwsWhenTheClaimHasNoClaimant() {
            UUID claimId = UUID.randomUUID();
            ClaimEntity claim = ClaimEntity.builder().id(claimId).pcsCase(pcsCase()).build();
            when(partyService.getPrimaryClaimantPartyEntity(claim.getPcsCase())).thenReturn(null);

            assertThatThrownBy(() -> underTest.sendClaimIssued(claim))
                .isInstanceOf(PartyNotFoundException.class)
                .hasMessage("No claimant party found for claim: " + claimId);
            verifyNoInteractions(emailService);
        }
    }
}
