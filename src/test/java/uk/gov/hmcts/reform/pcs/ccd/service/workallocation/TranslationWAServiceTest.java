package uk.gov.hmcts.reform.pcs.ccd.service.workallocation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.camunda.CamundaService;
import uk.gov.hmcts.reform.pcs.camunda.TaskType;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.DefendantResponseEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentNameService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TranslationWAServiceTest {

    private static final long CASE_REFERENCE = 1234567890123456L;

    @Mock
    private CamundaService camundaService;
    @Mock
    private TaskDescriptionService taskDescriptionService;
    @Mock
    private PartyService partyService;
    @Mock
    private DocumentNameService documentNameService;
    @Mock
    private FeatureToggleService featureToggleService;

    @Captor
    private ArgumentCaptor<List<DocumentEntity>> documentsCaptor;

    @InjectMocks
    private TranslationWAService underTest;

    @Test
    void shouldCreateTranslateDefendantSubmittedDocumentTask() {
        ClaimEntity mainClaim = ClaimEntity.builder().id(UUID.randomUUID()).build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .caseReference(CASE_REFERENCE)
            .claims(List.of(mainClaim))
            .build();
        PartyEntity party = PartyEntity.builder().id(UUID.randomUUID()).build();
        List<DocumentEntity> documents = List.of(DocumentEntity.builder().fileName("evidence.pdf").build());

        String expectedDescription = "Defendant 1 has uploaded the following documents: evidence.pdf";
        when(taskDescriptionService.createTranslateDefendantDocumentDescription(
            CASE_REFERENCE, mainClaim, party, documents))
            .thenReturn(expectedDescription);

        underTest.createTranslateDefendantSubmittedDocumentTask(pcsCaseEntity, party, documents);

        verify(camundaService).createTask(
            CASE_REFERENCE, TaskType.TRANSLATE_DEFENDANT_SUBMITTED_DOCUMENT, expectedDescription);
    }

    @Test
    void shouldNotCreateDefendantTaskWhenDocumentsEmpty() {
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().caseReference(CASE_REFERENCE).build();
        PartyEntity party = PartyEntity.builder().id(UUID.randomUUID()).build();

        underTest.createTranslateDefendantSubmittedDocumentTask(pcsCaseEntity, party, List.of());

        verifyNoInteractions(camundaService, taskDescriptionService);
    }

    @Test
    void shouldCreateTranslateClaimantSubmittedDocumentTask() {
        ClaimEntity mainClaim = ClaimEntity.builder().id(UUID.randomUUID()).build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .caseReference(CASE_REFERENCE)
            .claims(List.of(mainClaim))
            .build();
        PartyEntity party = PartyEntity.builder().id(UUID.randomUUID()).build();
        List<DocumentEntity> documents = List.of(DocumentEntity.builder().fileName("claim-form.pdf").build());

        String expectedDescription = "Claimant 1 has uploaded the following documents: claim-form.pdf";
        when(taskDescriptionService.createTranslateClaimantDocumentDescription(
            CASE_REFERENCE, mainClaim, party, documents))
            .thenReturn(expectedDescription);

        underTest.createTranslateClaimantSubmittedDocumentTask(pcsCaseEntity, party, documents);

        verify(camundaService).createTask(
            CASE_REFERENCE, TaskType.TRANSLATE_CLAIMANT_SUBMITTED_DOCUMENT, expectedDescription);
    }

    @Test
    void shouldLeaveUploadedTranslationsOutOfATranslationTask() {
        ClaimEntity mainClaim = ClaimEntity.builder().id(UUID.randomUUID()).build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .caseReference(CASE_REFERENCE)
            .claims(List.of(mainClaim))
            .build();
        PartyEntity party = PartyEntity.builder().id(UUID.randomUUID()).build();
        DocumentEntity evidence = DocumentEntity.builder().fileName("evidence.pdf").type(DocumentType.OTHER).build();
        DocumentEntity translation = DocumentEntity.builder()
            .fileName("evidence-cy.pdf").type(DocumentType.SUPPORTING_DOCUMENT_TRANSLATED).build();
        when(taskDescriptionService.createTranslateClaimantDocumentDescription(
            CASE_REFERENCE, mainClaim, party, List.of(evidence)))
            .thenReturn("description");

        underTest.createTranslateClaimantSubmittedDocumentTask(pcsCaseEntity, party, List.of(evidence, translation));

        verify(camundaService)
            .createTask(CASE_REFERENCE, TaskType.TRANSLATE_CLAIMANT_SUBMITTED_DOCUMENT, "description");
    }

    @Test
    void shouldNotCreateATaskWhenEveryDocumentIsAnUploadedTranslation() {
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().caseReference(CASE_REFERENCE).build();
        PartyEntity party = PartyEntity.builder().id(UUID.randomUUID()).build();
        List<DocumentEntity> translations = List.of(
            DocumentEntity.builder().fileName("ga-cy.pdf").type(DocumentType.GENERAL_APPLICATION_TRANSLATED).build());

        underTest.createTranslateDefendantSubmittedDocumentTask(pcsCaseEntity, party, translations);

        verifyNoInteractions(camundaService, taskDescriptionService);
    }

    @Test
    void shouldNotCreateClaimantTaskWhenDocumentsEmpty() {
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().caseReference(CASE_REFERENCE).build();
        PartyEntity party = PartyEntity.builder().id(UUID.randomUUID()).build();

        underTest.createTranslateClaimantSubmittedDocumentTask(pcsCaseEntity, party, List.of());

        verifyNoInteractions(camundaService, taskDescriptionService);
    }

    @Test
    void shouldNotCreateClaimantTaskForTheFlaggingClaimant() {
        ClaimEntity mainClaim = ClaimEntity.builder().id(UUID.randomUUID()).build();
        DocumentEntity claimDocument = DocumentEntity.builder()
            .fileName("claim-form.pdf")
            .claim(mainClaim)
            .build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .caseReference(CASE_REFERENCE)
            .claims(List.of(mainClaim))
            .documents(List.of(claimDocument))
            .build();
        PartyEntity flaggingClaimant = PartyEntity.builder().id(UUID.randomUUID()).pcsCase(pcsCaseEntity).build();
        pcsCaseEntity.setParties(new HashSet<>(List.of(flaggingClaimant)));

        underTest.triggerTranslationTasksForFlaggingParty(flaggingClaimant);

        verifyNoInteractions(camundaService, taskDescriptionService);
    }

    @Test
    void shouldCreateClaimantTaskForOtherNonCreatorClaimantWithTheirOwnDocuments() {
        ClaimEntity mainClaim = ClaimEntity.builder().id(UUID.randomUUID()).build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .caseReference(CASE_REFERENCE)
            .claims(List.of(mainClaim))
            .build();
        PartyEntity flaggingClaimant = PartyEntity.builder().id(UUID.randomUUID()).pcsCase(pcsCaseEntity).build();
        PartyEntity otherClaimant = PartyEntity.builder().id(UUID.randomUUID()).pcsCase(pcsCaseEntity).build();
        pcsCaseEntity.setParties(new HashSet<>(List.of(flaggingClaimant, otherClaimant)));

        DocumentEntity ownDocument = DocumentEntity.builder()
            .fileName("evidence.pdf")
            .party(otherClaimant)
            .build();
        pcsCaseEntity.setDocuments(List.of(ownDocument));

        when(partyService.getPartyRole(otherClaimant)).thenReturn(PartyRole.CLAIMANT);

        String expectedDescription = "Claimant 2 has uploaded the following documents: evidence.pdf";
        when(taskDescriptionService.createTranslateClaimantDocumentDescription(
            CASE_REFERENCE, mainClaim, otherClaimant, List.of(ownDocument)))
            .thenReturn(expectedDescription);

        underTest.triggerTranslationTasksForFlaggingParty(flaggingClaimant);

        verify(camundaService, times(1)).createTask(
            CASE_REFERENCE, TaskType.TRANSLATE_CLAIMANT_SUBMITTED_DOCUMENT, expectedDescription);
    }

    @Test
    void shouldNotCreateClaimantTaskWhenOtherClaimantsHaveNoDocuments() {
        ClaimEntity mainClaim = ClaimEntity.builder().id(UUID.randomUUID()).build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .caseReference(CASE_REFERENCE)
            .claims(List.of(mainClaim))
            .build();
        PartyEntity flaggingParty = PartyEntity.builder().id(UUID.randomUUID()).pcsCase(pcsCaseEntity).build();
        PartyEntity otherClaimant = PartyEntity.builder().id(UUID.randomUUID()).pcsCase(pcsCaseEntity).build();
        pcsCaseEntity.setParties(new HashSet<>(List.of(flaggingParty, otherClaimant)));

        when(partyService.getPartyRole(otherClaimant)).thenReturn(PartyRole.CLAIMANT);

        underTest.triggerTranslationTasksForFlaggingParty(flaggingParty);

        verifyNoInteractions(camundaService, taskDescriptionService);
    }

    @Test
    void shouldIncludeGeneratedClaimFormFirst() {
        ClaimEntity mainClaim = ClaimEntity.builder().id(UUID.randomUUID()).build();
        DocumentEntity uploadedDocument = DocumentEntity.builder()
            .fileName("uploaded.pdf")
            .claim(mainClaim)
            .build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .caseReference(CASE_REFERENCE)
            .claims(List.of(mainClaim))
            .documents(List.of(uploadedDocument))
            .build();
        PartyEntity flaggingParty = PartyEntity.builder().id(UUID.randomUUID()).pcsCase(pcsCaseEntity).build();
        PartyEntity otherClaimant = PartyEntity.builder().id(UUID.randomUUID()).pcsCase(pcsCaseEntity)
            .claimCreator(true).build();
        pcsCaseEntity.setParties(new HashSet<>(List.of(flaggingParty, otherClaimant)));

        when(partyService.getPartyRole(otherClaimant)).thenReturn(PartyRole.CLAIMANT);

        String expectedDescription = "Claimant 1 has uploaded the following documents";
        when(taskDescriptionService.createTranslateClaimantDocumentDescription(
            eq(CASE_REFERENCE), eq(mainClaim), eq(otherClaimant), any()))
            .thenReturn(expectedDescription);

        underTest.triggerTranslationTasksForFlaggingParty(flaggingParty);

        verify(taskDescriptionService).createTranslateClaimantDocumentDescription(
            eq(CASE_REFERENCE), eq(mainClaim), eq(otherClaimant), documentsCaptor.capture());
        assertThat(documentsCaptor.getValue())
            .extracting(DocumentEntity::getFileName)
            .containsExactly("Claim - Claimant 1.pdf", "uploaded.pdf");

        verify(camundaService).createTask(
            CASE_REFERENCE, TaskType.TRANSLATE_CLAIMANT_SUBMITTED_DOCUMENT, expectedDescription);
    }

    @Test
    void shouldCreateDefendantTranslationTasksForOtherPartiesWhenPartyFlagTriggersTranslation() {
        UUID flaggingPartyId = UUID.randomUUID();
        UUID otherDefendant1Id = UUID.randomUUID();
        UUID otherDefendant2Id = UUID.randomUUID();
        UUID claimantId = UUID.randomUUID();

        ClaimEntity mainClaim = ClaimEntity.builder().id(UUID.randomUUID()).build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .caseReference(CASE_REFERENCE)
            .claims(List.of(mainClaim))
            .build();

        PartyEntity flaggingParty = PartyEntity.builder().id(flaggingPartyId).pcsCase(pcsCaseEntity).build();
        PartyEntity otherDefendant1 = PartyEntity.builder().id(otherDefendant1Id).pcsCase(pcsCaseEntity).build();
        PartyEntity otherDefendant2 = PartyEntity.builder().id(otherDefendant2Id).pcsCase(pcsCaseEntity).build();
        PartyEntity claimant = PartyEntity.builder().id(claimantId).pcsCase(pcsCaseEntity).build();
        pcsCaseEntity.setParties(new HashSet<>(
            List.of(flaggingParty, otherDefendant1, otherDefendant2, claimant)));

        DefendantResponseEntity otherDefendant1Response = DefendantResponseEntity.builder()
            .party(otherDefendant1)
            .build();
        DocumentEntity otherDefendant1Document = DocumentEntity.builder()
            .fileName("defendant1-response.pdf")
            .party(otherDefendant1)
            .defendantResponse(otherDefendant1Response)
            .build();

        GenAppEntity otherDefendant1GenApp = GenAppEntity.builder()
            .party(otherDefendant1)
            .build();
        DocumentEntity otherDefendant1GenAppDocument = DocumentEntity.builder()
            .fileName("defendant1-genapp.pdf")
            .generalApplication(otherDefendant1GenApp)
            .build();

        CounterClaimEntity otherDefendant2CounterClaim = CounterClaimEntity.builder()
            .party(otherDefendant2)
            .status(CounterClaimState.COUNTER_CLAIM_ISSUED)
            .build();
        DocumentEntity otherDefendant2Document = DocumentEntity.builder()
            .fileName("defendant2-counterclaim.pdf")
            .party(otherDefendant2)
            .counterClaim(otherDefendant2CounterClaim)
            .build();

        DocumentEntity claimantDocument = DocumentEntity.builder()
            .fileName("claimant-document.pdf")
            .party(claimant)
            .build();

        pcsCaseEntity.setDocuments(
            List.of(otherDefendant1Document, otherDefendant1GenAppDocument, otherDefendant2Document,
                claimantDocument));

        when(partyService.getPartyRole(otherDefendant1)).thenReturn(PartyRole.DEFENDANT);
        when(partyService.getPartyRole(otherDefendant2)).thenReturn(PartyRole.DEFENDANT);
        when(partyService.getPartyRole(claimant)).thenReturn(PartyRole.CLAIMANT);

        String expectedDefendant1Description = "Defendant 1 has uploaded the following documents";
        when(taskDescriptionService.createTranslateDefendantDocumentDescription(
            CASE_REFERENCE, mainClaim, otherDefendant1,
            List.of(otherDefendant1Document, otherDefendant1GenAppDocument)))
            .thenReturn(expectedDefendant1Description);

        String expectedDefendant2Description = "Defendant 2 has uploaded the following documents";
        when(taskDescriptionService.createTranslateDefendantDocumentDescription(
            CASE_REFERENCE, mainClaim, otherDefendant2, List.of(otherDefendant2Document)))
            .thenReturn(expectedDefendant2Description);

        underTest.triggerTranslationTasksForFlaggingParty(flaggingParty);

        verify(camundaService).createTask(
            CASE_REFERENCE, TaskType.TRANSLATE_DEFENDANT_SUBMITTED_DOCUMENT, expectedDefendant1Description);
        verify(camundaService).createTask(
            CASE_REFERENCE, TaskType.TRANSLATE_DEFENDANT_SUBMITTED_DOCUMENT, expectedDefendant2Description);
    }

    @Test
    void shouldExcludeAccessCodeAndCounterclaimFormDocumentsFromDefendantTranslationTask() {
        UUID flaggingPartyId = UUID.randomUUID();
        UUID otherDefendantId = UUID.randomUUID();

        ClaimEntity mainClaim = ClaimEntity.builder().id(UUID.randomUUID()).build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .caseReference(CASE_REFERENCE)
            .claims(List.of(mainClaim))
            .build();

        PartyEntity flaggingParty = PartyEntity.builder().id(flaggingPartyId).pcsCase(pcsCaseEntity).build();
        PartyEntity otherDefendant = PartyEntity.builder().id(otherDefendantId).pcsCase(pcsCaseEntity).build();
        pcsCaseEntity.setParties(new HashSet<>(List.of(flaggingParty, otherDefendant)));

        DocumentEntity accessCodeDocument = DocumentEntity.builder()
            .fileName("access-code.pdf")
            .party(otherDefendant)
            .type(DocumentType.DEFENDANT_ACCESS_CODE)
            .build();
        DocumentEntity counterClaimFormDocument = DocumentEntity.builder()
            .fileName("counterclaim-form.pdf")
            .party(otherDefendant)
            .type(DocumentType.COUNTERCLAIM)
            .build();
        DocumentEntity evidenceDocument = DocumentEntity.builder()
            .fileName("evidence.pdf")
            .party(otherDefendant)
            .build();
        pcsCaseEntity.setDocuments(List.of(accessCodeDocument, counterClaimFormDocument, evidenceDocument));

        when(partyService.getPartyRole(otherDefendant)).thenReturn(PartyRole.DEFENDANT);

        String expectedDescription = "Defendant 1 has uploaded the following documents";
        when(taskDescriptionService.createTranslateDefendantDocumentDescription(
            CASE_REFERENCE, mainClaim, otherDefendant, List.of(evidenceDocument)))
            .thenReturn(expectedDescription);

        underTest.triggerTranslationTasksForFlaggingParty(flaggingParty);

        verify(camundaService).createTask(
            CASE_REFERENCE, TaskType.TRANSLATE_DEFENDANT_SUBMITTED_DOCUMENT, expectedDescription);
    }

    @Test
    void shouldIncludeGeneratedGenAppDocumentFirstInDefendantTranslationTask() {
        UUID flaggingPartyId = UUID.randomUUID();
        UUID otherDefendantId = UUID.randomUUID();

        ClaimEntity mainClaim = ClaimEntity.builder().id(UUID.randomUUID()).build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .caseReference(CASE_REFERENCE)
            .claims(List.of(mainClaim))
            .build();

        PartyEntity flaggingParty = PartyEntity.builder().id(flaggingPartyId).pcsCase(pcsCaseEntity).build();
        PartyEntity otherDefendant = PartyEntity.builder().id(otherDefendantId).pcsCase(pcsCaseEntity).build();
        pcsCaseEntity.setParties(new HashSet<>(List.of(flaggingParty, otherDefendant)));

        GenAppEntity otherDefendantGenApp = GenAppEntity.builder()
            .party(otherDefendant)
            .build();
        DocumentEntity genAppSubmissionDocument = DocumentEntity.builder()
            .fileName("genapp-form.pdf")
            .generalApplication(otherDefendantGenApp)
            .build();
        otherDefendantGenApp.setSubmissionDocument(genAppSubmissionDocument);
        pcsCaseEntity.setGenApps(new HashSet<>(List.of(otherDefendantGenApp)));

        DocumentEntity evidenceDocument = DocumentEntity.builder()
            .fileName("evidence.pdf")
            .party(otherDefendant)
            .build();
        pcsCaseEntity.setDocuments(List.of(genAppSubmissionDocument, evidenceDocument));

        when(partyService.getPartyRole(otherDefendant)).thenReturn(PartyRole.DEFENDANT);
        when(documentNameService.expectedGenAppFilename(otherDefendantGenApp, mainClaim))
            .thenReturn("General Application GA1 - Defendant 1");

        String expectedDescription = "Defendant 1 has uploaded the following documents";
        when(taskDescriptionService.createTranslateDefendantDocumentDescription(
            eq(CASE_REFERENCE), eq(mainClaim), eq(otherDefendant), any()))
            .thenReturn(expectedDescription);

        underTest.triggerTranslationTasksForFlaggingParty(flaggingParty);

        verify(taskDescriptionService).createTranslateDefendantDocumentDescription(
            eq(CASE_REFERENCE), eq(mainClaim), eq(otherDefendant), documentsCaptor.capture());
        assertThat(documentsCaptor.getValue())
            .extracting(DocumentEntity::getFileName)
            .containsExactly("General Application GA1 - Defendant 1.pdf", "evidence.pdf");

        verify(camundaService).createTask(
            CASE_REFERENCE, TaskType.TRANSLATE_DEFENDANT_SUBMITTED_DOCUMENT, expectedDescription);
    }

    @Test
    void shouldIncludeAllGeneratedGenAppDocumentsWhenPartyHasMultipleGenApps() {
        UUID flaggingPartyId = UUID.randomUUID();
        UUID otherDefendantId = UUID.randomUUID();

        ClaimEntity mainClaim = ClaimEntity.builder().id(UUID.randomUUID()).build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .caseReference(CASE_REFERENCE)
            .claims(List.of(mainClaim))
            .build();

        PartyEntity flaggingParty = PartyEntity.builder().id(flaggingPartyId).pcsCase(pcsCaseEntity).build();
        PartyEntity otherDefendant = PartyEntity.builder().id(otherDefendantId).pcsCase(pcsCaseEntity).build();
        pcsCaseEntity.setParties(new HashSet<>(List.of(flaggingParty, otherDefendant)));

        GenAppEntity firstGenApp = GenAppEntity.builder().party(otherDefendant).build();
        GenAppEntity secondGenApp = GenAppEntity.builder().party(otherDefendant).build();
        pcsCaseEntity.setGenApps(new HashSet<>(List.of(firstGenApp, secondGenApp)));

        when(partyService.getPartyRole(otherDefendant)).thenReturn(PartyRole.DEFENDANT);
        when(documentNameService.expectedGenAppFilename(firstGenApp, mainClaim))
            .thenReturn("General Application GA1 - Defendant 1");
        when(documentNameService.expectedGenAppFilename(secondGenApp, mainClaim))
            .thenReturn("General Application GA2 - Defendant 1");

        String expectedDescription = "Defendant 1 has uploaded the following documents";
        when(taskDescriptionService.createTranslateDefendantDocumentDescription(
            eq(CASE_REFERENCE), eq(mainClaim), eq(otherDefendant), any()))
            .thenReturn(expectedDescription);

        underTest.triggerTranslationTasksForFlaggingParty(flaggingParty);

        verify(taskDescriptionService).createTranslateDefendantDocumentDescription(
            eq(CASE_REFERENCE), eq(mainClaim), eq(otherDefendant), documentsCaptor.capture());
        assertThat(documentsCaptor.getValue())
            .extracting(DocumentEntity::getFileName)
            .containsExactlyInAnyOrder(
                "General Application GA1 - Defendant 1.pdf", "General Application GA2 - Defendant 1.pdf");

        verify(camundaService).createTask(
            CASE_REFERENCE, TaskType.TRANSLATE_DEFENDANT_SUBMITTED_DOCUMENT, expectedDescription);
    }

    @Test
    void shouldIncludeGeneratedDefenceAndCounterClaimFormsFirstInDefendantTranslationTask() {
        UUID flaggingPartyId = UUID.randomUUID();
        UUID otherDefendantId = UUID.randomUUID();

        ClaimEntity mainClaim = ClaimEntity.builder().id(UUID.randomUUID()).build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .caseReference(CASE_REFERENCE)
            .claims(List.of(mainClaim))
            .build();

        PartyEntity flaggingParty = PartyEntity.builder().id(flaggingPartyId).pcsCase(pcsCaseEntity).build();
        PartyEntity otherDefendant = PartyEntity.builder().id(otherDefendantId).pcsCase(pcsCaseEntity).build();
        pcsCaseEntity.setParties(new HashSet<>(List.of(flaggingParty, otherDefendant)));

        DefendantResponseEntity otherDefendantResponse = DefendantResponseEntity.builder()
            .party(otherDefendant)
            .claim(mainClaim)
            .build();
        pcsCaseEntity.setDefendantResponses(List.of(otherDefendantResponse));

        CounterClaimEntity otherDefendantCounterClaim = CounterClaimEntity.builder()
            .party(otherDefendant)
            .pcsCase(pcsCaseEntity)
            .build();
        pcsCaseEntity.setCounterClaims(List.of(otherDefendantCounterClaim));

        DocumentEntity counterClaimFormDocument = DocumentEntity.builder()
            .fileName("counterclaim-form-generated.pdf")
            .type(DocumentType.COUNTERCLAIM)
            .counterClaim(otherDefendantCounterClaim)
            .build();
        DocumentEntity evidenceDocument = DocumentEntity.builder()
            .fileName("evidence.pdf")
            .party(otherDefendant)
            .build();
        pcsCaseEntity.setDocuments(List.of(counterClaimFormDocument, evidenceDocument));

        when(partyService.getPartyRole(otherDefendant)).thenReturn(PartyRole.DEFENDANT);

        String expectedDescription = "Defendant 1 has uploaded the following documents";
        when(taskDescriptionService.createTranslateDefendantDocumentDescription(
            eq(CASE_REFERENCE), eq(mainClaim), eq(otherDefendant), any()))
            .thenReturn(expectedDescription);

        underTest.triggerTranslationTasksForFlaggingParty(flaggingParty);

        verify(taskDescriptionService).createTranslateDefendantDocumentDescription(
            eq(CASE_REFERENCE), eq(mainClaim), eq(otherDefendant), documentsCaptor.capture());
        assertThat(documentsCaptor.getValue())
            .extracting(DocumentEntity::getFileName)
            .containsExactly("Defence - Defendant 1.pdf", "Counterclaim - Defendant 1.pdf", "evidence.pdf");

        verify(camundaService).createTask(
            CASE_REFERENCE, TaskType.TRANSLATE_DEFENDANT_SUBMITTED_DOCUMENT, expectedDescription);
    }

    @Test
    void shouldNotCreateDefendantTaskWhenPartyFlagTriggersButNoDocumentsExist() {
        UUID flaggingPartyId = UUID.randomUUID();
        UUID otherDefendantId = UUID.randomUUID();

        ClaimEntity mainClaim = ClaimEntity.builder().id(UUID.randomUUID()).build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .caseReference(CASE_REFERENCE)
            .claims(List.of(mainClaim))
            .build();

        PartyEntity flaggingParty = PartyEntity.builder().id(flaggingPartyId).pcsCase(pcsCaseEntity).build();
        PartyEntity otherDefendant = PartyEntity.builder().id(otherDefendantId).pcsCase(pcsCaseEntity).build();
        pcsCaseEntity.setParties(new HashSet<>(List.of(flaggingParty, otherDefendant)));

        when(partyService.getPartyRole(otherDefendant)).thenReturn(PartyRole.DEFENDANT);

        underTest.triggerTranslationTasksForFlaggingParty(flaggingParty);

        verifyNoInteractions(camundaService, taskDescriptionService);
    }

    @Test
    void shouldResolveDocumentOwnershipFromPartyOverLinkedCounterClaimOrGenApp() {
        UUID flaggingDefendantId = UUID.randomUUID();
        UUID otherDefendantId = UUID.randomUUID();
        UUID otherClaimantId = UUID.randomUUID();

        ClaimEntity mainClaim = ClaimEntity.builder().id(UUID.randomUUID()).build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .caseReference(CASE_REFERENCE)
            .claims(List.of(mainClaim))
            .build();

        PartyEntity flaggingDefendant = PartyEntity.builder().id(flaggingDefendantId).pcsCase(pcsCaseEntity).build();
        PartyEntity otherDefendant = PartyEntity.builder().id(otherDefendantId).pcsCase(pcsCaseEntity).build();
        PartyEntity otherClaimant = PartyEntity.builder().id(otherClaimantId).pcsCase(pcsCaseEntity).build();
        pcsCaseEntity.setParties(new HashSet<>(List.of(flaggingDefendant, otherDefendant, otherClaimant)));

        CounterClaimEntity otherDefendantCounterClaim = CounterClaimEntity.builder()
            .party(otherDefendant)
            .build();
        GenAppEntity otherDefendantGenApp = GenAppEntity.builder()
            .party(otherDefendant)
            .build();

        DocumentEntity counterClaimLinkedDocument = DocumentEntity.builder()
            .fileName("counterclaim-evidence.pdf")
            .party(otherClaimant)
            .counterClaim(otherDefendantCounterClaim)
            .build();
        DocumentEntity genAppLinkedDocument = DocumentEntity.builder()
            .fileName("genapp-evidence.pdf")
            .party(otherClaimant)
            .generalApplication(otherDefendantGenApp)
            .build();
        pcsCaseEntity.setDocuments(List.of(counterClaimLinkedDocument, genAppLinkedDocument));

        when(partyService.getPartyRole(otherDefendant)).thenReturn(PartyRole.DEFENDANT);
        when(partyService.getPartyRole(otherClaimant)).thenReturn(PartyRole.CLAIMANT);

        String expectedClaimantDescription = "Claimant 2 has uploaded the following documents";
        when(taskDescriptionService.createTranslateClaimantDocumentDescription(
            eq(CASE_REFERENCE), eq(mainClaim), eq(otherClaimant), any()))
            .thenReturn(expectedClaimantDescription);

        underTest.triggerTranslationTasksForFlaggingParty(flaggingDefendant);

        verify(taskDescriptionService).createTranslateClaimantDocumentDescription(
            eq(CASE_REFERENCE), eq(mainClaim), eq(otherClaimant), documentsCaptor.capture());
        assertThat(documentsCaptor.getValue())
            .extracting(DocumentEntity::getFileName)
            .containsExactlyInAnyOrder("counterclaim-evidence.pdf", "genapp-evidence.pdf");

        verify(camundaService, never()).createTask(
            eq(CASE_REFERENCE), eq(TaskType.TRANSLATE_DEFENDANT_SUBMITTED_DOCUMENT), any(String.class));
    }

    @ParameterizedTest
    @EnumSource(value = LanguageUsed.class, names = {"WELSH", "ENGLISH_AND_WELSH"})
    void shouldRequireTranslationForWelshLanguages(LanguageUsed languageUsed) {
        assertThat(underTest.isTranslationRequired(languageUsed)).isTrue();
    }

    @Test
    void shouldNotRequireTranslationForOtherLanguages() {
        assertThat(underTest.isTranslationRequired(LanguageUsed.ENGLISH)).isFalse();
    }

    @Test
    void shouldNotRequireTranslationWhenLanguageIsNull() {
        assertThat(underTest.isTranslationRequired(null)).isFalse();
    }
}
