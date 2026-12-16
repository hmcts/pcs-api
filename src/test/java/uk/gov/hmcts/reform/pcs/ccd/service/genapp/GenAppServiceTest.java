package uk.gov.hmcts.reform.pcs.ccd.service.genapp;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalDocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.UploadedDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.EnterGenAppRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.EnterGenAppType;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.CitizenGenAppRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppState;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppType;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.XuiGenAppRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.AgreementDefendantLegalRep;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.AgreementClaimantLegalRep;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.StatementOfTruthEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.genapp.GenAppWaTaskService;
import uk.gov.hmcts.reform.pcs.ccd.repository.DocumentRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.GenAppRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.ImmediateSystemEventExecutor;
import uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimActivityLogService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentIdExtractor;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentNameService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentTypeMapper;
import uk.gov.hmcts.reform.pcs.exception.GenAppException;
import uk.gov.hmcts.reform.pcs.exception.GenAppNotFoundException;
import uk.gov.hmcts.reform.pcs.notify.service.NotificationService;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;
import static org.junit.jupiter.params.provider.EnumSource.Mode.EXCLUDE;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isA;
import static org.mockito.Mock.Strictness.LENIENT;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppState.GEN_APP_ISSUED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppState.PENDING_GEN_APP_ISSUED;

@ExtendWith(MockitoExtension.class)
class GenAppServiceTest {

    private static final TransactionTemplate NO_TRANSACTION = new TransactionTemplate() {
        @Override
        public <T> T execute(TransactionCallback<T> action) {
            return action.doInTransaction(null);
        }
    };

    private static final LocalDateTime TEST_UTC_DATE_TIME = LocalDate.of(2025, 8, 27)
        .atTime(12, 51, 19);

    @Mock
    private GenAppRepository genAppRepository;
    @Mock
    private DocumentNameService documentNameService;
    @Mock
    private DocumentTypeMapper documentTypeMapper;
    @Mock(strictness = LENIENT)
    private DocumentRepository documentRepository;
    @Mock
    private ClaimActivityLogService claimActivityLogService;
    @Mock
    private DocumentIdExtractor documentIdExtractor;
    @Mock
    private GenAppDocumentGenerator genAppDocumentGenerator;
    @Mock
    private DocumentImportService documentImportService;
    @Mock
    private NotificationService notificationService;
    @Mock
    private GenAppWaTaskService genAppWaTaskService;
    @Mock(strictness = LENIENT)
    private Clock utcClock;
    @Mock(strictness = LENIENT)
    private PcsCaseEntity pcsCaseEntity;
    @Mock
    private ClaimEntity mainClaim;
    @Mock
    private PartyEntity applicantParty;
    @Captor
    private ArgumentCaptor<GenAppEntity> genAppEntityCaptor;
    @Captor
    private ArgumentCaptor<DocumentEntity> documentEntityCaptor;
    @Captor
    private ArgumentCaptor<List<DocumentEntity>> documentEntityListCaptor;

    private GenAppService underTest;

    @BeforeEach
    void setUp() {
        stubUtcClock(TEST_UTC_DATE_TIME);
        when(pcsCaseEntity.getClaims()).thenReturn(List.of(mainClaim));

        underTest = new GenAppService(genAppRepository, documentNameService, documentTypeMapper,
                                      documentRepository, claimActivityLogService, documentIdExtractor,
                                      genAppDocumentGenerator,
                                      notificationService, genAppWaTaskService,
                                      new ImmediateSystemEventExecutor(), NO_TRANSACTION,
                                      documentImportService, utcClock
        );
    }

    @Nested
    @DisplayName("Create GenAppEntity from XUI/CUI GenAppRequest")
    class CreateFromGenAppRequestTests {
        @Test
        void shouldReturnSavedEntity() {
            // Given
            CitizenGenAppRequest genAppRequest = CitizenGenAppRequest.builder()
                .sotAccepted(VerticalYesNo.YES)
                .applicationType(GenAppType.SOMETHING_ELSE)
                .build();

            GenAppEntity savedGenAppEntity = mock(GenAppEntity.class);
            when(genAppRepository.save(isA(GenAppEntity.class))).thenReturn(savedGenAppEntity);

            // When
            GenAppEntity returnedGenAppEntity = underTest.createGenAppEntity(
                genAppRequest,
                pcsCaseEntity,
                applicantParty,
                PENDING_GEN_APP_ISSUED
            );

            // Then
            verify(genAppRepository).save(any(GenAppEntity.class));
            assertThat(returnedGenAppEntity).isSameAs(savedGenAppEntity);
        }

        @Test
        void shouldAddSavedEntityToPcsCaseEntity() {
            // Given
            GenAppType genAppType = GenAppType.SOMETHING_ELSE;
            CitizenGenAppRequest genAppRequest = CitizenGenAppRequest.builder()
                .sotAccepted(VerticalYesNo.YES)
                .applicationType(genAppType)
                .build();

            GenAppEntity savedGenAppEntity = mock(GenAppEntity.class);
            when(genAppRepository.save(isA(GenAppEntity.class))).thenReturn(savedGenAppEntity);

            // When
            underTest.createGenAppEntity(genAppRequest, pcsCaseEntity, applicantParty, PENDING_GEN_APP_ISSUED);

            // Then
            verify(pcsCaseEntity).addGenApp(genAppEntityCaptor.capture());
            assertThat(genAppEntityCaptor.getValue().getType()).isEqualTo(genAppType);
        }

        @ParameterizedTest
        @EnumSource(value = GenAppType.class)
        void shouldSetGeneralApplicationType(GenAppType genAppType) {
            // Given
            CitizenGenAppRequest genAppRequest = CitizenGenAppRequest.builder()
                .sotAccepted(VerticalYesNo.YES)
                .applicationType(genAppType)
                .build();

            // When
            underTest.createGenAppEntity(genAppRequest, pcsCaseEntity, applicantParty, PENDING_GEN_APP_ISSUED);

            // Then
            verify(genAppRepository).save(genAppEntityCaptor.capture());
            assertThat(genAppEntityCaptor.getValue().getType()).isEqualTo(genAppType);
        }

        @ParameterizedTest
        @EnumSource(GenAppState.class)
        void shouldSetInitialState(GenAppState initialState) {
            // Given
            CitizenGenAppRequest genAppRequest = CitizenGenAppRequest.builder()
                .sotAccepted(VerticalYesNo.YES)
                .build();

            // When
            underTest.createGenAppEntity(genAppRequest, pcsCaseEntity, applicantParty, initialState);

            // Then
            verify(genAppRepository).save(genAppEntityCaptor.capture());
            assertThat(genAppEntityCaptor.getValue().getState()).isEqualTo(initialState);
        }

