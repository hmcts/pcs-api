package uk.gov.hmcts.reform.pcs.ccd.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ClaimActivityStatus;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ClaimActivityType;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.FailureReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.GenerationDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimActivityLogEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimActivityLogRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.DocumentRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.LetterRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.PostedEvidence;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.SentLetter;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccessCodeActivityLogServiceTest {

    @Mock
    private ClaimActivityLogRepository claimActivityLogRepository;
    @Mock
    private LetterRepository letterRepository;
    @Mock
    private DocumentRepository documentRepository;

    private AccessCodeActivityLogService underTest;

    @Captor
    private ArgumentCaptor<ClaimActivityLogEntity> captor;

    @BeforeEach
    void setUp() {
        underTest = new AccessCodeActivityLogService(claimActivityLogRepository, letterRepository,
                                                     documentRepository,
                                                     new com.fasterxml.jackson.databind.ObjectMapper());
    }

    @Test
    void shouldLogSuccessForParty() {
        PcsCaseEntity pcsCase = PcsCaseEntity.builder().id(UUID.randomUUID()).build();
        PartyEntity party = PartyEntity.builder().id(UUID.randomUUID()).build();

        underTest.logSuccess(pcsCase, party, ClaimActivityType.DOCUMENTS_CREATED);

        verify(claimActivityLogRepository).save(captor.capture());
        ClaimActivityLogEntity saved = captor.getValue();
        assertThat(saved.getPcsCase()).isEqualTo(pcsCase);
        assertThat(saved.getParty()).isEqualTo(party);
        assertThat(saved.getActivityType()).isEqualTo(ClaimActivityType.DOCUMENTS_CREATED);
        assertThat(saved.getStatus()).isEqualTo(ClaimActivityStatus.SUCCESS);
    }

    @Test
    void shouldLogFailureForParty() {
        PcsCaseEntity pcsCase = PcsCaseEntity.builder().id(UUID.randomUUID()).build();
        PartyEntity party = PartyEntity.builder().id(UUID.randomUUID()).build();

        underTest.logFailure(pcsCase, party, ClaimActivityType.DOCUMENTS_CREATED);

        verify(claimActivityLogRepository).save(captor.capture());
        ClaimActivityLogEntity saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo(ClaimActivityStatus.FAILURE);
        assertThat(saved.getActivityType()).isEqualTo(ClaimActivityType.DOCUMENTS_CREATED);
    }

    @Test
    void shouldKeepThePostedEvidenceAsADocumentOnTheCaseAndLinkThemToTheLetter() {
        PcsCaseEntity pcsCase = PcsCaseEntity.builder().id(UUID.randomUUID()).build();
        PartyEntity party = PartyEntity.builder().id(UUID.randomUUID()).build();
        UUID letterId = UUID.randomUUID();
        UUID storedId = UUID.randomUUID();
        PostedEvidence evidence = new PostedEvidence(storedId, "http://dm-store/documents/" + storedId,
            "http://dm-store/documents/" + storedId + "/binary", "CPD-01-IN1-evidence.pdf", 1234L);
        when(claimActivityLogRepository.save(any())).thenAnswer(call -> {
            ClaimActivityLogEntity activity = call.getArgument(0);
            activity.setId(7);
            return activity;
        });
        UUID documentRowId = UUID.randomUUID();
        when(documentRepository.save(any())).thenAnswer(call -> {
            DocumentEntity document = call.getArgument(0);
            document.setId(documentRowId);
            return document;
        });

        underTest.recordPackSent(pcsCase, party, null,
            new SentLetter(letterId, "Jane Doe", List.of("1 High Street"), List.of(), evidence));

        ArgumentCaptor<DocumentEntity> kept = ArgumentCaptor.forClass(DocumentEntity.class);
        verify(documentRepository).save(kept.capture());
        assertThat(kept.getValue()).satisfies(document -> {
            assertThat(document.getType()).isEqualTo(DocumentType.POSTED_EVIDENCE);
            assertThat(document.getCategoryId()).isEqualTo("correspondence");
            assertThat(document.getPcsCase()).isEqualTo(pcsCase);
            assertThat(document.getParty()).isEqualTo(party);
            assertThat(document.getDocumentId()).isEqualTo(storedId);
            assertThat(document.getUrl()).isEqualTo(evidence.url());
            assertThat(document.getSize()).isEqualTo(1234L);
        });
        verify(letterRepository).createIfAbsent(eq(letterId), eq(7), eq("Jane Doe"), any());
        verify(letterRepository).keepPostedEvidence(letterId, documentRowId);
    }

    @Test
    void shouldNotKeepEvidenceAgainForALetterSendLetterAlreadyAccepted() {
        PcsCaseEntity pcsCase = PcsCaseEntity.builder().id(UUID.randomUUID()).build();
        PartyEntity party = PartyEntity.builder().id(UUID.randomUUID()).build();
        UUID letterId = UUID.randomUUID();
        when(claimActivityLogRepository.save(any())).thenAnswer(call -> call.getArgument(0));
        when(letterRepository.existsById(letterId)).thenReturn(true);
        PostedEvidence evidence = new PostedEvidence(UUID.randomUUID(), "url", "binary", "evidence.pdf", 1L);

        underTest.recordPackSent(pcsCase, party, null,
            new SentLetter(letterId, "Jane Doe", List.of("1 High Street"), List.of(), evidence));

        verifyNoInteractions(documentRepository);
        verify(letterRepository).createIfAbsent(eq(letterId), any(), eq("Jane Doe"), any());
        verify(letterRepository, never()).keepPostedEvidence(any(), any());
    }

    @Test
    void shouldStillPersistRowWhenDetailsSerialisationFails() throws Exception {
        ObjectMapper failingMapper = mock(ObjectMapper.class);
        when(failingMapper.writeValueAsString(any())).thenThrow(new JsonProcessingException("boom") { });
        AccessCodeActivityLogService service =
            new AccessCodeActivityLogService(claimActivityLogRepository, letterRepository, documentRepository,
                failingMapper);
        PcsCaseEntity pcsCase = PcsCaseEntity.builder().id(UUID.randomUUID()).build();
        PartyEntity party = PartyEntity.builder().id(UUID.randomUUID()).build();

        service.logFailure(pcsCase, party, ClaimActivityType.DOCUMENTS_CREATED,
            new GenerationDetails(DocumentType.CLAIM, FailureReason.UNKNOWN, true, "RuntimeException: boom"));

        verify(claimActivityLogRepository).save(captor.capture());
        assertThat(captor.getValue().getDetails()).isNull();
    }
}
