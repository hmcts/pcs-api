package uk.gov.hmcts.reform.pcs.notify.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementOrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseFlagService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.notify.template.EmailTemplate;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.EnforcementDataUtil.buildEnforcementTypes;

@ExtendWith(MockitoExtension.class)
class EnforcementNotificationServiceTest {

    @Mock
    private NotificationService notificationService;
    @Mock
    private PartyService partyService;
    @Mock
    private CaseFlagService caseFlagService;

    @InjectMocks
    private EnforcementNotificationService underTest;

    @Test
    @DisplayName("A warrant sends the warrant submitted email in English when there is no Welsh flag")
    void givenWarrantAndNoWelshFlag_whenSendApplicationSubmittedEmail_thenSendEnglishWarrantEmail() {
        EnforcementOrderEntity order = order(SelectEnforcementType.WARRANT);
        PartyEntity claimant = claimantFor(order);

        underTest.sendApplicationSubmittedEmail(order);

        verify(notificationService).sendEnforcementEmail(
            claimant, EmailTemplate.WARRANT_OF_POSSESSION_SUBMITTED, LanguageUsed.ENGLISH);
    }

    @Test
    @DisplayName("A claimant or case with a Welsh communications flag gets the Welsh email")
    void givenWelshCommunicationsFlag_whenSendApplicationSubmittedEmail_thenSendWelshEmail() {
        EnforcementOrderEntity order = order(SelectEnforcementType.WARRANT);
        PartyEntity claimant = claimantFor(order);
        when(caseFlagService.shouldReceiveWelshCommunications(claimant, order.getPcsCase())).thenReturn(true);

        underTest.sendApplicationSubmittedEmail(order);

        verify(notificationService).sendEnforcementEmail(
            claimant, EmailTemplate.WARRANT_OF_POSSESSION_SUBMITTED, LanguageUsed.WELSH);
    }

    @Test
    @DisplayName("A writ sends the writ submitted email in English when there is no Welsh flag")
    void givenWritAndNoWelshFlag_whenSendApplicationSubmittedEmail_thenSendEnglishWritEmail() {
        EnforcementOrderEntity order = order(SelectEnforcementType.WRIT);
        PartyEntity claimant = claimantFor(order);

        underTest.sendApplicationSubmittedEmail(order);

        verify(notificationService).sendEnforcementEmail(
            claimant, EmailTemplate.WRIT_OF_POSSESSION_SUBMITTED, LanguageUsed.ENGLISH);
    }

    @Test
    @DisplayName("A writ for a claimant or case with a Welsh communications flag sends the Welsh writ email")
    void givenWritAndWelshCommunicationsFlag_whenSendApplicationSubmittedEmail_thenSendWelshWritEmail() {
        EnforcementOrderEntity order = order(SelectEnforcementType.WRIT);
        PartyEntity claimant = claimantFor(order);
        when(caseFlagService.shouldReceiveWelshCommunications(claimant, order.getPcsCase())).thenReturn(true);

        underTest.sendApplicationSubmittedEmail(order);

        verify(notificationService).sendEnforcementEmail(
            claimant, EmailTemplate.WRIT_OF_POSSESSION_SUBMITTED, LanguageUsed.WELSH);
    }

    @Test
    @DisplayName("No email is sent for an enforcement type that has no submitted email template")
    void givenTypeWithoutTemplate_whenSendApplicationSubmittedEmail_thenDoNotSendEmail() {
        underTest.sendApplicationSubmittedEmail(order(SelectEnforcementType.WRIT_OF_RESTITUTION));

        verifyNoInteractions(notificationService, partyService, caseFlagService);
    }

    private static EnforcementOrderEntity order(SelectEnforcementType enforcementType) {
        EnforcementOrderEntity order = new EnforcementOrderEntity();
        order.setPcsCase(new PcsCaseEntity());
        order.setEnforcementOrder(EnforcementOrder.builder()
                                      .chooseEnforcementType(buildEnforcementTypes(enforcementType))
                                      .build());
        return order;
    }

    private PartyEntity claimantFor(EnforcementOrderEntity order) {
        PartyEntity claimant = new PartyEntity();
        when(partyService.getPrimaryClaimantPartyEntity(order.getPcsCase())).thenReturn(claimant);
        return claimant;
    }
}