        @Test
        void shouldSetApplicantParty() {
            // Given
            CitizenGenAppRequest genAppRequest = CitizenGenAppRequest.builder()
                .sotAccepted(VerticalYesNo.YES)
                .applicationType(GenAppType.ADJOURN)
                .build();

            // When
            underTest.createGenAppEntity(genAppRequest, pcsCaseEntity, applicantParty, PENDING_GEN_APP_ISSUED);

            // Then
            verify(genAppRepository).save(genAppEntityCaptor.capture());
            assertThat(genAppEntityCaptor.getValue().getParty()).isEqualTo(applicantParty);
        }

        @ParameterizedTest
        @EnumSource(VerticalYesNo.class)
        void shouldSetWithin14DaysFlag(VerticalYesNo within14Days) {
            // Given
            CitizenGenAppRequest genAppRequest = CitizenGenAppRequest.builder()
                .sotAccepted(VerticalYesNo.YES)
                .within14Days(within14Days)
                .build();

            // When
            underTest.createGenAppEntity(genAppRequest, pcsCaseEntity, applicantParty, PENDING_GEN_APP_ISSUED);

            // Then
            verify(genAppRepository).save(genAppEntityCaptor.capture());
            assertThat(genAppEntityCaptor.getValue().getWithin14Days()).isEqualTo(within14Days);
        }

        @Test
        void shouldSetHwfDetails() {
            // Given
            String expectedHwfReference = "hwf-1234";
            CitizenGenAppRequest genAppRequest = CitizenGenAppRequest.builder()
                .sotAccepted(VerticalYesNo.YES)
                .needHwf(VerticalYesNo.YES)
                .appliedForHwf(VerticalYesNo.YES)
                .hwfReference(expectedHwfReference)
                .build();

            // When
            underTest.createGenAppEntity(genAppRequest, pcsCaseEntity, applicantParty, PENDING_GEN_APP_ISSUED);

            // Then
            GenAppEntity genAppEntity = getSavedGenAppEntity();

            assertThat(genAppEntity.getNeedHwf()).isEqualTo(VerticalYesNo.YES);
            assertThat(genAppEntity.getAppliedForHwf()).isEqualTo(VerticalYesNo.YES);
            assertThat(genAppEntity.getHelpWithFeesEntity().getHwfReference()).isEqualTo(expectedHwfReference);
        }

        @Test
        void shouldNotSetHwfReferenceIfNeedHwfIsNo() {
            // Given
            CitizenGenAppRequest genAppRequest = CitizenGenAppRequest.builder()
                .sotAccepted(VerticalYesNo.YES)
                .needHwf(VerticalYesNo.NO)
                .appliedForHwf(VerticalYesNo.YES)
                .hwfReference("hwf-1234")
                .build();

            // When
            underTest.createGenAppEntity(genAppRequest, pcsCaseEntity, applicantParty, PENDING_GEN_APP_ISSUED);

            // Then
            GenAppEntity genAppEntity = getSavedGenAppEntity();

            assertThat(genAppEntity.getNeedHwf()).isEqualTo(VerticalYesNo.NO);
            assertThat(genAppEntity.getAppliedForHwf()).isNull();
            assertThat(genAppEntity.getHelpWithFeesEntity()).isNull();
        }

        @Test
        void shouldNotSetHwfReferenceIfAppliedForIsNo() {
            // Given
            CitizenGenAppRequest genAppRequest = CitizenGenAppRequest.builder()
                .sotAccepted(VerticalYesNo.YES)
                .needHwf(VerticalYesNo.YES)
                .appliedForHwf(VerticalYesNo.NO)
                .hwfReference("hwf-1234")
                .build();

            // When
            underTest.createGenAppEntity(genAppRequest, pcsCaseEntity, applicantParty, PENDING_GEN_APP_ISSUED);

            // Then
            GenAppEntity genAppEntity = getSavedGenAppEntity();

            assertThat(genAppEntity.getNeedHwf()).isEqualTo(VerticalYesNo.YES);
            assertThat(genAppEntity.getAppliedForHwf()).isEqualTo(VerticalYesNo.NO);
            assertThat(genAppEntity.getHelpWithFeesEntity()).isNull();
        }

        @ParameterizedTest
        @MethodSource("otherPartiesAgreedScenarios")
        void shouldSetOtherPartiesAgreedDetails(CitizenGenAppRequest genAppRequest,
                                                VerticalYesNo expectedOtherPartiesAgreed,
                                                VerticalYesNo expectedWithoutNotice,
                                                String expectedWithoutNoticeReason) {

            // Given
            genAppRequest.setSotAccepted(VerticalYesNo.YES);

            // When
            underTest.createGenAppEntity(genAppRequest, pcsCaseEntity, applicantParty, PENDING_GEN_APP_ISSUED);

            // Then
            GenAppEntity genAppEntity = getSavedGenAppEntity();

            assertThat(genAppEntity.getOtherPartiesAgreed()).isEqualTo(expectedOtherPartiesAgreed);
            assertThat(genAppEntity.getWithoutNotice()).isEqualTo(expectedWithoutNotice);
            assertThat(genAppEntity.getWithoutNoticeReason()).isEqualTo(expectedWithoutNoticeReason);
        }

        @Test
        void shouldSetWhatOrderWanted() {
            // Given
            String expectedOrder = "this is the order wanted";

            CitizenGenAppRequest genAppRequest = CitizenGenAppRequest.builder()
                .sotAccepted(VerticalYesNo.YES)
                .whatOrderWanted(expectedOrder)
                .build();

            // When
            underTest.createGenAppEntity(genAppRequest, pcsCaseEntity, applicantParty, PENDING_GEN_APP_ISSUED);

            // Then
            verify(genAppRepository).save(genAppEntityCaptor.capture());
            assertThat(genAppEntityCaptor.getValue().getWhatOrderWanted()).isEqualTo(expectedOrder);
        }

        @Test
        void shouldSaveSanitisedDraftOrderSeparateFromTheExplanation() {
            String explanation = "Please adjourn because the claimant has a medical appointment.";
            String formattedList = "<ol start=\"2\" type=\"a\" data-indent=\"1\">"
                + "<li>The hearing is adjourned.</li><li><strong>Costs reserved.</strong></li></ol>";
            String draft = "<h2 title=\"Draft\">Draft order</h2>" + formattedList
                + "<img src=\"https://example.com/image.png\">";
            String expectedDraft = "<h2>Draft order</h2>" + formattedList;
            XuiGenAppRequest request = XuiGenAppRequest.builder()
                .whatOrderWanted(explanation)
                .draftOrderWording(draft)
                .agreementClaimantLegalRep(List.of(
                    AgreementClaimantLegalRep.AGREED))
                .build();

            underTest.createGenAppEntity(request, pcsCaseEntity, applicantParty, PENDING_GEN_APP_ISSUED);

            GenAppEntity saved = getSavedGenAppEntity();
            assertThat(saved.getWhatOrderWanted()).isEqualTo(explanation);
            assertThat(saved.getDraftOrderWording()).isEqualTo(expectedDraft);
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {" ", "\t\n", "<p>&nbsp;</p>", "<img alt=\"No wording\">"})
        void shouldLeaveDraftOrderNullWhenSolicitorDoesNotSupplyWording(String draft) {
            XuiGenAppRequest request = XuiGenAppRequest.builder()
                .whatOrderWanted("The explanation must not become the draft order")
                .draftOrderWording(draft)
                .agreementClaimantLegalRep(List.of(
                    AgreementClaimantLegalRep.AGREED))
                .build();

            underTest.createGenAppEntity(request, pcsCaseEntity, applicantParty, PENDING_GEN_APP_ISSUED);

            assertThat(getSavedGenAppEntity().getDraftOrderWording()).isNull();
        }

