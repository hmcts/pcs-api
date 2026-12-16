package uk.gov.hmcts.reform.pcs.notify.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeePaymentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.feeandpay.FeePaymentRepository;
import uk.gov.hmcts.reform.pcs.exception.FeePaymentNotFoundException;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FeePaymentNotificationServiceTest {

    @Mock
    private NotificationService notificationService;
    @Mock
    private PrivateLandlordClaimEmailService privateLandlordClaimEmailService;
    @Mock
    private FeePaymentRepository feePaymentRepository;

    @InjectMocks
    private FeePaymentNotificationService underTest;

    @Test
    void shouldSendClaimantClaimIssuedEmailNotification() {
        Integer feePaymentId = 1;
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().caseReference(1234L).build();
        ClaimEntity claim = ClaimEntity.builder().pcsCase(pcsCaseEntity).languageUsed(LanguageUsed.ENGLISH).build();
        FeePaymentEntity feePayment = FeePaymentEntity.builder()
            .id(feePaymentId)
            .claim(claim)
            .build();
        when(feePaymentRepository.findById(feePaymentId)).thenReturn(Optional.of(feePayment));

        underTest.sendClaimantPaidCaseIssuedNotification(feePaymentId);

        verify(notificationService).sendClaimantClaimIssuedEmailNotification(claim);
        verifyNoInteractions(privateLandlordClaimEmailService);
    }

    @Test
    void shouldSendCitizenClaimantThePrivateLandlordClaimIssuedEmail() {
        final Integer feePaymentId = 1;
        PartyEntity creator = new PartyEntity();
        creator.setClaimCreator(true);
        creator.setIdamId(UUID.randomUUID().toString());
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().caseReference(1234L).build();
        pcsCaseEntity.addParty(creator);
        ClaimEntity claim = ClaimEntity.builder().pcsCase(pcsCaseEntity).languageUsed(LanguageUsed.ENGLISH).build();
        FeePaymentEntity feePayment = FeePaymentEntity.builder()
            .id(feePaymentId)
            .claim(claim)
            .build();
        when(feePaymentRepository.findById(feePaymentId)).thenReturn(Optional.of(feePayment));

        underTest.sendClaimantPaidCaseIssuedNotification(feePaymentId);

        verify(privateLandlordClaimEmailService).sendClaimIssued(claim);
        verifyNoInteractions(notificationService);
    }

    @Test
    void shouldThrowExceptionWhenFeePaymentNotFound() {
        Integer feePaymentId = 1;
        when(feePaymentRepository.findById(feePaymentId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> underTest.sendClaimantPaidCaseIssuedNotification(feePaymentId))
            .isInstanceOf(FeePaymentNotFoundException.class)
            .hasMessageContaining("Fee payment not found: " + feePaymentId);
    }
}
