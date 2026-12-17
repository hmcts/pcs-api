package uk.gov.hmcts.reform.pcs.notify.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementOrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseNameFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseReferenceFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationClaimType;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationRecipient;
import uk.gov.hmcts.reform.pcs.notify.template.EmailTemplateLanguage;
import uk.gov.hmcts.reform.pcs.notify.template.EnforcementEmailTemplate;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.TemplatePersonalisation;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.EnforcementDataUtil.buildEnforcementTypes;

@ExtendWith(MockitoExtension.class)
class EnforcementNotificationServiceTest {

    private static final long CASE_REFERENCE = 1234567812345678L;

    @Mock
    private NotificationService notificationService;
    @Mock
    private EmailService emailService;
    @Mock
    private PartyService partyService;
    @Mock
    private CaseNameFormatter caseNameFormatter;
    @Mock
    private CaseReferenceFormatter caseReferenceFormatter;

    @InjectMocks
    private EnforcementNotificationService underTest;

    @ParameterizedTest
    @CsvSource({"WARRANT, WARRANT_OF_POSSESSION_SUBMITTED", "WRIT, WRIT_OF_POSSESSION_SUBMITTED"})
    @DisplayName("A warrant or writ for an English case sends its submitted email in English")
    void givenEnglishCase_whenSendApplicationSubmittedEmail_thenSendEnglishEmail(
        SelectEnforcementType enforcementType, EnforcementEmailTemplate expectedTemplate) {
        EnforcementOrderEntity order = order(enforcementType);
        NotificationRecipient recipient = recipientFor(order);

        underTest.sendApplicationSubmittedEmail(order);

        ArgumentCaptor<TemplatePersonalisation> personalisation =
            ArgumentCaptor.forClass(TemplatePersonalisation.class);
        verify(emailService).sendEmail(eq(recipient), eq(expectedTemplate),
                                       eq(EmailTemplateLanguage.ENGLISH), personalisation.capture(),
                                       eq(NotificationClaimType.ENFORCEMENT));
        assertThat(personalisation.getValue().toMap())
            .containsEntry("salutationName", "Claimant Name")
            .containsEntry("caseNumber", "1234-5678-1234-5678")
            .containsEntry("caseName", "Claimant v Defendant");
    }

    @ParameterizedTest
    @CsvSource({"WARRANT, WARRANT_OF_POSSESSION_SUBMITTED", "WRIT, WRIT_OF_POSSESSION_SUBMITTED"})
    @DisplayName("A warrant or writ for a case in Wales sends its submitted email in Welsh")
    void givenWelshCase_whenSendApplicationSubmittedEmail_thenSendWelshEmail(
        SelectEnforcementType enforcementType, EnforcementEmailTemplate expectedTemplate) {
        EnforcementOrderEntity order = order(enforcementType);
        NotificationRecipient recipient = recipientFor(order);
        when(order.getPcsCase().getLegislativeCountry()).thenReturn(LegislativeCountry.WALES);

        underTest.sendApplicationSubmittedEmail(order);

        verify(emailService).sendEmail(eq(recipient), eq(expectedTemplate),
                                       eq(EmailTemplateLanguage.WELSH), any(),
                                       eq(NotificationClaimType.ENFORCEMENT));
    }

    @ParameterizedTest
    @CsvSource({"ENGLAND, ENGLISH", "WALES, WELSH", "SCOTLAND, ENGLISH", "ISLE_OF_MAN, ENGLISH",
        "CHANNEL_ISLANDS, ENGLISH", "NORTHERN_IRELAND, ENGLISH"})
    @DisplayName("Only a case in Wales gets the Welsh email")
    void givenLegislativeCountry_whenSendApplicationSubmittedEmail_thenSendInExpectedLanguage(

        LegislativeCountry legislativeCountry, EmailTemplateLanguage expectedLanguage) {
        EnforcementOrderEntity order = order(SelectEnforcementType.WRIT);

        NotificationRecipient recipient = recipientFor(order);
        when(order.getPcsCase().getLegislativeCountry()).thenReturn(legislativeCountry);

        underTest.sendApplicationSubmittedEmail(order);

        verify(emailService).sendEmail(eq(recipient),
                                       eq(EnforcementEmailTemplate.WRIT_OF_POSSESSION_SUBMITTED),
                                       eq(expectedLanguage), any(), eq(NotificationClaimType.ENFORCEMENT));
    }

    @Test
    @DisplayName("No email is sent for an enforcement type that has no submitted email template")
    void givenTypeWithoutTemplate_whenSendApplicationSubmittedEmail_thenDoNotSendEmail() {
        underTest.sendApplicationSubmittedEmail(order(SelectEnforcementType.WRIT_OF_RESTITUTION));

        verifyNoInteractions(emailService, notificationService, partyService);
    }

    private static EnforcementOrderEntity order(SelectEnforcementType enforcementType) {
        EnforcementOrderEntity order = new EnforcementOrderEntity();
        order.setPcsCase(mock(PcsCaseEntity.class));
        order.setEnforcementOrder(EnforcementOrder.builder()
                                      .chooseEnforcementType(buildEnforcementTypes(enforcementType))
                                      .build());
        return order;
    }

    private NotificationRecipient recipientFor(EnforcementOrderEntity order) {
        PcsCaseEntity pcsCase = order.getPcsCase();
        ClaimEntity mainClaim = mock(ClaimEntity.class);
        PartyEntity claimant = new PartyEntity();
        NotificationRecipient recipient =
            new NotificationRecipient("claimant@example.com", claimant, pcsCase, mainClaim, PartyRole.CLAIMANT);
        when(pcsCase.getCaseReference()).thenReturn(CASE_REFERENCE);
        when(pcsCase.getMainClaim()).thenReturn(mainClaim);
        when(partyService.getPrimaryClaimantPartyEntity(pcsCase)).thenReturn(claimant);
        when(partyService.getPartyName(claimant)).thenReturn("Claimant Name");
        when(caseReferenceFormatter.formatCaseReferenceWithDashes(CASE_REFERENCE)).thenReturn("1234-5678-1234-5678");
        when(caseNameFormatter.formatCaseName(pcsCase)).thenReturn("Claimant v Defendant");
        when(notificationService.claimantRecipient(mainClaim, claimant)).thenReturn(recipient);
        return recipient;
    }
}