        @Test
        void shouldLeaveDraftOrderNullForCitizenApplication() {
            CitizenGenAppRequest request = CitizenGenAppRequest.builder()
                .whatOrderWanted("Please adjourn the hearing")
                .sotAccepted(VerticalYesNo.YES)
                .build();

            underTest.createGenAppEntity(request, pcsCaseEntity, applicantParty, PENDING_GEN_APP_ISSUED);

            assertThat(getSavedGenAppEntity().getDraftOrderWording()).isNull();
        }

        @ParameterizedTest
        @EnumSource(VerticalYesNo.class)
        void shouldSetSupportingDocumentsFlag(VerticalYesNo hasSupportingDocuments) {
            // Given
            CitizenGenAppRequest genAppRequest = CitizenGenAppRequest.builder()
                .sotAccepted(VerticalYesNo.YES)
                .hasSupportingDocuments(hasSupportingDocuments)
                .build();

            // When
            underTest.createGenAppEntity(genAppRequest, pcsCaseEntity, applicantParty, PENDING_GEN_APP_ISSUED);

            // Then
            verify(genAppRepository).save(genAppEntityCaptor.capture());
            assertThat(genAppEntityCaptor.getValue().getDocumentsUploaded()).isEqualTo(hasSupportingDocuments);
        }

        @Test
        void shouldSaveUploadedDocuments() {
            // Given
            String originalFilename = "original filename";
            String modifiedFilename = "modified filename";

            Document document = Document.builder()
                .filename(originalFilename)
                .url("test url")
                .binaryUrl("test binary url")
                .build();
            UUID documentId = UUID.fromString("11111111-1111-1111-1111-111111111111");
            when(documentIdExtractor.extractDocumentId("test url")).thenReturn(documentId);

            UUID applicantPartyId = UUID.randomUUID();
            when(applicantParty.getId()).thenReturn(applicantPartyId);
            when(documentNameService.appendGenAppPostfix(eq(originalFilename), isA(GenAppEntity.class),
                                                         eq(mainClaim), eq(applicantPartyId)
            ))
                .thenReturn(modifiedFilename);

            AdditionalDocumentType additionalDocumentType = mock(AdditionalDocumentType.class);
            UploadedDocument uploadedDocument = UploadedDocument.builder()
                .document(document)
                .documentType(additionalDocumentType)
                .contentType("test content type")
                .sizeInBytes(1234L)
                .build();

            CitizenGenAppRequest genAppRequest = CitizenGenAppRequest.builder()
                .sotAccepted(VerticalYesNo.YES)
                .hasSupportingDocuments(VerticalYesNo.YES)
                .uploadedDocuments(List.of(ListValue.<UploadedDocument>builder().value(uploadedDocument).build()))
                .build();

            List<DocumentEntity> savedDocumentEntities = List.of(mock(DocumentEntity.class));
            when(documentRepository.saveAll(anyList())).thenReturn(savedDocumentEntities);

            DocumentType expectedDocumentType = mock(DocumentType.class);
            when(documentTypeMapper.mapToDocumentType(additionalDocumentType)).thenReturn(expectedDocumentType);

            // When
            underTest.createGenAppEntity(genAppRequest, pcsCaseEntity, applicantParty, PENDING_GEN_APP_ISSUED);

            // Then
            GenAppEntity genAppEntity = getSavedGenAppEntity();
            assertThat(genAppEntity.getDocuments()).isEqualTo(savedDocumentEntities);

            verify(documentRepository).saveAll(documentEntityListCaptor.capture());

            assertThat(documentEntityListCaptor.getValue()).hasSize(1);
            DocumentEntity documentEntity = documentEntityListCaptor.getValue().getFirst();
            assertThat(documentEntity.getFileName()).isEqualTo(modifiedFilename);
            assertThat(documentEntity.getUrl()).isEqualTo("test url");
            assertThat(documentEntity.getDocumentId()).isEqualTo(documentId);
            assertThat(documentEntity.getBinaryUrl()).isEqualTo("test binary url");
            assertThat(documentEntity.getType()).isEqualTo(expectedDocumentType);
            assertThat(documentEntity.getCategoryId()).isEqualTo(CaseFileCategory.APPLICATIONS.getId());
            assertThat(documentEntity.getContentType()).isEqualTo("test content type");
            assertThat(documentEntity.getSize()).isEqualTo(1234L);
        }

        @Test
        void shouldSaveUploadedDocumentWithNullTypeWhenNoDocumentType() {
            // Given
            String originalFilename = "original filename";
            String modifiedFilename = "modified filename";

            Document document = Document.builder()
                .filename(originalFilename)
                .url("test url")
                .binaryUrl("test binary url")
                .build();

            UUID applicantPartyId = UUID.randomUUID();
            when(applicantParty.getId()).thenReturn(applicantPartyId);
            when(documentNameService.appendGenAppPostfix(eq(originalFilename), isA(GenAppEntity.class),
                                                         eq(mainClaim), eq(applicantPartyId)
            ))
                .thenReturn(modifiedFilename);

            UploadedDocument uploadedDocument = UploadedDocument.builder()
                .document(document)
                .contentType("test content type")
                .sizeInBytes(1234L)
                .build();

            CitizenGenAppRequest genAppRequest = CitizenGenAppRequest.builder()
                .sotAccepted(VerticalYesNo.YES)
                .hasSupportingDocuments(VerticalYesNo.YES)
                .uploadedDocuments(List.of(ListValue.<UploadedDocument>builder().value(uploadedDocument).build()))
                .build();

            when(documentRepository.saveAll(anyList())).thenReturn(List.of(mock(DocumentEntity.class)));

            // When
            Throwable throwable = catchThrowable(
                () -> underTest.createGenAppEntity(genAppRequest, pcsCaseEntity, applicantParty, GEN_APP_ISSUED)
            );

            // Then
            assertThat(throwable).isNull();

            verify(documentRepository).saveAll(documentEntityListCaptor.capture());
            assertThat(documentEntityListCaptor.getValue()).hasSize(1);
            assertThat(documentEntityListCaptor.getValue().getFirst().getType()).isNull();
        }

