package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.PackDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.AccessCodeActivityLogService;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HearingNoticePackSenderTest {

    private static final UUID CASE_ID = UUID.randomUUID();
    private static final long CASE_REFERENCE = 1234567890123456L;

    @Mock
    private PackRecipientResolver packRecipientResolver;
    @Mock
    private BulkPrintService bulkPrintService;
    @Mock
    private AccessCodeActivityLogService accessCodeActivityLogService;

    private HearingNoticePackSender underTest;

    private final PcsCaseEntity pcsCase = PcsCaseEntity.builder().caseReference(CASE_REFERENCE).build();
    private final PartyEntity recipient = PartyEntity.builder().id(UUID.randomUUID()).build();
    private final DocumentEntity gaForm = DocumentEntity.builder().id(UUID.randomUUID()).build();
    private final AddressUK address = AddressUK.builder().addressLine1("1 High Street").build();

    @BeforeEach
    void setUp() {
        underTest = new HearingNoticePackSender(packRecipientResolver, bulkPrintService,
            new PackSendRecorder(accessCodeActivityLogService));
    }

    @Test
    @DisplayName("Does nothing when there are no recipients")
    void shouldDoNothingWhenNoRecipients() {
        when(packRecipientResolver.resolveHearingNoticeRecipients(CASE_ID)).thenReturn(List.of());

        underTest.sendHearingNoticePacks(CASE_ID);

        verifyNoInteractions(bulkPrintService, accessCodeActivityLogService);
    }

    @Test
    @DisplayName("Posts each resolved recipient with HEARING_NOTICE_PACK and records the send")
    void shouldPostRecipientAndRecordPackSent() {
        when(packRecipientResolver.resolveHearingNoticeRecipients(CASE_ID)).thenReturn(List.of(
            new ResolvedRecipient(pcsCase, recipient, LetterType.HEARING_NOTICE_PACK,
                List.of(gaForm), "Acme Ltd", address)));
        SentLetter sentLetter = new SentLetter(UUID.randomUUID(), "Acme Ltd", List.of("1 High Street"));
        when(bulkPrintService.sendPack(any(), any(), any(), any(), any(), any())).thenReturn(sentLetter);

        underTest.sendHearingNoticePacks(CASE_ID);

        verify(bulkPrintService).sendPack(pcsCase, recipient, LetterType.HEARING_NOTICE_PACK, "Acme Ltd", address,
            List.of(gaForm));
        verify(accessCodeActivityLogService).recordPackSent(eq(pcsCase), eq(recipient), any(PackDetails.class),
            eq(sentLetter));
    }

    @Test
    @DisplayName("Records a pack-send failure when the send throws a missing address")
    void shouldRecordFailureWhenSendThrowsMissingAddress() {
        when(packRecipientResolver.resolveHearingNoticeRecipients(CASE_ID)).thenReturn(List.of(
            new ResolvedRecipient(pcsCase, recipient, LetterType.HEARING_NOTICE_PACK, List.of(gaForm),
                "Acme Ltd", address)));
        when(bulkPrintService.sendPack(any(), any(), any(), any(), any(), any()))
            .thenThrow(new MissingPostalAddressException("no address"));

        underTest.sendHearingNoticePacks(CASE_ID);

        verify(accessCodeActivityLogService).recordPackFailed(eq(pcsCase), eq(recipient), any(PackDetails.class));
    }

    @Nested
    @DisplayName("HMC Hearing Notice Tests")
    class HmcHearing {

        private final DocumentEntity notice = DocumentEntity.builder().id(UUID.randomUUID()).build();
        private final ResolvedRecipient resolved = new ResolvedRecipient(pcsCase, recipient,
            LetterType.HEARING_NOTICE_PACK, List.of(notice), "Lisa Friend", address);

        @Test
        void shouldDoNothingWhenNoNoticeIsDueToBePosted() {
            when(packRecipientResolver.resolveHmcHearingNoticeRecipients(CASE_ID)).thenReturn(List.of());
            when(packRecipientResolver.resolveHmcHearingNoticeRecipients(CASE_REFERENCE)).thenReturn(List.of());

            underTest.sendHmcHearingNoticePacks(CASE_ID);
            underTest.sendHmcHearingNoticePacks(CASE_REFERENCE);

            verifyNoInteractions(bulkPrintService, accessCodeActivityLogService);
        }

        @Test
        void shouldPostEachRecipientFoundByCaseIdAndRecordTheSend() {
            when(packRecipientResolver.resolveHmcHearingNoticeRecipients(CASE_ID)).thenReturn(List.of(resolved));
            SentLetter sentLetter = new SentLetter(UUID.randomUUID(), "Lisa Friend", List.of("1 High Street"));
            when(bulkPrintService.sendPack(any(), any(), any(), any(), any(), any())).thenReturn(sentLetter);

            underTest.sendHmcHearingNoticePacks(CASE_ID);

            verify(bulkPrintService).sendPack(pcsCase, recipient, LetterType.HEARING_NOTICE_PACK, "Lisa Friend",
                address, List.of(notice));
            verify(accessCodeActivityLogService).recordPackSent(eq(pcsCase), eq(recipient), any(PackDetails.class),
                eq(sentLetter));
        }

        @Test
        void shouldPostEachRecipientFoundByCaseReferenceAndRecordTheSend() {
            when(packRecipientResolver.resolveHmcHearingNoticeRecipients(CASE_REFERENCE))
                .thenReturn(List.of(resolved));
            SentLetter sentLetter = new SentLetter(UUID.randomUUID(), "Lisa Friend", List.of("1 High Street"));
            when(bulkPrintService.sendPack(any(), any(), any(), any(), any(), any())).thenReturn(sentLetter);

            underTest.sendHmcHearingNoticePacks(CASE_REFERENCE);

            verify(bulkPrintService).sendPack(pcsCase, recipient, LetterType.HEARING_NOTICE_PACK, "Lisa Friend",
                address, List.of(notice));
            verify(accessCodeActivityLogService).recordPackSent(eq(pcsCase), eq(recipient), any(PackDetails.class),
                eq(sentLetter));
        }

        @Test
        void shouldRecordAFailedSendWithoutThrowing() {
            when(packRecipientResolver.resolveHmcHearingNoticeRecipients(CASE_REFERENCE))
                .thenReturn(List.of(resolved));
            when(bulkPrintService.sendPack(any(), any(), any(), any(), any(), any()))
                .thenThrow(new MissingPostalAddressException("no address"));

            underTest.sendHmcHearingNoticePacks(CASE_REFERENCE);

            verify(accessCodeActivityLogService).recordPackFailed(eq(pcsCase), eq(recipient), any(PackDetails.class));
        }
    }
}
