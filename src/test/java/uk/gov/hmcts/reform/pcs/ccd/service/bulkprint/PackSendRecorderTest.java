package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.FailureReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.PackDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.DefendantResponseEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.AccessCodeActivityLogService;

import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class PackSendRecorderTest {

    @Mock
    private AccessCodeActivityLogService accessCodeActivityLogService;

    @InjectMocks
    private PackSendRecorder underTest;

    @Captor
    private ArgumentCaptor<PackDetails> packDetailsCaptor;

    private final PcsCaseEntity pcsCase = PcsCaseEntity.builder().caseReference(1234567890123456L).build();
    private final PartyEntity recipient = PartyEntity.builder().id(UUID.randomUUID()).build();
    private final DocumentEntity document = DocumentEntity.builder()
        .id(UUID.randomUUID()).type(DocumentType.DEFENDANT_RESPONSE).build();

    @Test
    @DisplayName("Records a PACK_SENT row carrying the letterId and documents on success")
    void shouldRecordPackSentOnSuccess() {
        UUID letterId = UUID.randomUUID();
        Supplier<SentLetter> sendAction = () -> new SentLetter(letterId, "Recipient", List.of());

        underTest.sendAndRecord(pcsCase, recipient, LetterType.DEFENCE_PACK, List.of(document), sendAction);

        verify(accessCodeActivityLogService)
            .recordPackSent(eq(pcsCase), eq(recipient), packDetailsCaptor.capture(), any());
        verify(accessCodeActivityLogService, never()).recordPackFailed(any(), any(), any());
        PackDetails details = packDetailsCaptor.getValue();
        assertThat(details.packType()).isEqualTo(LetterType.DEFENCE_PACK);
        assertThat(details.letterId()).isEqualTo(letterId);
        assertThat(details.documents()).singleElement().satisfies(ref -> {
            assertThat(ref.id()).isEqualTo(document.getId());
            assertThat(ref.type()).isEqualTo(DocumentType.DEFENDANT_RESPONSE);
        });
    }

    @Test
    @DisplayName("Records evidence left out of a posted pack as omitted, never as sent, so it can be posted by hand")
    void shouldRecordOmittedEvidenceAsNotSent() {
        UUID letterId = UUID.randomUUID();
        DocumentEntity claimForm = DocumentEntity.builder().id(UUID.randomUUID()).type(DocumentType.CLAIM).build();
        DocumentEntity posted = DocumentEntity.builder().id(UUID.randomUUID()).type(DocumentType.RENT_STATEMENT)
            .build();
        DocumentEntity video = DocumentEntity.builder().id(UUID.randomUUID()).type(DocumentType.PHOTOGRAPHIC_EVIDENCE)
            .build();
        Supplier<SentLetter> sendAction = () -> new SentLetter(letterId, "Recipient", List.of(), List.of(
            new OmittedEvidence(video, OmittedEvidence.Reason.NOT_PRINTABLE, "video/mp4 cannot be converted")));

        underTest.sendAndRecord(pcsCase, recipient, LetterType.DEFENDANT_CLAIM_PACK,
            List.of(claimForm, posted, video), sendAction);

        verify(accessCodeActivityLogService)
            .recordPackSent(eq(pcsCase), eq(recipient), packDetailsCaptor.capture(), any());
        PackDetails details = packDetailsCaptor.getValue();
        assertThat(details.documents()).extracting(ref -> ref.id()).containsExactly(claimForm.getId(), posted.getId());
        assertThat(details.omitted()).singleElement().satisfies(ref -> {
            assertThat(ref.id()).isEqualTo(video.getId());
            assertThat(ref.type()).isEqualTo(DocumentType.PHOTOGRAPHIC_EVIDENCE);
            assertThat(ref.reason()).isEqualTo("NOT_PRINTABLE");
            assertThat(ref.detail()).contains("video/mp4");
        });
    }

    @Test
    @DisplayName("Writes no omitted list for a pack posted whole, so its PACK_SENT row is unchanged")
    void shouldWriteNoOmittedListForAWholePack() throws Exception {
        underTest.sendAndRecord(pcsCase, recipient, LetterType.DEFENCE_PACK, List.of(document),
            () -> new SentLetter(UUID.randomUUID(), "Recipient", List.of()));

        verify(accessCodeActivityLogService)
            .recordPackSent(eq(pcsCase), eq(recipient), packDetailsCaptor.capture(), any());
        assertThat(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(packDetailsCaptor.getValue()))
            .doesNotContain("omitted");
    }

    @Test
    @DisplayName("Marks the claim form self=true for the claimant and self=false for a defendant")
    void shouldResolveClaimFormOwnershipToClaimant() {
        PartyEntity claimant = PartyEntity.builder().id(UUID.randomUUID()).build();
        PartyEntity defendant = PartyEntity.builder().id(UUID.randomUUID()).build();
        ClaimEntity claim = ClaimEntity.builder()
            .claimParties(List.of(
                ClaimPartyEntity.builder().party(claimant).role(PartyRole.CLAIMANT).build(),
                ClaimPartyEntity.builder().party(defendant).role(PartyRole.DEFENDANT).rank(1).build()))
            .build();
        PcsCaseEntity caseWithClaim = PcsCaseEntity.builder()
            .caseReference(1234567890123456L).claims(List.of(claim)).build();
        DocumentEntity claimForm = DocumentEntity.builder()
            .id(UUID.randomUUID()).type(DocumentType.CLAIM).build();
        DocumentEntity accessCode = DocumentEntity.builder()
            .id(UUID.randomUUID()).type(DocumentType.DEFENDANT_ACCESS_CODE).party(defendant).build();

        underTest.sendAndRecord(caseWithClaim, claimant, LetterType.CLAIMANT_CLAIM_PACK,
                                List.of(claimForm), PackSendRecorderTest::sentLetter);
        underTest.sendAndRecord(caseWithClaim, defendant, LetterType.DEFENDANT_CLAIM_PACK,
                                List.of(claimForm, accessCode), PackSendRecorderTest::sentLetter);

        verify(accessCodeActivityLogService)
            .recordPackSent(eq(caseWithClaim), eq(claimant), packDetailsCaptor.capture(), any());
        assertThat(packDetailsCaptor.getValue().documents()).singleElement().satisfies(ref -> {
            assertThat(ref.self()).isTrue();
            assertThat(ref.defendantNumber()).isNull();
        });

        verify(accessCodeActivityLogService)
            .recordPackSent(eq(caseWithClaim), eq(defendant), packDetailsCaptor.capture(), any());
        assertThat(packDetailsCaptor.getValue().documents()).satisfiesExactly(
            claimRef -> {
                assertThat(claimRef.type()).isEqualTo(DocumentType.CLAIM);
                assertThat(claimRef.self()).isFalse();
                assertThat(claimRef.defendantNumber()).isNull();
            },
            accessCodeRef -> {
                assertThat(accessCodeRef.type()).isEqualTo(DocumentType.DEFENDANT_ACCESS_CODE);
                assertThat(accessCodeRef.self()).isTrue();
                assertThat(accessCodeRef.defendantNumber()).isEqualTo(1);
            });
    }

    @Test
    @DisplayName("Records a retryable PACK_FAILED row on a generic send failure")
    void shouldRecordRetryableFailureOnGenericException() {
        Supplier<SentLetter> sendAction = () -> {
            throw new RuntimeException("send-letter blew up");
        };

        underTest.sendAndRecord(pcsCase, recipient, LetterType.DEFENCE_PACK, List.of(document), sendAction);

        verify(accessCodeActivityLogService)
            .recordPackFailed(eq(pcsCase), eq(recipient), packDetailsCaptor.capture());
        verify(accessCodeActivityLogService, never()).recordPackSent(any(), any(), any(), any());
        PackDetails details = packDetailsCaptor.getValue();
        assertThat(details.terminal()).isFalse();
        assertThat(details.failureReason()).isEqualTo(FailureReason.UNKNOWN);
        assertThat(details.letterId()).isNull();
        assertThat(details.errorDetail()).isEqualTo("RuntimeException: send-letter blew up");
    }

    @Test
    @DisplayName("Records a terminal PACK_FAILED row when the recipient has no postal address")
    void shouldRecordTerminalFailureOnMissingAddress() {
        Supplier<SentLetter> sendAction = () -> {
            throw new MissingPostalAddressException("no usable address");
        };

        underTest.sendAndRecord(pcsCase, recipient, LetterType.DEFENCE_PACK, List.of(document), sendAction);

        verify(accessCodeActivityLogService)
            .recordPackFailed(eq(pcsCase), eq(recipient), packDetailsCaptor.capture());
        verify(accessCodeActivityLogService, never()).recordPackSent(any(), any(), any(), any());
        PackDetails details = packDetailsCaptor.getValue();
        assertThat(details.terminal()).isTrue();
        assertThat(details.failureReason()).isEqualTo(FailureReason.MISSING_ADDRESS);
        assertThat(details.errorDetail()).isEqualTo("MissingPostalAddressException: no usable address");
    }

    @Test
    @DisplayName("Marks the GA submission document self=true for the applicant")
    void shouldResolveGenAppOwnershipToApplicant() {
        PartyEntity applicant = PartyEntity.builder().id(UUID.randomUUID()).build();
        PartyEntity otherParty = PartyEntity.builder().id(UUID.randomUUID()).build();
        DocumentEntity gaForm = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .type(DocumentType.GENERAL_APPLICATION)
            .generalApplication(GenAppEntity.builder().party(applicant).build())
            .build();

        underTest.sendAndRecord(pcsCase, applicant, LetterType.GEN_APP_PACK, List.of(gaForm),
            PackSendRecorderTest::sentLetter);
        underTest.sendAndRecord(pcsCase, otherParty, LetterType.GEN_APP_PACK, List.of(gaForm),
            PackSendRecorderTest::sentLetter);

        verify(accessCodeActivityLogService)
            .recordPackSent(eq(pcsCase), eq(applicant), packDetailsCaptor.capture(), any());
        assertThat(packDetailsCaptor.getValue().documents()).singleElement().satisfies(ref -> {
            assertThat(ref.self()).isTrue();
            assertThat(ref.type()).isEqualTo(DocumentType.GENERAL_APPLICATION);
        });

        verify(accessCodeActivityLogService)
            .recordPackSent(eq(pcsCase), eq(otherParty), packDetailsCaptor.capture(), any());
        assertThat(packDetailsCaptor.getValue().documents()).singleElement().satisfies(ref ->
            assertThat(ref.self()).isFalse());
    }

    @Test
    @DisplayName("Marks the defence form self=true for the responding defendant")
    void shouldResolveDefenceFormOwnershipViaDefendantResponse() {
        PartyEntity defendant = PartyEntity.builder().id(UUID.randomUUID()).build();
        PartyEntity claimant = PartyEntity.builder().id(UUID.randomUUID()).build();
        ClaimEntity claim = ClaimEntity.builder()
            .claimParties(List.of(
                ClaimPartyEntity.builder().party(claimant).role(PartyRole.CLAIMANT).build(),
                ClaimPartyEntity.builder().party(defendant).role(PartyRole.DEFENDANT).rank(1).build()))
            .build();
        PcsCaseEntity caseWithClaim = PcsCaseEntity.builder()
            .caseReference(1234567890123456L).claims(List.of(claim)).build();
        DocumentEntity defenceForm = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .type(DocumentType.DEFENDANT_RESPONSE)
            .defendantResponse(DefendantResponseEntity.builder().party(defendant).build())
            .build();

        underTest.sendAndRecord(caseWithClaim, defendant, LetterType.DEFENCE_PACK,
            List.of(defenceForm), PackSendRecorderTest::sentLetter);
        underTest.sendAndRecord(caseWithClaim, claimant, LetterType.DEFENCE_PACK,
            List.of(defenceForm), PackSendRecorderTest::sentLetter);

        verify(accessCodeActivityLogService)
            .recordPackSent(eq(caseWithClaim), eq(defendant), packDetailsCaptor.capture(), any());
        assertThat(packDetailsCaptor.getValue().documents()).singleElement().satisfies(ref -> {
            assertThat(ref.self()).isTrue();
            assertThat(ref.defendantNumber()).isEqualTo(1);
            assertThat(ref.type()).isEqualTo(DocumentType.DEFENDANT_RESPONSE);
        });

        verify(accessCodeActivityLogService)
            .recordPackSent(eq(caseWithClaim), eq(claimant), packDetailsCaptor.capture(), any());
        assertThat(packDetailsCaptor.getValue().documents()).singleElement().satisfies(ref -> {
            assertThat(ref.self()).isFalse();
            assertThat(ref.defendantNumber()).isEqualTo(1);
        });
    }

    @Test
    @DisplayName("Marks the counterclaim self=true when ownership is only on the counterclaim entity")
    void shouldResolveCounterClaimOwnershipViaCounterClaimEntity() {
        PartyEntity defendant = PartyEntity.builder().id(UUID.randomUUID()).build();
        PartyEntity claimant = PartyEntity.builder().id(UUID.randomUUID()).build();
        ClaimEntity claim = ClaimEntity.builder()
            .claimParties(List.of(
                ClaimPartyEntity.builder().party(claimant).role(PartyRole.CLAIMANT).build(),
                ClaimPartyEntity.builder().party(defendant).role(PartyRole.DEFENDANT).rank(1).build()))
            .build();
        PcsCaseEntity caseWithClaim = PcsCaseEntity.builder()
            .caseReference(1234567890123456L).claims(List.of(claim)).build();
        DocumentEntity counterClaimForm = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .type(DocumentType.COUNTERCLAIM)
            .counterClaim(CounterClaimEntity.builder().party(defendant).build())
            .build();

        underTest.sendAndRecord(caseWithClaim, defendant, LetterType.DEFENCE_PACK,
            List.of(counterClaimForm), PackSendRecorderTest::sentLetter);
        underTest.sendAndRecord(caseWithClaim, claimant, LetterType.DEFENCE_PACK,
            List.of(counterClaimForm), PackSendRecorderTest::sentLetter);

        verify(accessCodeActivityLogService)
            .recordPackSent(eq(caseWithClaim), eq(defendant), packDetailsCaptor.capture(), any());
        assertThat(packDetailsCaptor.getValue().documents()).singleElement().satisfies(ref -> {
            assertThat(ref.self()).isTrue();
            assertThat(ref.defendantNumber()).isEqualTo(1);
            assertThat(ref.type()).isEqualTo(DocumentType.COUNTERCLAIM);
        });

        verify(accessCodeActivityLogService)
            .recordPackSent(eq(caseWithClaim), eq(claimant), packDetailsCaptor.capture(), any());
        assertThat(packDetailsCaptor.getValue().documents()).singleElement().satisfies(ref -> {
            assertThat(ref.self()).isFalse();
            assertThat(ref.defendantNumber()).isEqualTo(1);
        });
    }

    private static SentLetter sentLetter() {
        return new SentLetter(UUID.randomUUID(), "Recipient", List.of());
    }
}