        @Test
        void shouldNotSaveUploadedDocumentsIfSupportingDocumentsFlagIsNo() {
            // Given
            Document document = Document.builder()
                .filename("test filename")
                .url("test url")
                .binaryUrl("test binary url")
                .build();

            UploadedDocument uploadedDocument = UploadedDocument.builder()
                .document(document)
                .contentType("test content type")
                .sizeInBytes(1234L)
                .build();

            CitizenGenAppRequest genAppRequest = CitizenGenAppRequest.builder()
                .sotAccepted(VerticalYesNo.YES)
                .hasSupportingDocuments(VerticalYesNo.NO)
                .uploadedDocuments(List.of(ListValue.<UploadedDocument>builder().value(uploadedDocument).build()))
                .build();

            List<DocumentEntity> savedDocumentEntities = List.of(mock(DocumentEntity.class));
            when(documentRepository.saveAll(anyList())).thenReturn(savedDocumentEntities);

            // When
            underTest.createGenAppEntity(genAppRequest, pcsCaseEntity, applicantParty, PENDING_GEN_APP_ISSUED);

            // Then
            GenAppEntity genAppEntity = getSavedGenAppEntity();
            assertThat(genAppEntity.getDocuments()).isEmpty();
        }

        @Test
        void shouldAddGenAppToCaseEntityBeforeRenamingDocuments() {
            // Given
            Document document = Document.builder()
                .filename("test filename")
                .url("test url")
                .binaryUrl("test binary url")
                .build();

            UUID applicantPartyId = UUID.randomUUID();
            when(applicantParty.getId()).thenReturn(applicantPartyId);

            UploadedDocument uploadedDocument = UploadedDocument.builder()
                .document(document)
                .build();

            CitizenGenAppRequest genAppRequest = CitizenGenAppRequest.builder()
                .sotAccepted(VerticalYesNo.YES)
                .hasSupportingDocuments(VerticalYesNo.YES)
                .uploadedDocuments(List.of(ListValue.<UploadedDocument>builder().value(uploadedDocument).build()))
                .build();

            // When
            underTest.createGenAppEntity(genAppRequest, pcsCaseEntity, applicantParty, PENDING_GEN_APP_ISSUED);

            // Then
            InOrder inOrder = inOrder(pcsCaseEntity, documentNameService);
            inOrder.verify(pcsCaseEntity).addGenApp(isA(GenAppEntity.class));
            inOrder.verify(documentNameService)
                .appendGenAppPostfix(anyString(), isA(GenAppEntity.class), eq(mainClaim), eq(applicantPartyId));
        }

        @ParameterizedTest
        @EnumSource(value = LanguageUsed.class)
        void shouldSetLanguageUsed(LanguageUsed languageUsed) {
            // Given
            CitizenGenAppRequest genAppRequest = CitizenGenAppRequest.builder()
                .sotAccepted(VerticalYesNo.YES)
                .languageUsed(languageUsed)
                .build();

            // When
            underTest.createGenAppEntity(genAppRequest, pcsCaseEntity, applicantParty, PENDING_GEN_APP_ISSUED);

            // Then
            verify(genAppRepository).save(genAppEntityCaptor.capture());
            assertThat(genAppEntityCaptor.getValue().getLanguageUsed()).isEqualTo(languageUsed);
        }

        @Test
        void shouldSetApplicationSubmittedDate() {
            // Given
            CitizenGenAppRequest genAppRequest = CitizenGenAppRequest.builder()
                .sotAccepted(VerticalYesNo.YES)
                .build();

            // When
            underTest.createGenAppEntity(genAppRequest, pcsCaseEntity, applicantParty, PENDING_GEN_APP_ISSUED);

            // Then
            verify(genAppRepository).save(genAppEntityCaptor.capture());
            assertThat(genAppEntityCaptor.getValue().getApplicationSubmittedDate()).isEqualTo(TEST_UTC_DATE_TIME);
        }

        @ParameterizedTest
        @NullSource
        @EnumSource(value = VerticalYesNo.class, names = "NO")
        void shouldThrowExceptionIfSoTNotAcceptedForCitizenJourney(VerticalYesNo sotAccepted) {
            // Given
            CitizenGenAppRequest genAppRequest = CitizenGenAppRequest.builder()
                .sotAccepted(sotAccepted)
                .build();

            // When
            Throwable throwable = catchThrowable(
                () -> underTest.createGenAppEntity(genAppRequest, pcsCaseEntity, applicantParty, PENDING_GEN_APP_ISSUED)
            );

            // Then
            assertThat(throwable)
                .isInstanceOf(GenAppException.class)
                .hasMessage("Statement of truth must be accepted to create a gen app");
        }

        @Test
        void shouldCreateAndSetStatementOfTruthForCuiJourney() {
            // Given
            String expectedFullName = "Expected full name";
            CitizenGenAppRequest genAppRequest = CitizenGenAppRequest.builder()
                .sotAccepted(VerticalYesNo.YES)
                .sotFullName(expectedFullName)
                .build();

            // When
            underTest.createGenAppEntity(genAppRequest, pcsCaseEntity, applicantParty, PENDING_GEN_APP_ISSUED);

            // Then
            verify(genAppRepository).save(genAppEntityCaptor.capture());

            StatementOfTruthEntity statementOfTruth = genAppEntityCaptor.getValue().getStatementOfTruth();
            assertThat(statementOfTruth.getAccepted()).isEqualTo(YesOrNo.YES);
            assertThat(statementOfTruth.getFullName()).isEqualTo(expectedFullName);
            assertThat(statementOfTruth.getCompletedDate()).isEqualTo(TEST_UTC_DATE_TIME);
        }

        @Test
        void shouldThrowExceptionIfSoTNotAcceptedForXuiJourney() {
            // Given
            XuiGenAppRequest genAppRequest = XuiGenAppRequest.builder()
                .agreementDefendantLegalRep(List.of())
                .build();

            // When
            Throwable throwable = catchThrowable(
                () -> underTest.createGenAppEntity(genAppRequest, pcsCaseEntity, applicantParty, PENDING_GEN_APP_ISSUED)
            );

            // Then
            assertThat(throwable)
                .isInstanceOf(GenAppException.class)
                .hasMessage("Statement of truth must be accepted to create a gen app");
        }

        @Test
        void shouldCreateAndSetStatementOfTruthForXuiJourney() {
            // Given
            String expectedFullName = "Expected full name";
            String expectedFirmName = "Expected firm name";
            String expectedPositionHeld = "Expected position held";

            XuiGenAppRequest genAppRequest = XuiGenAppRequest.builder()
                .agreementDefendantLegalRep(List.of(AgreementDefendantLegalRep.AGREED))
                .sotFullName(expectedFullName)
                .sotFirmName(expectedFirmName)
                .sotPositionHeld(expectedPositionHeld)
                .build();

            // When
            underTest.createGenAppEntity(genAppRequest, pcsCaseEntity, applicantParty, PENDING_GEN_APP_ISSUED);

            // Then
            verify(genAppRepository).save(genAppEntityCaptor.capture());

            StatementOfTruthEntity statementOfTruth = genAppEntityCaptor.getValue().getStatementOfTruth();
            assertThat(statementOfTruth.getAccepted()).isEqualTo(YesOrNo.YES);
            assertThat(statementOfTruth.getFullName()).isEqualTo(expectedFullName);
            assertThat(statementOfTruth.getFirmName()).isEqualTo(expectedFirmName);
            assertThat(statementOfTruth.getPositionHeld()).isEqualTo(expectedPositionHeld);
            assertThat(statementOfTruth.getCompletedDate()).isEqualTo(TEST_UTC_DATE_TIME);
        }


        @Test
        void shouldLoadGenAppFromRepository() {
            // Given
            UUID genAppId = UUID.randomUUID();
            GenAppEntity expectedGenAppEntity = mock(GenAppEntity.class);
            when(genAppRepository.findById(genAppId)).thenReturn(Optional.of(expectedGenAppEntity));

            // When
            GenAppEntity genAppEntity = underTest.loadGenApp(genAppId);

            // Then
            assertThat(genAppEntity).isEqualTo(expectedGenAppEntity);
        }

        @Test
        void shouldThrowExceptionLoadingUnknownGenApp() {
            // Given
            UUID unknownGenAppId = UUID.randomUUID();
            when(genAppRepository.findById(unknownGenAppId)).thenReturn(Optional.empty());

            // When
            Throwable throwable = catchThrowable(() -> underTest.loadGenApp(unknownGenAppId));

            // Then
            assertThat(throwable)
                .isInstanceOf(GenAppNotFoundException.class)
                .hasMessage("No gen app found with ID %s", unknownGenAppId);
        }

        private static Stream<Arguments> otherPartiesAgreedScenarios() {
            return Stream.of(
                argumentSet("Parties agreed", CitizenGenAppRequest.builder()
                                .otherPartiesAgreed(VerticalYesNo.YES)
                                .withoutNotice(VerticalYesNo.YES)         // Should be ignored
                                .withoutNoticeReason("some reason") // Should be ignored
                                .build(),
                            VerticalYesNo.YES,    // Expected otherPartiesAgreed
                            null,           // Expected withoutNotice
                            null            // Expected withoutNoticeReason
                ),
                argumentSet("Parties not agreed, without notice", CitizenGenAppRequest.builder()
                                .otherPartiesAgreed(VerticalYesNo.NO)
                                .withoutNotice(VerticalYesNo.YES)
                                .withoutNoticeReason("some reason")
                                .build(),
                            VerticalYesNo.NO,     // Expected otherPartiesAgreed
                            VerticalYesNo.YES,    // Expected withoutNotice
                            "some reason"   // Expected withoutNoticeReason
                ),
                argumentSet("Parties not agreed, not without notice", CitizenGenAppRequest.builder()
                                .otherPartiesAgreed(VerticalYesNo.NO)
                                .withoutNotice(VerticalYesNo.NO)
                                .withoutNoticeReason("some reason") // Should be ignored
                                .build(),
                            VerticalYesNo.NO,     // Expected otherPartiesAgreed
                            VerticalYesNo.NO,     // Expected withoutNotice
                            null            // Expected withoutNoticeReason
                )
            );
        }
    }

    @Nested
    @DisplayName("Create GenAppEntity from caseworker EnterGenAppRequest")
    class CreateFromEnterGenAppRequestTests {

        @Test
        void shouldAddCreatedEntityToCase() {
            // Given
            EnterGenAppRequest enterGenAppRequest = EnterGenAppRequest.builder()
                .applicationTypeOption(EnterGenAppType.SET_ASIDE)
                .build();

            // When
            underTest.createGenAppEntity(
                PCSCase.builder().enterGenAppRequest(enterGenAppRequest).build(),
                pcsCaseEntity, applicantParty, GEN_APP_ISSUED);

            // Then
            verify(pcsCaseEntity).addGenApp(genAppEntityCaptor.capture());
            GenAppEntity genAppEntity = genAppEntityCaptor.getValue();
            verify(genAppRepository).save(genAppEntity);
        }

        @Test
        void shouldSetApplicationSubmittedDate() {
            // Given
            EnterGenAppRequest enterGenAppRequest = EnterGenAppRequest.builder()
                .applicationTypeOption(EnterGenAppType.SET_ASIDE)
                .build();

            // When
            underTest.createGenAppEntity(
                PCSCase.builder().enterGenAppRequest(enterGenAppRequest).build(),
                pcsCaseEntity, applicantParty, GEN_APP_ISSUED);

            // Then
            GenAppEntity genAppEntity = getSavedGenAppEntity();
            assertThat(genAppEntity.getApplicationSubmittedDate()).isEqualTo(TEST_UTC_DATE_TIME);
        }

        @ParameterizedTest
        @EnumSource(EnterGenAppType.class)
        void shouldSetGenAppType(EnterGenAppType enterGenAppType) {
            // Given
            EnterGenAppRequest enterGenAppRequest = EnterGenAppRequest.builder()
                .applicationTypeOption(enterGenAppType)
                .build();

            // When
            underTest.createGenAppEntity(
                PCSCase.builder().enterGenAppRequest(enterGenAppRequest).build(),
                pcsCaseEntity, applicantParty, GEN_APP_ISSUED);

            // Then
            GenAppEntity genAppEntity = getSavedGenAppEntity();
            assertThat(genAppEntity.getType()).isEqualTo(enterGenAppType.getStandardGenAppType());
        }

        @Test
        void shouldSetSomethingElseDetailsForSomethingElseType() {
            // Given
            EnterGenAppRequest enterGenAppRequest = EnterGenAppRequest.builder()
                .applicationTypeOption(EnterGenAppType.SOMETHING_ELSE)
                .somethingElseDetails("some details")
                .build();

            // When
            underTest.createGenAppEntity(
                PCSCase.builder().enterGenAppRequest(enterGenAppRequest).build(),
                pcsCaseEntity, applicantParty, GEN_APP_ISSUED);

            // Then
            GenAppEntity genAppEntity = getSavedGenAppEntity();
            assertThat(genAppEntity.getParty()).isEqualTo(applicantParty);
            assertThat(genAppEntity.getSomethingElseDetails()).isEqualTo("some details");
        }

        @ParameterizedTest
        @EnumSource(value = EnterGenAppType.class, names = "SOMETHING_ELSE", mode = EXCLUDE)
        void shouldNotSetSomethingElseDetailsIfNotSomethingElseType(EnterGenAppType enterGenAppType) {
            // Given
            EnterGenAppRequest enterGenAppRequest = EnterGenAppRequest.builder()
                .applicationTypeOption(enterGenAppType)
                .somethingElseDetails("some details")
                .build();

            // When
            underTest.createGenAppEntity(
                PCSCase.builder().enterGenAppRequest(enterGenAppRequest).build(),
                pcsCaseEntity, applicantParty, GEN_APP_ISSUED);

            // Then
            GenAppEntity genAppEntity = getSavedGenAppEntity();
            assertThat(genAppEntity.getSomethingElseDetails()).isNull();
        }

        @ParameterizedTest
        @EnumSource(GenAppState.class)
        void shouldSetGenAppState(GenAppState genAppState) {
            // Given
            EnterGenAppRequest enterGenAppRequest = EnterGenAppRequest.builder()
                .applicationTypeOption(EnterGenAppType.ADJOURN)
                .build();

            // When
            underTest.createGenAppEntity(
                PCSCase.builder().enterGenAppRequest(enterGenAppRequest).build(),
                pcsCaseEntity, applicantParty, genAppState);

            // Then
            GenAppEntity genAppEntity = getSavedGenAppEntity();
            assertThat(genAppEntity.getState()).isEqualTo(genAppState);
        }

        @Test
        void shouldSetApplicationReceivedDate() {
            // Given
            LocalDate dateReceived = LocalDate.of(2025, 1, 15);
            EnterGenAppRequest enterGenAppRequest = EnterGenAppRequest.builder()
                .applicationTypeOption(EnterGenAppType.SOMETHING_ELSE)
                .dateReceived(dateReceived)
                .build();

            // When
            underTest.createGenAppEntity(
                PCSCase.builder().enterGenAppRequest(enterGenAppRequest).build(),
                pcsCaseEntity, applicantParty, GEN_APP_ISSUED);

            // Then
            GenAppEntity genAppEntity = getSavedGenAppEntity();
            assertThat(genAppEntity.getApplicationReceivedDate()).isEqualTo(dateReceived);
        }

        @ParameterizedTest
        @EnumSource(VerticalYesNo.class)
        void shouldSetWithin14DaysFlag(VerticalYesNo within14Days) {
            // Given
            EnterGenAppRequest enterGenAppRequest = EnterGenAppRequest.builder()
                .applicationTypeOption(EnterGenAppType.SOMETHING_ELSE)
                .within14Days(within14Days)
                .build();

            // When
            underTest.createGenAppEntity(
                PCSCase.builder().enterGenAppRequest(enterGenAppRequest).build(),
                pcsCaseEntity, applicantParty, GEN_APP_ISSUED);

            // Then
            GenAppEntity genAppEntity = getSavedGenAppEntity();
            assertThat(genAppEntity.getWithin14Days()).isEqualTo(within14Days);
        }

        @Test
        void shouldSetFeeAmountReceived() {
            // Given
            BigDecimal feeAmountReceived = new BigDecimal("456.99");

            EnterGenAppRequest enterGenAppRequest = EnterGenAppRequest.builder()
                .applicationTypeOption(EnterGenAppType.SOMETHING_ELSE)
                .feeAmountReceived(feeAmountReceived)
                .build();

            // When
            underTest.createGenAppEntity(
                PCSCase.builder().enterGenAppRequest(enterGenAppRequest).build(),
                pcsCaseEntity, applicantParty, GEN_APP_ISSUED);

            // Then
            GenAppEntity genAppEntity = getSavedGenAppEntity();
            assertThat(genAppEntity.getFeeAmountReceived()).isEqualTo(feeAmountReceived);
        }

        @Test
        void shouldSetHwfFlagAndReferenceWhenYes() {
            // Given
            String hwfReference = "HWF-123";

            EnterGenAppRequest enterGenAppRequest = EnterGenAppRequest.builder()
                .applicationTypeOption(EnterGenAppType.SOMETHING_ELSE)
                .appliedForHwf(VerticalYesNo.YES)
                .hwfReference(hwfReference)
                .build();

            // When
            underTest.createGenAppEntity(
                PCSCase.builder().enterGenAppRequest(enterGenAppRequest).build(),
                pcsCaseEntity, applicantParty, GEN_APP_ISSUED);

            // Then
            GenAppEntity genAppEntity = getSavedGenAppEntity();
            assertThat(genAppEntity.getAppliedForHwf()).isEqualTo(VerticalYesNo.YES);
            assertThat(genAppEntity.getHelpWithFeesEntity().getHwfReference()).isEqualTo(hwfReference);
        }

        @Test
        void shouldSetHwfFlagButNotReferenceWhenNo() {
            // Given
            String hwfReference = "HWF-123";

            EnterGenAppRequest enterGenAppRequest = EnterGenAppRequest.builder()
                .applicationTypeOption(EnterGenAppType.SOMETHING_ELSE)
                .appliedForHwf(VerticalYesNo.NO)
                .hwfReference(hwfReference)
                .build();

            // When
            underTest.createGenAppEntity(
                PCSCase.builder().enterGenAppRequest(enterGenAppRequest).build(),
                pcsCaseEntity, applicantParty, GEN_APP_ISSUED);

            // Then
            GenAppEntity genAppEntity = getSavedGenAppEntity();
            assertThat(genAppEntity.getAppliedForHwf()).isEqualTo(VerticalYesNo.NO);
            assertThat(genAppEntity.getHelpWithFeesEntity()).isNull();
        }

        @ParameterizedTest
        @EnumSource(VerticalYesNo.class)
        void shouldSetAllPartiesAgreeFlag(VerticalYesNo allPartiesAgree) {
            // Given
            EnterGenAppRequest enterGenAppRequest = EnterGenAppRequest.builder()
                .applicationTypeOption(EnterGenAppType.SOMETHING_ELSE)
                .allPartiesAgree(allPartiesAgree)
                .build();

            PCSCase caseData = PCSCase.builder()
                .enterGenAppRequest(enterGenAppRequest)
                .build();

            // When
            underTest.createGenAppEntity(caseData, pcsCaseEntity, applicantParty, GEN_APP_ISSUED);

            // Then
            GenAppEntity genAppEntity = getSavedGenAppEntity();
            assertThat(genAppEntity.getOtherPartiesAgreed()).isEqualTo(allPartiesAgree);
        }

        @ParameterizedTest
        @EnumSource(VerticalYesNo.class)
        void shouldSetWithoutNoticeFlagWhenNotAllPartiesAgree(VerticalYesNo withoutNotice) {
            // Given
            EnterGenAppRequest enterGenAppRequest = EnterGenAppRequest.builder()
                .applicationTypeOption(EnterGenAppType.SOMETHING_ELSE)
                .allPartiesAgree(VerticalYesNo.NO)
                .withoutNotice(withoutNotice)
                .build();

            PCSCase caseData = PCSCase.builder()
                .enterGenAppRequest(enterGenAppRequest)
                .build();

            // When
            underTest.createGenAppEntity(caseData, pcsCaseEntity, applicantParty, GEN_APP_ISSUED);

            // Then
            GenAppEntity genAppEntity = getSavedGenAppEntity();
            assertThat(genAppEntity.getWithoutNotice()).isEqualTo(withoutNotice);
        }

        @ParameterizedTest
        @EnumSource(VerticalYesNo.class)
        void shouldNotSetWithoutNoticeFlagWhenAllPartiesAgree(VerticalYesNo withoutNotice) {
            // Given
            EnterGenAppRequest enterGenAppRequest = EnterGenAppRequest.builder()
                .applicationTypeOption(EnterGenAppType.SOMETHING_ELSE)
                .allPartiesAgree(VerticalYesNo.YES)
                .withoutNotice(withoutNotice)
                .build();

            PCSCase caseData = PCSCase.builder()
                .enterGenAppRequest(enterGenAppRequest)
                .build();

            // When
            underTest.createGenAppEntity(caseData, pcsCaseEntity, applicantParty, GEN_APP_ISSUED);

            // Then
            GenAppEntity genAppEntity = getSavedGenAppEntity();
            assertThat(genAppEntity.getWithoutNotice()).isNull();
        }

        @Test
        void shouldNotPersistConsentAndNoticeAnswersForSuspendApplications() {
            // Given
            EnterGenAppRequest enterGenAppRequest = EnterGenAppRequest.builder()
                .applicationTypeOption(EnterGenAppType.SUSPEND)
                .allPartiesAgree(VerticalYesNo.NO)
                .withoutNotice(VerticalYesNo.YES)
                .build();

            PCSCase caseData = PCSCase.builder()
                .enterGenAppRequest(enterGenAppRequest)
                .build();

            // When
            underTest.createGenAppEntity(caseData, pcsCaseEntity, applicantParty, GEN_APP_ISSUED);

            // Then
            GenAppEntity genAppEntity = getSavedGenAppEntity();
            assertThat(genAppEntity.getOtherPartiesAgreed()).isNull();
            assertThat(genAppEntity.getWithoutNotice()).isNull();
        }

        @Test
        void shouldSaveUploadedGenAppAsSubmissionDocument() {
            // Given
            UUID applicantPartyId = UUID.randomUUID();
            when(applicantParty.getId()).thenReturn(applicantPartyId);

            String renamedFilename = "General Application GA1 - Claimant 1.docx";
            when(documentNameService.appendGenAppPostfix(eq("General Application.docx"), isA(GenAppEntity.class),
                                                         eq(mainClaim), eq(applicantPartyId)
            ))
                .thenReturn(renamedFilename);

            DocumentEntity savedDocumentEntity = mock(DocumentEntity.class);
            when(documentRepository.save(isA(DocumentEntity.class))).thenReturn(savedDocumentEntity);

            EnterGenAppRequest enterGenAppRequest = EnterGenAppRequest.builder()
                .applicationTypeOption(EnterGenAppType.SET_ASIDE)
                .build();

            Document uploadedGenApp = Document.builder()
                .filename("my application.docx")
                .url("test url")
                .binaryUrl("test binary url")
                .build();
            UUID documentId = UUID.fromString("22222222-2222-2222-2222-222222222222");
            when(documentIdExtractor.extractDocumentId("test url")).thenReturn(documentId);

            // When
            underTest.createGenAppEntity(
                PCSCase.builder().enterGenAppRequest(enterGenAppRequest).uploadSingleDocument(uploadedGenApp).build(),
                pcsCaseEntity, applicantParty, GEN_APP_ISSUED);

            // Then
            GenAppEntity genAppEntity = getSavedGenAppEntity();
            assertThat(genAppEntity.getSubmissionDocument()).isEqualTo(savedDocumentEntity);

            verify(documentRepository).save(documentEntityCaptor.capture());
            DocumentEntity documentEntity = documentEntityCaptor.getValue();
            assertThat(documentEntity.getFileName()).isEqualTo(renamedFilename);
            assertThat(documentEntity.getUrl()).isEqualTo("test url");
            assertThat(documentEntity.getDocumentId()).isEqualTo(documentId);
            assertThat(documentEntity.getBinaryUrl()).isEqualTo("test binary url");
            assertThat(documentEntity.getType()).isEqualTo(DocumentType.GENERAL_APPLICATION);
            assertThat(documentEntity.getCategoryId()).isEqualTo(CaseFileCategory.APPLICATIONS.getId());
            verify(claimActivityLogService).logGenerationSuccess(pcsCaseEntity, applicantParty);
        }

        @Test
        void shouldNotSaveSubmissionDocumentWhenUploadedGenAppIsNull() {
            // Given
            EnterGenAppRequest enterGenAppRequest = EnterGenAppRequest.builder()
                .applicationTypeOption(EnterGenAppType.SET_ASIDE)
                .build();

            // When
            underTest.createGenAppEntity(
                PCSCase.builder().enterGenAppRequest(enterGenAppRequest).build(),
                pcsCaseEntity, applicantParty, GEN_APP_ISSUED);

            // Then
            GenAppEntity genAppEntity = getSavedGenAppEntity();
            assertThat(genAppEntity.getSubmissionDocument()).isNull();
            verify(documentRepository, never()).save(any(DocumentEntity.class));
            verify(claimActivityLogService, never()).logGenerationSuccess(any(), any());
        }

        @Test
        void shouldSaveRelatedEvidenceDocuments() {
            // Given
            Document evidenceDocument = Document.builder()
                .filename("circumstance statement.docx")
                .url("evidence url")
                .binaryUrl("evidence binary url")
                .build();

            UUID applicantPartyId = UUID.randomUUID();
            when(applicantParty.getId()).thenReturn(applicantPartyId);

            String renamedFilename = "circumstance statement GA1 - Claimant 1.docx";
            when(documentNameService.appendGenAppPostfix(eq("circumstance statement.docx"), isA(GenAppEntity.class),
                                                         eq(mainClaim), eq(applicantPartyId)
            ))
                .thenReturn(renamedFilename);
            UUID documentId = UUID.fromString("33333333-3333-3333-3333-333333333333");
            when(documentIdExtractor.extractDocumentId("evidence url")).thenReturn(documentId);

            List<DocumentEntity> savedDocumentEntities = List.of(mock(DocumentEntity.class));
            when(documentRepository.saveAll(anyList())).thenReturn(savedDocumentEntities);

            EnterGenAppRequest enterGenAppRequest = EnterGenAppRequest.builder()
                .applicationTypeOption(EnterGenAppType.SET_ASIDE)
                .relatedEvidence(List.of(ListValue.<Document>builder().value(evidenceDocument).build()))
                .build();

            // When
            underTest.createGenAppEntity(
                PCSCase.builder().enterGenAppRequest(enterGenAppRequest).build(),
                pcsCaseEntity, applicantParty, GEN_APP_ISSUED);

            // Then
            GenAppEntity genAppEntity = getSavedGenAppEntity();
            assertThat(genAppEntity.getDocuments()).isEqualTo(savedDocumentEntities);

            verify(documentRepository).saveAll(documentEntityListCaptor.capture());
            assertThat(documentEntityListCaptor.getValue()).hasSize(1);
            DocumentEntity documentEntity = documentEntityListCaptor.getValue().getFirst();
            assertThat(documentEntity.getFileName()).isEqualTo(renamedFilename);
            assertThat(documentEntity.getUrl()).isEqualTo("evidence url");
            assertThat(documentEntity.getDocumentId()).isEqualTo(documentId);
            assertThat(documentEntity.getBinaryUrl()).isEqualTo("evidence binary url");
            assertThat(documentEntity.getType()).isNull();
            assertThat(documentEntity.getCategoryId()).isEqualTo(CaseFileCategory.UNCATEGORISED_DOCUMENTS.getId());
        }

        @Test
        void shouldNotSaveRelatedEvidenceDocumentsWhenListIsNull() {
            // Given
            EnterGenAppRequest enterGenAppRequest = EnterGenAppRequest.builder()
                .applicationTypeOption(EnterGenAppType.SET_ASIDE)
                .relatedEvidence(null)
                .build();

            // When
            underTest.createGenAppEntity(
                PCSCase.builder().enterGenAppRequest(enterGenAppRequest).build(),
                pcsCaseEntity, applicantParty, GEN_APP_ISSUED);

            // Then
            GenAppEntity genAppEntity = getSavedGenAppEntity();
            assertThat(genAppEntity.getDocuments()).isEmpty();
            verify(documentRepository, never()).saveAll(anyList());
        }

    }

    @Nested
    @DisplayName("Generate submission document")
    class GenerateSubmissionDocumentTests {

        private static final long CASE_REFERENCE = 1234567812345678L;
        private static final String DOCUMENT_URL = "http://dm-store/documents/genapp";

        @Test
        void shouldGenerateWhenNoSubmissionDocumentAttached() {
            // Given
            UUID genAppId = UUID.randomUUID();
            GenAppEntity genAppEntity = mock(GenAppEntity.class);
            when(genAppEntity.getSubmissionDocument()).thenReturn(null);
            when(genAppEntity.getPcsCase()).thenReturn(pcsCaseEntity);
            when(pcsCaseEntity.getCaseReference()).thenReturn(CASE_REFERENCE);
            when(genAppRepository.findById(genAppId)).thenReturn(Optional.of(genAppEntity));
            when(genAppDocumentGenerator.renderSubmissionDocument(eq(CASE_REFERENCE), eq(genAppEntity), any()))
                .thenReturn(DOCUMENT_URL);

            // When
            underTest.generateSubmissionDocument(genAppId);

            // Then
            verify(genAppDocumentGenerator).attachSubmissionDocument(CASE_REFERENCE, genAppEntity, DOCUMENT_URL);
            verify(notificationService).sendGenAppReceivedEmail(genAppEntity);
            verify(genAppWaTaskService).createReviewGenAppTask(CASE_REFERENCE, genAppEntity);
            verify(genAppWaTaskService).createTranslationTaskForGenApp(genAppEntity);
        }

        @Test
        void shouldHoldBackTheTasksButSendTheEmailWhileTheClaimAwaitsIssue() {
            // Given
            final GenAppService pendingCaseService = new GenAppService(
                genAppRepository, documentNameService, documentTypeMapper, documentRepository,
                claimActivityLogService, documentIdExtractor, genAppDocumentGenerator, notificationService,
                genAppWaTaskService, new ImmediateSystemEventExecutor("PENDING_CASE_ISSUED"), NO_TRANSACTION,
                documentImportService, utcClock);
            UUID genAppId = UUID.randomUUID();
            GenAppEntity genAppEntity = mock(GenAppEntity.class);
            when(genAppEntity.getSubmissionDocument()).thenReturn(null);
            when(genAppEntity.getPcsCase()).thenReturn(pcsCaseEntity);
            when(pcsCaseEntity.getCaseReference()).thenReturn(CASE_REFERENCE);
            when(genAppRepository.findCaseReferenceById(genAppId)).thenReturn(CASE_REFERENCE);
            when(genAppRepository.findById(genAppId)).thenReturn(Optional.of(genAppEntity));
            when(genAppDocumentGenerator.renderSubmissionDocument(eq(CASE_REFERENCE), eq(genAppEntity), any()))
                .thenReturn(DOCUMENT_URL);

            // When
            pendingCaseService.generateSubmissionDocument(genAppId);

            // Then
            verify(genAppDocumentGenerator).attachSubmissionDocument(CASE_REFERENCE, genAppEntity, DOCUMENT_URL);
            verify(notificationService).sendGenAppReceivedEmail(genAppEntity);
            verifyNoInteractions(genAppWaTaskService);
        }

        @Test
        void shouldCreateWorkAllocationTaskOnlyAfterDocumentGenerated() {
            // Given
            UUID genAppId = UUID.randomUUID();
            GenAppEntity genAppEntity = mock(GenAppEntity.class);
            when(genAppEntity.getSubmissionDocument()).thenReturn(null);
            when(genAppEntity.getPcsCase()).thenReturn(pcsCaseEntity);
            when(pcsCaseEntity.getCaseReference()).thenReturn(CASE_REFERENCE);
            when(genAppRepository.findById(genAppId)).thenReturn(Optional.of(genAppEntity));
            when(genAppDocumentGenerator.renderSubmissionDocument(eq(CASE_REFERENCE), eq(genAppEntity), any()))
                .thenReturn(DOCUMENT_URL);

            // When
            underTest.generateSubmissionDocument(genAppId);

            // Then
            InOrder inOrder = inOrder(genAppDocumentGenerator, genAppWaTaskService);
            inOrder.verify(genAppDocumentGenerator)
                .attachSubmissionDocument(CASE_REFERENCE, genAppEntity, DOCUMENT_URL);
            inOrder.verify(genAppWaTaskService).createReviewGenAppTask(CASE_REFERENCE, genAppEntity);
        }

        @Test
        void shouldNotGenerateWhenSubmissionDocumentAlreadyAttached() {
            // Given
            UUID genAppId = UUID.randomUUID();
            GenAppEntity genAppEntity = mock(GenAppEntity.class);
            when(genAppEntity.getSubmissionDocument()).thenReturn(mock(DocumentEntity.class));
            when(genAppRepository.findById(genAppId)).thenReturn(Optional.of(genAppEntity));

            // When
            underTest.generateSubmissionDocument(genAppId);

            // Then
            verifyNoInteractions(genAppDocumentGenerator, notificationService, genAppWaTaskService);
        }

        @Test
        void shouldThrowExceptionForUnknownGenAppId() {
            // Given
            UUID genAppId = UUID.randomUUID();
            when(genAppRepository.findById(genAppId)).thenReturn(Optional.empty());

            // When
            Throwable throwable = catchThrowable(() -> underTest.generateSubmissionDocument(genAppId));

            // Then
            assertThat(throwable).isInstanceOf(GenAppNotFoundException.class);
            verifyNoInteractions(genAppDocumentGenerator, notificationService, genAppWaTaskService);
        }
    }

    private GenAppEntity getSavedGenAppEntity() {
        verify(genAppRepository).save(genAppEntityCaptor.capture());
        return genAppEntityCaptor.getValue();
    }

    @SuppressWarnings("SameParameterValue")
    private void stubUtcClock(LocalDateTime fixedTestDate) {
        when(utcClock.instant()).thenReturn(fixedTestDate.toInstant(ZoneOffset.UTC));
        when(utcClock.getZone()).thenReturn(ZoneOffset.UTC);
    }

}
