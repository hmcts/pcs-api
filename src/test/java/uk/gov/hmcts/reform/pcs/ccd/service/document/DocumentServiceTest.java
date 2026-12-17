package uk.gov.hmcts.reform.pcs.ccd.service.document;

import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.DynamicList;
import uk.gov.hmcts.ccd.sdk.type.DynamicListElement;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.camunda.CamundaService;
import uk.gov.hmcts.reform.pcs.camunda.TaskType;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalDocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalDocumentTypeEngland;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalDocumentTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.UploadedDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.documentupload.CaseworkerDocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.PaymentsStatementDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.PaymentsStatementDocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrantofrestitution.EvidenceDocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrantofrestitution.EvidenceOfDefendants;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrantofrestitution.WarrantOfRestitutionDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.legalrepdocumentupload.ClaimantDocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.legalrepdocumentupload.DefendantDocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.legalrepdocumentupload.LegalRepDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.legalrepdocumentupload.wales.ClaimantDocumentTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.legalrepdocumentupload.wales.DefendantDocumentTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WalesDocuments;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.DefendantResponseEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.DocumentRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.workallocation.TaskDescriptionService;
import uk.gov.hmcts.reform.pcs.ccd.util.ListValueUtils;
import uk.gov.hmcts.reform.pcs.exception.ClaimNotFoundException;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.assertj.core.api.AssertionsForInterfaceTypes.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mock.Strictness.LENIENT;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DocumentServiceTest {

    private static final long CASE_REFERENCE = 1234L;

    @Mock
    private DocumentRepository documentRepository;
    @Mock
    private DocumentIdExtractor documentIdExtractor;
    @Mock
    private DocumentNameService documentNameService;
    @Mock
    private DocumentTypeMapper documentTypeMapper;
    @Mock
    private DocumentCategoryMapper documentCategoryMapper;
    @Mock
    private TaskDescriptionService taskDescriptionService;
    @Mock
    private CamundaService camundaService;
    @Mock(strictness = LENIENT)
    private PcsCaseEntity pcsCaseEntity;

    @Captor
    private ArgumentCaptor<List<DocumentEntity>> documentEntityListCaptor;
    @InjectMocks
    private DocumentService documentService;
    @Captor
    private ArgumentCaptor<List<DocumentEntity>> listCaptor;

    private DocumentService underTest;

    @BeforeEach
    void setUp() {
        when(pcsCaseEntity.getCaseReference()).thenReturn(CASE_REFERENCE);

        underTest = new DocumentService(documentRepository, documentIdExtractor, documentNameService,
                                        documentTypeMapper, documentCategoryMapper,
                                        taskDescriptionService, camundaService);
    }

    @Test
    void shouldSetDocumentIdFromUrlForEngland() {
        // Given
        UUID expectedDocumentId = UUID.fromString("bf112cdf-76d7-4d15-bb92-cd7c3483a7ef");
        String documentUrl = "document URL";
        when(documentIdExtractor.extractDocumentId(documentUrl)).thenReturn(expectedDocumentId);

        PCSCase pcsCase = mock(PCSCase.class);

        AdditionalDocument additionalDocument = AdditionalDocument.builder()
            .document(Document.builder()
                          .url(documentUrl)
                          .filename("file-TENANCY_AGREEMENT")
                          .binaryUrl("bin-TENANCY_AGREEMENT")
                          .categoryId("cat-TENANCY_AGREEMENT")
                          .build())
            .documentTypeEngland(AdditionalDocumentTypeEngland.TENANCY_AGREEMENT)
            .build();

        when(pcsCase.getLegislativeCountry()).thenReturn(LegislativeCountry.ENGLAND);
        when(pcsCase.getAdditionalDocuments()).thenReturn(
            ListValueUtils.wrapListItems(List.of(additionalDocument))
        );

        // When
        underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        // Then
        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> capturedEntities = documentEntityListCaptor.getValue();

        assertThat(capturedEntities).hasSize(1);

        assertThat(capturedEntities.getFirst().getDocumentId()).isEqualTo(expectedDocumentId);
    }

    @Test
    void shouldSetDocumentIdFromUrlForWales() {
        UUID expectedDocumentId = UUID.fromString("bf112cdf-76d7-4d15-bb92-cd7c3483a7ef");
        String documentUrl = "document URL";
        when(documentIdExtractor.extractDocumentId(documentUrl)).thenReturn(expectedDocumentId);

        PCSCase pcsCase = mock(PCSCase.class);
        AdditionalDocument additionalDocument = AdditionalDocument.builder()
            .document(Document.builder()
                .url(documentUrl)
                .filename("file-OCCUPATION_LICENCE")
                .binaryUrl("bin-OCCUPATION_LICENCE")
                .categoryId("cat-OCCUPATION_LICENCE")
                .build())
            .documentTypeWales(AdditionalDocumentTypeWales.OCCUPATION_LICENCE)
            .build();

        when(pcsCase.getLegislativeCountry()).thenReturn(LegislativeCountry.WALES);
        when(pcsCase.getAdditionalDocuments()).thenReturn(
            ListValueUtils.wrapListItems(List.of(additionalDocument))
        );

        underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> capturedEntities = documentEntityListCaptor.getValue();

        assertThat(capturedEntities).hasSize(1);
        assertThat(capturedEntities.getFirst().getDocumentId()).isEqualTo(expectedDocumentId);
    }

    @Test
    void shouldSaveTwoAdditionalDocumentTypesForEngland() {
        // Given
        PCSCase pcsCase = mock(PCSCase.class);
        AdditionalDocument additionalDocument1 = AdditionalDocument.builder()
            .document(Document.builder()
                          .url("url-TENANCY_AGREEMENT-1/bf112cdf-76d7-4d15-bb92-cd7c3483a7ef")
                          .filename("file-TENANCY_AGREEMENT-1.pdf")
                          .binaryUrl("bin-TENANCY_AGREEMENT-1")
                          .categoryId("cat-TENANCY_AGREEMENT-1")
                          .build())
            .documentTypeEngland(AdditionalDocumentTypeEngland.TENANCY_AGREEMENT)
            .build();
        AdditionalDocument additionalDocument2 = AdditionalDocument.builder()
            .document(Document.builder()
                           .url("url-TENANCY_AGREEMENT-2/bf112cdf-76d7-4d15-bb92-cd7c3483a7ef")
                           .filename("file-TENANCY_AGREEMENT-2.pdf")
                           .binaryUrl("bin-TENANCY_AGREEMENT-2")
                           .categoryId("cat-TENANCY_AGREEMENT-2")
                           .build())
            .documentTypeEngland(AdditionalDocumentTypeEngland.TENANCY_AGREEMENT)
            .build();

        ListValue<AdditionalDocument> lv1 = ListValue.<AdditionalDocument>builder()
            .id("1").value(additionalDocument1).build();
        ListValue<AdditionalDocument> lv2 = ListValue.<AdditionalDocument>builder()
            .id("2").value(additionalDocument2).build();

        when(pcsCase.getLegislativeCountry()).thenReturn(LegislativeCountry.ENGLAND);
        when(pcsCase.getAdditionalDocuments()).thenReturn(List.of(lv1, lv2));

        // When
        underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        // Then
        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> capturedEntities = documentEntityListCaptor.getValue();

        assertThat(capturedEntities).hasSize(2);

        assertThat(capturedEntities)
            .extracting(DocumentEntity::getFileName)
            .containsExactlyInAnyOrder("file-TENANCY_AGREEMENT-1 - Claimant 1.pdf",
                    "file-TENANCY_AGREEMENT-2 - Claimant 1.pdf");

        assertThat(capturedEntities)
            .extracting(DocumentEntity::getType)
            .containsExactlyInAnyOrder(DocumentType.TENANCY_AGREEMENT, DocumentType.TENANCY_AGREEMENT);
    }

    @Test
    void shouldSaveTwoAdditionalDocumentTypesForWales() {
        PCSCase pcsCase = mock(PCSCase.class);
        AdditionalDocument additionalDocument1 = AdditionalDocument.builder()
            .document(Document.builder()
                .url("url-OCCUPATION_LICENCE-1/bf112cdf-76d7-4d15-bb92-cd7c3483a7ef")
                .filename("file-OCCUPATION_LICENCE-1.pdf")
                .binaryUrl("bin-OCCUPATION_LICENCE-1")
                .categoryId("cat-OCCUPATION_LICENCE-1")
                .build())
            .documentTypeWales(AdditionalDocumentTypeWales.OCCUPATION_LICENCE)
            .build();
        AdditionalDocument additionalDocument2 = AdditionalDocument.builder()
            .document(Document.builder()
                .url("url-OCCUPATION_LICENCE-2/bf112cdf-76d7-4d15-bb92-cd7c3483a7ef")
                .filename("file-OCCUPATION_LICENCE-2.pdf")
                .binaryUrl("bin-OCCUPATION_LICENCE-2")
                .categoryId("cat-OCCUPATION_LICENCE-2")
                .build())
            .documentTypeWales(AdditionalDocumentTypeWales.OCCUPATION_LICENCE)
            .build();

        when(pcsCase.getLegislativeCountry()).thenReturn(LegislativeCountry.WALES);
        when(pcsCase.getAdditionalDocuments()).thenReturn(List.of(
            ListValue.<AdditionalDocument>builder().id("1").value(additionalDocument1).build(),
            ListValue.<AdditionalDocument>builder().id("2").value(additionalDocument2).build()
        ));

        underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> capturedEntities = documentEntityListCaptor.getValue();

        assertThat(capturedEntities).hasSize(2);
        assertThat(capturedEntities)
            .extracting(DocumentEntity::getFileName)
            .containsExactlyInAnyOrder("file-OCCUPATION_LICENCE-1 - Claimant 1.pdf",
                "file-OCCUPATION_LICENCE-2 - Claimant 1.pdf");
        assertThat(capturedEntities)
            .extracting(DocumentEntity::getType)
            .containsExactlyInAnyOrder(DocumentType.OCCUPATION_LICENCE, DocumentType.OCCUPATION_LICENCE);
    }

    @Test
    void shouldMapAdditionalDocumentType() {
        // Given
        PCSCase pcsCase = mock(PCSCase.class);

        AdditionalDocument additionalDocument = AdditionalDocument.builder()
                .document(Document.builder()
                        .filename("userEnteredDetails.pdf")
                        .uploadTimestamp(LocalDateTime.now())
                        .url("https://host/" + UUID.randomUUID())
                        .binaryUrl("someUrl")
                        .categoryId("uploaded-category")
                        .build())
                .documentTypeWales(AdditionalDocumentTypeWales.OCCUPATION_LICENCE)
                .build();

        when(pcsCase.getLegislativeCountry()).thenReturn(LegislativeCountry.WALES);
        when(pcsCase.getAdditionalDocuments()).thenReturn(List.of(
                ListValue.<AdditionalDocument>builder().value(additionalDocument).build()
        ));

        // When
        underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        // Then
        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> capturedEntities = documentEntityListCaptor.getValue();

        assertThat(capturedEntities)
                .extracting(DocumentEntity::getType)
                .containsExactly(DocumentType.OCCUPATION_LICENCE);
    }

    @ParameterizedTest
    @EnumSource(AdditionalDocumentTypeEngland.class)
    void shouldMapAllAdditionalDocumentTypesForEngland(AdditionalDocumentTypeEngland additionalDocumentType) {
        PCSCase pcsCase = mock(PCSCase.class);
        AdditionalDocument additionalDocument = AdditionalDocument.builder()
            .document(Document.builder()
                    .filename("userEnteredDetails.pdf")
                    .uploadTimestamp(LocalDateTime.now())
                    .url("https://host/" + UUID.randomUUID())
                    .binaryUrl("someUrl")
                    .categoryId("uploaded-category")
                    .build())
            .documentTypeEngland(additionalDocumentType)
            .build();

        when(pcsCase.getLegislativeCountry()).thenReturn(LegislativeCountry.ENGLAND);
        when(pcsCase.getAdditionalDocuments()).thenReturn(List.of(
            ListValue.<AdditionalDocument>builder().value(additionalDocument).build()
        ));

        // When
        underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        // Then
        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> capturedEntities = documentEntityListCaptor.getValue();

        // Assert
        assertThat(capturedEntities)
            .extracting(DocumentEntity::getType)
            .containsExactly(DocumentType.valueOf(additionalDocumentType.name()));
    }

    @ParameterizedTest
    @EnumSource(AdditionalDocumentTypeWales.class)
    void shouldMapAllAdditionalDocumentTypesForWales(AdditionalDocumentTypeWales additionalDocumentType) {
        PCSCase pcsCase = mock(PCSCase.class);
        AdditionalDocument additionalDocument = AdditionalDocument.builder()
            .document(Document.builder()
                .filename("userEnteredDetails.pdf")
                .uploadTimestamp(LocalDateTime.now())
                .url("https://host/" + UUID.randomUUID())
                .binaryUrl("someUrl")
                .categoryId("uploaded-category")
                .build())
            .documentTypeWales(additionalDocumentType)
            .build();

        when(pcsCase.getLegislativeCountry()).thenReturn(LegislativeCountry.WALES);
        when(pcsCase.getAdditionalDocuments()).thenReturn(List.of(
            ListValue.<AdditionalDocument>builder().value(additionalDocument).build()
        ));

        underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> capturedEntities = documentEntityListCaptor.getValue();

        assertThat(capturedEntities)
            .extracting(DocumentEntity::getType)
            .containsExactly(DocumentType.valueOf(additionalDocumentType.name()));
    }

    @Test
    void shouldMapAdditionalDocumentsWhenPresentForEngland() {
        PCSCase pcsCase = mock(PCSCase.class);
        AdditionalDocument additionalDocument = AdditionalDocument.builder()
            .document(Document.builder()
                .filename("legacy-user-entered-details.pdf")
                .uploadTimestamp(LocalDateTime.now())
                .url("https://host/" + UUID.randomUUID())
                .binaryUrl("someUrl")
                .categoryId("uploaded-category")
                .build())
            .documentTypeEngland(AdditionalDocumentTypeEngland.TENANCY_AGREEMENT)
            .description("Legacy tenancy agreement")
            .build();

        when(pcsCase.getLegislativeCountry()).thenReturn(LegislativeCountry.ENGLAND);
        when(pcsCase.getAdditionalDocuments()).thenReturn(List.of(
            ListValue.<AdditionalDocument>builder().value(additionalDocument).build()
        ));

        underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> capturedEntities = documentEntityListCaptor.getValue();

        assertThat(capturedEntities)
            .extracting(DocumentEntity::getType)
            .containsExactly(DocumentType.TENANCY_AGREEMENT);
        assertThat(capturedEntities)
            .extracting(DocumentEntity::getDescription)
            .containsExactly("Legacy tenancy agreement");
    }

    @Test
    void shouldMapAdditionalDocumentsWhenPresentForWales() {
        PCSCase pcsCase = mock(PCSCase.class);
        AdditionalDocument additionalDocument = AdditionalDocument.builder()
            .document(Document.builder()
                .filename("legacy-user-entered-details.pdf")
                .uploadTimestamp(LocalDateTime.now())
                .url("https://host/" + UUID.randomUUID())
                .binaryUrl("someUrl")
                .categoryId("uploaded-category")
                .build())
            .documentTypeWales(AdditionalDocumentTypeWales.OCCUPATION_LICENCE)
            .description("Legacy tenancy agreement")
            .build();

        when(pcsCase.getLegislativeCountry()).thenReturn(LegislativeCountry.WALES);
        when(pcsCase.getAdditionalDocuments()).thenReturn(List.of(
            ListValue.<AdditionalDocument>builder().value(additionalDocument).build()
        ));

        underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> capturedEntities = documentEntityListCaptor.getValue();

        assertThat(capturedEntities)
            .extracting(DocumentEntity::getType)
            .containsExactly(DocumentType.OCCUPATION_LICENCE);
        assertThat(capturedEntities)
            .extracting(DocumentEntity::getDescription)
            .containsExactly("Legacy tenancy agreement");
    }

    @Test
    void shouldMapLegacyAdditionalDocumentsWhenPresentForEngland() {
        PCSCase pcsCase = mock(PCSCase.class);
        AdditionalDocument additionalDocument = AdditionalDocument.builder()
            .document(Document.builder()
                .filename("legacy-user-entered-details.pdf")
                .url("https://host/" + UUID.randomUUID())
                .build())
            .documentType(new DynamicList(
                new DynamicListElement(UUID.randomUUID(), "Tenancy agreement"),
                List.of()
            ))
            .description("Legacy tenancy agreement")
            .build();

        when(pcsCase.getLegislativeCountry()).thenReturn(LegislativeCountry.ENGLAND);
        when(pcsCase.getAdditionalDocuments()).thenReturn(List.of(
            ListValue.<AdditionalDocument>builder().value(additionalDocument).build()
        ));
        when(documentTypeMapper.mapToDocumentType(AdditionalDocumentType.TENANCY_AGREEMENT))
            .thenReturn(DocumentType.TENANCY_AGREEMENT);

        underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        verify(documentTypeMapper).mapToDocumentType(AdditionalDocumentType.TENANCY_AGREEMENT);
        assertThat(documentEntityListCaptor.getValue())
            .extracting(DocumentEntity::getType)
            .containsExactly(DocumentType.TENANCY_AGREEMENT);
    }

    @Test
    void shouldMapLegacyAdditionalDocumentsWhenPresentForWales() {
        PCSCase pcsCase = mock(PCSCase.class);
        AdditionalDocument additionalDocument = AdditionalDocument.builder()
            .document(Document.builder()
                .filename("legacy-user-entered-details.pdf")
                .url("https://host/" + UUID.randomUUID())
                .build())
            .documentType(new DynamicList(
                new DynamicListElement(UUID.randomUUID(), "Occupation contract or licence"),
                List.of()
            ))
            .description("Legacy occupation contract")
            .build();

        when(pcsCase.getLegislativeCountry()).thenReturn(LegislativeCountry.WALES);
        when(pcsCase.getAdditionalDocuments()).thenReturn(List.of(
            ListValue.<AdditionalDocument>builder().value(additionalDocument).build()
        ));
        when(documentTypeMapper.mapToDocumentType(AdditionalDocumentType.OCCUPATION_LICENCE))
            .thenReturn(DocumentType.OCCUPATION_LICENCE);

        underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        verify(documentTypeMapper).mapToDocumentType(AdditionalDocumentType.OCCUPATION_LICENCE);
        assertThat(documentEntityListCaptor.getValue())
            .extracting(DocumentEntity::getType)
            .containsExactly(DocumentType.OCCUPATION_LICENCE);
    }



    @Test
    void shouldMapAdditionalDocumentsToCaseFileCategoriesForEngland() {
        PCSCase pcsCase = mock(PCSCase.class);
        AdditionalDocument additionalDocument = AdditionalDocument.builder()
            .document(Document.builder()
                        .url("https://host/" + UUID.randomUUID())
                        .filename("filename.txt")
                        .categoryId("uploaded-category")
                        .build())
            .documentTypeEngland(AdditionalDocumentTypeEngland.TENANCY_AGREEMENT)
            .build();

        when(pcsCase.getLegislativeCountry()).thenReturn(LegislativeCountry.ENGLAND);
        when(pcsCase.getAdditionalDocuments()).thenReturn(List.of(
            ListValue.<AdditionalDocument>builder().value(additionalDocument).build()
        ));

        // When
        underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        // Then
        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> capturedEntities = documentEntityListCaptor.getValue();

        assertThat(capturedEntities)
            .extracting(DocumentEntity::getCategoryId)
            .containsExactly(CaseFileCategory.PROPERTY_DOCUMENTS.getId());
    }

    @Test
    void shouldMapAdditionalDocumentsToCaseFileCategoriesForWales() {
        PCSCase pcsCase = mock(PCSCase.class);
        AdditionalDocument additionalDocument = AdditionalDocument.builder()
            .document(Document.builder()
                .url("https://host/" + UUID.randomUUID())
                .filename("filename.txt")
                .categoryId("uploaded-category")
                .build())
            .documentTypeWales(AdditionalDocumentTypeWales.OCCUPATION_LICENCE)
            .build();

        when(pcsCase.getLegislativeCountry()).thenReturn(LegislativeCountry.WALES);
        when(pcsCase.getAdditionalDocuments()).thenReturn(List.of(
            ListValue.<AdditionalDocument>builder().value(additionalDocument).build()
        ));

        underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> capturedEntities = documentEntityListCaptor.getValue();

        assertThat(capturedEntities)
            .extracting(DocumentEntity::getCategoryId)
            .containsExactly(CaseFileCategory.PROPERTY_DOCUMENTS.getId());
    }

    @ParameterizedTest
    @MethodSource("documentCategoryScenarios")
    void shouldMapAdditionalDocumentsToCaseFileCategories(DocumentType documentType,
                                                          String expectedCategoryId) {
        // Given
        PCSCase pcsCase = mock(PCSCase.class);

        AdditionalDocument additionalDocument = AdditionalDocument.builder()
            .document(Document.builder()
                        .url("https://host/" + UUID.randomUUID())
                        .filename("filename.txt")
                        .categoryId("uploaded-category")
                        .build())
            .documentTypeEngland(AdditionalDocumentTypeEngland.valueOf(documentType.name()))
            .build();

        when(pcsCase.getLegislativeCountry()).thenReturn(LegislativeCountry.ENGLAND);
        when(pcsCase.getAdditionalDocuments()).thenReturn(List.of(
            ListValue.<AdditionalDocument>builder().value(additionalDocument).build()
        ));

        // When
        underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        // Then
        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> capturedEntities = documentEntityListCaptor.getValue();

        assertThat(capturedEntities)
            .extracting(DocumentEntity::getCategoryId)
            .containsExactly(expectedCategoryId);

    }

    @Test
    void shouldReturnUncategorisedCategoryIdWhenAdditionalDocumentTypeIsNull() {
        PCSCase pcsCase = mock(PCSCase.class);
        AdditionalDocument additionalDocument = AdditionalDocument.builder()
            .document(Document.builder()
                .url("https://host/" + UUID.randomUUID())
                .filename("filename.txt")
                .categoryId("uploaded-category")
                .build())
            .documentType(null)
            .build();

        when(pcsCase.getLegislativeCountry()).thenReturn(LegislativeCountry.ENGLAND);
        when(pcsCase.getAdditionalDocuments()).thenReturn(List.of(
            ListValue.<AdditionalDocument>builder().value(additionalDocument).build()
        ));

        underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> capturedEntities = documentEntityListCaptor.getValue();

        assertThat(capturedEntities).hasSize(1);
        assertThat(capturedEntities.getFirst().getType()).isNull();
        assertThat(capturedEntities.getFirst().getCategoryId())
            .isEqualTo(CaseFileCategory.UNCATEGORISED_DOCUMENTS.getId());
    }

    @Test
    void shouldSaveRentStatementDocuments() {
        // Given
        PCSCase pcsCase = mock(PCSCase.class);
        Document doc = Document.builder()
            .url("url1/bf112cdf-76d7-4d15-bb92-cd7c3483a7ef")
            .filename("file1.pdf")
            .binaryUrl("bin1")
            .categoryId("cat1")
            .build();

        RentArrearsSection rentArrearsSection =  RentArrearsSection.builder()
            .statementDocuments(List.of(ListValue.<Document>builder().id("1").value(doc).build()))
            .build();

        when(pcsCase.getRentArrears()).thenReturn(rentArrearsSection);

        // When
        underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        // Then
        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> entities = documentEntityListCaptor.getValue();
        assertThat(entities).hasSize(1);
        DocumentEntity entity = entities.getFirst();
        assertThat(entity.getType()).isEqualTo(DocumentType.RENT_STATEMENT);
        assertThat(entity.getFileName()).isEqualTo("file1 - Claimant 1.pdf");
        assertThat(entity.getCategoryId()).isEqualTo(CaseFileCategory.PROPERTY_DOCUMENTS.getId());
    }

    @Test
    void shouldSaveTenancyLicenceDocuments() {
        // Given
        PCSCase pcsCase = mock(PCSCase.class);
        Document doc = Document.builder()
            .url("url2/bf112cdf-76d7-4d15-bb92-cd7c3483a7ef")
            .filename("file2.txt")
            .binaryUrl("bin2")
            .categoryId("cat2")
            .build();

        TenancyLicenceDetails tenancyLicenceDetails = TenancyLicenceDetails.builder()
            .tenancyLicenceDocuments(List.of(ListValue.<Document>builder().id("1").value(doc).build()))
            .build();

        when(pcsCase.getTenancyLicenceDetails()).thenReturn(tenancyLicenceDetails);

        // When
        underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        // Then
        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> entities = documentEntityListCaptor.getValue();
        assertThat(entities).hasSize(1);
        DocumentEntity entity = entities.getFirst();
        assertThat(entity.getType()).isEqualTo(DocumentType.TENANCY_AGREEMENT);
        assertThat(entity.getFileName()).isEqualTo("file2 - Claimant 1.txt");
        assertThat(entity.getCategoryId()).isEqualTo(CaseFileCategory.PROPERTY_DOCUMENTS.getId());
    }

    @Test
    void shouldSaveOccupationLicenceDocuments() {
        // Given
        PCSCase pcsCase = mock(PCSCase.class);

        Document doc = Document.builder()
            .url("url3/bf112cdf-76d7-4d15-bb92-cd7c3483a7ef")
            .filename("file3.pdf")
            .binaryUrl("bin3")
            .categoryId("cat3")
            .build();

        OccupationLicenceDetailsWales occupationLicenceDetails = OccupationLicenceDetailsWales.builder()
            .licenceDocuments(List.of(ListValue.<Document>builder().id("1").value(doc).build()))
            .build();

        when(pcsCase.getOccupationLicenceDetailsWales()).thenReturn(occupationLicenceDetails);

        // When
        underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        // Then
        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> entities = documentEntityListCaptor.getValue();
        assertThat(entities).hasSize(1);
        DocumentEntity entity = entities.getFirst();
        assertThat(entity.getType()).isEqualTo(DocumentType.OCCUPATION_LICENCE);
        assertThat(entity.getFileName()).isEqualTo("file3 - Claimant 1.pdf");
        assertThat(entity.getCategoryId()).isEqualTo(CaseFileCategory.PROPERTY_DOCUMENTS.getId());
    }

    @Test
    void shouldSaveNoticeServedDocuments() {
        // Given
        PCSCase pcsCase = mock(PCSCase.class);

        Document doc = Document.builder()
            .url("url4/bf112cdf-76d7-4d15-bb92-cd7c3483a7ef")
            .filename("file4.pdf")
            .binaryUrl("bin4")
            .categoryId("cat4")
            .build();

        NoticeServedDetails noticeServedDetails = NoticeServedDetails.builder()
            .documents(List.of(ListValue.<Document>builder().id("1").value(doc).build()))
            .build();

        when(pcsCase.getNoticeServedDetails()).thenReturn(noticeServedDetails);

        // When
        underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        // Then
        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> entities = documentEntityListCaptor.getValue();
        assertThat(entities).hasSize(1);
        DocumentEntity entity = entities.getFirst();
        assertThat(entity.getType()).isEqualTo(DocumentType.POSSESSION_NOTICE);
        assertThat(entity.getFileName()).isEqualTo("file4 - Claimant 1.pdf");
        assertThat(entity.getCategoryId()).isEqualTo(CaseFileCategory.PROPERTY_DOCUMENTS.getId());
    }

    @ParameterizedTest
    @MethodSource("requiredDocumentsWalesScenarios")
    void shouldSaveRequiredDocumentsWales(DocumentType expectedDocumentType) {
        // Given
        PCSCase pcsCase = mock(PCSCase.class);

        Document doc = Document.builder()
            .url("url4/bf112cdf-76d7-4d15-bb92-cd7c3483a7ef")
            .filename("file4")
            .binaryUrl("bin4")
            .categoryId("cat4")
            .build();

        List<ListValue<Document>> documents = List.of(ListValue.<Document>builder().id("1").value(doc).build());
        WalesDocuments walesDocuments = buildRequiredDocumentsWales(expectedDocumentType, documents);

        when(pcsCase.getRequiredDocumentsWales()).thenReturn(walesDocuments);

        // When
        underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        // Then
        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> entities = documentEntityListCaptor.getValue();
        assertThat(entities).hasSize(1);
        DocumentEntity entity = entities.getFirst();
        assertThat(entity.getType()).isEqualTo(expectedDocumentType);
        assertThat(entity.getFileName()).isEqualTo("file4 - Claimant 1.");
        assertThat(entity.getCategoryId()).isEqualTo(CaseFileCategory.PROPERTY_DOCUMENTS.getId());
    }

    @Test
    void shouldReturnEmptyListIfNoDocuments() {
        // Given
        PCSCase pcsCase = mock(PCSCase.class);

        // When
        List<DocumentEntity> entities = underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        // Then
        assertThat(entities).isEmpty();
        verify(documentRepository, never()).saveAll(anyList());
    }

    @Test
    void shouldReturnEmptyListWhenAdditionalDocumentsIsEmpty() {
        PCSCase pcsCase = mock(PCSCase.class);

        when(pcsCase.getAdditionalDocuments()).thenReturn(Collections.emptyList());

        List<DocumentEntity> entities = underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        assertThat(entities).isEmpty();
        verify(documentRepository, never()).saveAll(anyList());
    }


    @ParameterizedTest
    @EnumSource(EvidenceDocumentType.class)
    void shouldMapAllEvidenceDocumentTypes(EvidenceDocumentType evidenceDocumentType) {
        // Given
        EvidenceOfDefendants evidenceDocument = EvidenceOfDefendants.builder()
                .document(Document.builder()
                        .url("url-WITNESS_STATEMENT/bf112cdf-76d7-4d15-bb92-cd7c3483a7ef")
                        .filename("file-WITNESS_STATEMENT")
                        .binaryUrl("bin-WITNESS_STATEMENT")
                        .categoryId("cat-WITNESS_STATEMENT")
                        .build())
                .documentType(evidenceDocumentType)
                .build();

        List<ListValue<EvidenceOfDefendants>> evidenceDocuments =
                List.of(ListValue.<EvidenceOfDefendants>builder()
                        .id("1").value(evidenceDocument).build());

        EnforcementOrder enforcementOrder = EnforcementOrder.builder()
                .warrantOfRestitutionDetails(WarrantOfRestitutionDetails.builder()
                        .additionalDocuments(evidenceDocuments)
                        .build())
                .build();

        // When
        underTest.createAllDocuments(enforcementOrder, new PcsCaseEntity());

        // Then
        DocumentType expectedDocumentType = DocumentType.valueOf(evidenceDocumentType.name());

        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> capturedEntities = documentEntityListCaptor.getValue();

        assertThat(capturedEntities)
                .extracting(DocumentEntity::getType)
                .containsExactly(expectedDocumentType);
    }

    @Test
    void shouldPersistNullCategoryForPoliceReportEvidenceDocuments() {
        EvidenceOfDefendants evidenceDocument = EvidenceOfDefendants.builder()
            .document(Document.builder()
                .url("url-POLICE_REPORT")
                .filename("file-POLICE_REPORT")
                .binaryUrl("bin-POLICE_REPORT")
                .build())
            .documentType(EvidenceDocumentType.POLICE_REPORT)
            .build();

        EnforcementOrder enforcementOrder = EnforcementOrder.builder()
            .warrantOfRestitutionDetails(WarrantOfRestitutionDetails.builder()
                .additionalDocuments(List.of(ListValue.<EvidenceOfDefendants>builder()
                    .id("1")
                    .value(evidenceDocument)
                    .build()))
                .build())
            .build();

        underTest.createAllDocuments(enforcementOrder, new PcsCaseEntity());

        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> capturedEntities = documentEntityListCaptor.getValue();

        assertThat(capturedEntities).hasSize(1);
        assertThat(capturedEntities.getFirst().getCategoryId())
            .isEqualTo(CaseFileCategory.UNCATEGORISED_DOCUMENTS.getId());
    }

    @Test
    void shouldHandleEmptyEvidenceDocument() {
        List<ListValue<EvidenceOfDefendants>> evidenceDocuments =
                new ArrayList<>();
        EnforcementOrder enforcementOrder = EnforcementOrder.builder()
                .warrantOfRestitutionDetails(WarrantOfRestitutionDetails.builder()
                        .additionalDocuments(evidenceDocuments)
                        .build())
                .build();
        when(documentRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        // When
        List<DocumentEntity> entities = underTest.createAllDocuments(enforcementOrder, new PcsCaseEntity());

        // Then
        assertThat(entities).isEmpty();
        verify(documentRepository).saveAll(List.of());
    }

    @Nested
    @DisplayName("Payments statement document tests")
    class PaymentsStatementDocumentTests {

        @Test
        void shouldCreateDocumentEntityForPaymentsStatementDocument() {
            // Given
            UUID documentId = UUID.fromString("bf112cdf-76d7-4d15-bb92-cd7c3483a7ef");
            String documentUrl = "http://dm-store/documents/" + documentId;
            when(documentIdExtractor.extractDocumentId(documentUrl)).thenReturn(documentId);
            when(documentTypeMapper.mapToDocumentType(PaymentsStatementDocumentType.RENT_STATEMENT))
                .thenReturn(DocumentType.RENT_STATEMENT);
            when(documentRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

            List<ListValue<PaymentsStatementDocument>> documents = List.of(paymentsStatementDocument(
                PaymentsStatementDocumentType.RENT_STATEMENT, documentUrl, "Payments statement"));

            // When
            List<DocumentEntity> result = underTest.createPaymentsStatementDocuments(documents, pcsCaseEntity);

            // Then
            verify(documentRepository).saveAll(documentEntityListCaptor.capture());
            List<DocumentEntity> savedEntities = documentEntityListCaptor.getValue();
            assertThat(result).isEqualTo(savedEntities);
            assertThat(savedEntities).hasSize(1);

            DocumentEntity entity = savedEntities.getFirst();
            assertThat(entity.getUrl()).isEqualTo(documentUrl);
            assertThat(entity.getDocumentId()).isEqualTo(documentId);
            assertThat(entity.getFileName()).isEqualTo("statement.pdf");
            assertThat(entity.getBinaryUrl()).isEqualTo(documentUrl + "/binary");
            assertThat(entity.getType()).isEqualTo(DocumentType.RENT_STATEMENT);
            assertThat(entity.getDescription()).isEqualTo("Payments statement");
            assertThat(entity.getCategoryId()).isEqualTo(CaseFileCategory.ENFORCEMENT.getId());
            assertThat(entity.getPcsCase()).isSameAs(pcsCaseEntity);
        }

        @Test
        void shouldPutOtherPaymentsStatementDocumentInEnforcementFolder() {
            // Given
            when(documentTypeMapper.mapToDocumentType(PaymentsStatementDocumentType.OTHER))
                .thenReturn(DocumentType.OTHER);

            List<ListValue<PaymentsStatementDocument>> documents = List.of(paymentsStatementDocument(
                PaymentsStatementDocumentType.OTHER, "http://dm-store/documents/other", null));

            // When
            underTest.createPaymentsStatementDocuments(documents, pcsCaseEntity);

            // Then
            verify(documentRepository).saveAll(documentEntityListCaptor.capture());
            DocumentEntity entity = documentEntityListCaptor.getValue().getFirst();
            assertThat(entity.getType()).isEqualTo(DocumentType.OTHER);
            assertThat(entity.getDescription()).isNull();
            assertThat(entity.getCategoryId()).isEqualTo(CaseFileCategory.ENFORCEMENT.getId());
        }

        @ParameterizedTest
        @NullAndEmptySource
        void shouldSaveNothingWhenNoPaymentsStatementDocumentsUploaded(
            List<ListValue<PaymentsStatementDocument>> documents) {
            // When
            List<DocumentEntity> result = underTest.createPaymentsStatementDocuments(documents, pcsCaseEntity);

            // Then
            assertThat(result).isEmpty();
            verifyNoInteractions(documentRepository, documentTypeMapper);
        }

        @Test
        void shouldLinkPaymentsStatementDocumentsToCaseBeforeSaving() {
            // Given
            when(documentRepository.saveAll(anyList())).thenAnswer(invocation -> {
                List<DocumentEntity> toSave = invocation.getArgument(0);
                assertThat(toSave).allSatisfy(entity -> assertThat(entity.getPcsCase()).isSameAs(pcsCaseEntity));
                return toSave;
            });

            List<ListValue<PaymentsStatementDocument>> documents = List.of(
                paymentsStatementDocument(PaymentsStatementDocumentType.RENT_STATEMENT,
                                          "http://dm-store/documents/one", null),
                paymentsStatementDocument(PaymentsStatementDocumentType.OTHER,
                                          "http://dm-store/documents/two", null));

            // When
            List<DocumentEntity> result = underTest.createPaymentsStatementDocuments(documents, pcsCaseEntity);

            // Then
            verify(documentRepository).saveAll(anyList());
            assertThat(result).hasSize(2);
        }

        private ListValue<PaymentsStatementDocument> paymentsStatementDocument(
            PaymentsStatementDocumentType documentType, String url, String description) {

            return ListValue.<PaymentsStatementDocument>builder()
                .id(UUID.randomUUID().toString())
                .value(PaymentsStatementDocument.builder()
                           .documentType(documentType)
                           .description(description)
                           .document(Document.builder()
                                         .url(url)
                                         .binaryUrl(url + "/binary")
                                         .filename("statement.pdf")
                                         .build())
                           .build())
                .build();
        }
    }

    @Test
    void shouldSaveDescriptionForAdditionalDocumentsForEngland() {
        PCSCase pcsCase = mock(PCSCase.class);

        String description = "A short description";

        AdditionalDocument additionalDocument = AdditionalDocument.builder()
                .document(Document.builder()
                        .filename("witness1.pdf")
                        .binaryUrl("someUrl")
                        .url("https://host/" + UUID.randomUUID())
                        .categoryId("cat1")
                        .uploadTimestamp(LocalDateTime.now())
                        .build())
                .documentTypeEngland(AdditionalDocumentTypeEngland.TENANCY_AGREEMENT)
                .description(description)
                .build();

        when(pcsCase.getLegislativeCountry()).thenReturn(LegislativeCountry.ENGLAND);
        when(pcsCase.getAdditionalDocuments()).thenReturn(List.of(
                ListValue.<AdditionalDocument>builder().value(additionalDocument).build()
        ));

        // When
        underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        // Then
        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> capturedEntities = documentEntityListCaptor.getValue();

        assertThat(capturedEntities)
                .extracting(DocumentEntity::getType)
                .containsExactly(DocumentType.TENANCY_AGREEMENT);

        assertThat(capturedEntities)
                .extracting(DocumentEntity::getDescription)
                .containsExactly(description);
    }

    @Test
    void shouldSaveDescriptionForAdditionalDocumentsForWales() {
        PCSCase pcsCase = mock(PCSCase.class);
        String description = "A short description";

        AdditionalDocument additionalDocument = AdditionalDocument.builder()
                .document(Document.builder()
                        .filename("witness1.pdf")
                        .binaryUrl("someUrl")
                        .url("https://host/" + UUID.randomUUID())
                        .categoryId("cat1")
                        .uploadTimestamp(LocalDateTime.now())
                        .build())
                .documentTypeWales(AdditionalDocumentTypeWales.OCCUPATION_LICENCE)
                .description(description)
                .build();

        when(pcsCase.getLegislativeCountry()).thenReturn(LegislativeCountry.WALES);
        when(pcsCase.getAdditionalDocuments()).thenReturn(List.of(
                ListValue.<AdditionalDocument>builder().value(additionalDocument).build()
        ));

        underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> capturedEntities = documentEntityListCaptor.getValue();

        assertThat(capturedEntities)
                .extracting(DocumentEntity::getType)
                .containsExactly(DocumentType.OCCUPATION_LICENCE);

        assertThat(capturedEntities)
                .extracting(DocumentEntity::getDescription)
                .containsExactly(description);
    }

    @Test
    void shouldConvertEmptyDescriptionToNullForEngland() {
        PCSCase pcsCase = mock(PCSCase.class);

        AdditionalDocument additionalDocument = AdditionalDocument.builder()
                .document(Document.builder()
                        .url("url1/bf112cdf-76d7-4d15-bb92-cd7c3483a7ef")
                        .filename("file1")
                        .binaryUrl("bin1")
                        .categoryId("cat1")
                        .build())
                .documentTypeEngland(AdditionalDocumentTypeEngland.TENANCY_AGREEMENT)
                .description("")
                .build();

        when(pcsCase.getLegislativeCountry()).thenReturn(LegislativeCountry.ENGLAND);
        when(pcsCase.getAdditionalDocuments()).thenReturn(List.of(
                ListValue.<AdditionalDocument>builder().value(additionalDocument).build()
        ));

        // When
        underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        // Then
        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> capturedEntities = documentEntityListCaptor.getValue();

        assertThat(capturedEntities).hasSize(1);
        assertThat(capturedEntities.getFirst().getDescription()).isNull();
    }

    @Test
    void shouldConvertEmptyDescriptionToNullForWales() {
        PCSCase pcsCase = mock(PCSCase.class);

        AdditionalDocument additionalDocument = AdditionalDocument.builder()
                .document(Document.builder()
                        .url("url1/bf112cdf-76d7-4d15-bb92-cd7c3483a7ef")
                        .filename("file1")
                        .binaryUrl("bin1")
                        .categoryId("cat1")
                        .build())
                .documentTypeWales(AdditionalDocumentTypeWales.OCCUPATION_LICENCE)
                .description("")
                .build();

        when(pcsCase.getLegislativeCountry()).thenReturn(LegislativeCountry.WALES);
        when(pcsCase.getAdditionalDocuments()).thenReturn(List.of(
                ListValue.<AdditionalDocument>builder().value(additionalDocument).build()
        ));

        underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> capturedEntities = documentEntityListCaptor.getValue();

        assertThat(capturedEntities).hasSize(1);
        assertThat(capturedEntities.getFirst().getDescription()).isNull();
    }

    @Test
    void shouldFilterOutNullValuesFromListValueDocuments() {
        // Given
        PCSCase pcsCase = mock(PCSCase.class);

        Document validDoc = Document.builder()
                .url("url1/bf112cdf-76d7-4d15-bb92-cd7c3483a7ef")
                .filename("file1.txt")
                .binaryUrl("bin1")
                .categoryId("cat1")
                .build();

        List<ListValue<Document>> docsWithNull = List.of(
                ListValue.<Document>builder().id("1").value(validDoc).build(),
                ListValue.<Document>builder().id("2").value(null).build()
        );

        RentArrearsSection rentArrearsSection = RentArrearsSection.builder()
                .statementDocuments(docsWithNull)
                .build();

        when(pcsCase.getRentArrears()).thenReturn(rentArrearsSection);

        // When
        underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        // Then
        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> entities = documentEntityListCaptor.getValue();
        assertThat(entities).hasSize(1);
        assertThat(entities.getFirst().getFileName()).isEqualTo("file1 - Claimant 1.txt");
    }

    @Test
    void shouldSaveMultipleDocumentTypesInSingleCall() {
        // Given
        PCSCase pcsCase = mock(PCSCase.class);

        Document rentDoc = Document.builder()
            .url("url-rent/bf112cdf-76d7-4d15-bb92-cd7c3483a7ef").filename("file-rent.pdf")
            .binaryUrl("bin-rent").categoryId("cat-rent").build();
        Document tenancyDoc = Document.builder()
            .url("url-tenancy/bf112cdf-76d7-4d15-bb92-cd7c3483a7ef").filename("file-tenancy.pdf")
            .binaryUrl("bin-tenancy").categoryId("cat-tenancy").build();
        Document noticeDoc = Document.builder()
            .url("url-notice/bf112cdf-76d7-4d15-bb92-cd7c3483a7ef").filename("file-notice.pdf")
            .binaryUrl("bin-notice").categoryId("cat-notice").build();

        when(pcsCase.getRentArrears()).thenReturn(RentArrearsSection.builder()
                .statementDocuments(List.of(ListValue.<Document>builder().id("1").value(rentDoc).build()))
                .build());
        when(pcsCase.getTenancyLicenceDetails()).thenReturn(TenancyLicenceDetails.builder()
                .tenancyLicenceDocuments(List.of(ListValue.<Document>builder().id("2").value(tenancyDoc).build()))
                .build());
        when(pcsCase.getNoticeServedDetails()).thenReturn(NoticeServedDetails.builder()
                .documents(List.of(ListValue.<Document>builder().id("3").value(noticeDoc).build()))
                .build());

        // When
        underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        // Then
        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> entities = documentEntityListCaptor.getValue();
        assertThat(entities).hasSize(3);

        assertThat(entities)
            .extracting(DocumentEntity::getType)
            .containsExactlyInAnyOrder(
                DocumentType.RENT_STATEMENT,
                DocumentType.TENANCY_AGREEMENT,
                DocumentType.POSSESSION_NOTICE
            );

        assertThat(entities)
            .extracting(DocumentEntity::getFileName)
                .containsExactlyInAnyOrder("file-rent - Claimant 1.pdf", "file-tenancy - Claimant 1.pdf",
                        "file-notice - Claimant 1.pdf");
    }

    @Test
    void shouldAllowNullDescriptionForDocumentsOtherThanAdditionalDocuments() {
        // Given
        PCSCase pcsCase = mock(PCSCase.class);

        Document doc = Document.builder()
            .filename("filename.txt")
            .url("https://host/" + UUID.randomUUID())
            .build();

        NoticeServedDetails noticeServedDetails = NoticeServedDetails.builder()
                .documents(List.of(ListValue.<Document>builder().id("1").value(doc).build()))
                .build();

        when(pcsCase.getNoticeServedDetails()).thenReturn(noticeServedDetails);

        // When
        underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        // Then
        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> entities = documentEntityListCaptor.getValue();
        DocumentEntity entity = entities.getFirst();
        assertThat(entity.getDescription()).isNull();
    }

    @Test
    void shouldChangeFileNameForClaimDocuments() {
        // Given
        PCSCase pcsCase = mock(PCSCase.class);

        Document doc = Document.builder()
                .filename("filename.txt")
                .url("https://host/" + UUID.randomUUID())
                .build();

        NoticeServedDetails noticeServedDetails = NoticeServedDetails.builder()
                .documents(List.of(ListValue.<Document>builder().id("1").value(doc).build()))
                .build();

        when(pcsCase.getNoticeServedDetails()).thenReturn(noticeServedDetails);

        // When
        underTest.createAllDocuments(pcsCase, new PcsCaseEntity());

        // Then
        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> capturedEntities = documentEntityListCaptor.getValue();

        assertThat(capturedEntities).hasSize(1);
        assertThat(capturedEntities.getFirst().getFileName())
                .isEqualTo("filename - Claimant 1.txt");
    }

    @Test
    void shouldSaveDefendantEvidenceDocuments() {
        // Given
        DefendantResponseEntity response = mock(DefendantResponseEntity.class);
        PartyEntity party = mock(PartyEntity.class);
        when(response.getId()).thenReturn(1);
        setUpDefendantParty(pcsCaseEntity, party, 2);

        UploadedDocument defDoc1 = UploadedDocument.builder()
            .document(Document.builder()
                .url("url1").filename("file1.pdf").binaryUrl("bin1").categoryId("cat1").build())
            .contentType("application/pdf")
            .sizeInBytes(135529L)
            .build();

        UploadedDocument defDoc2 = UploadedDocument.builder()
            .document(Document.builder()
                .url("url2").filename("file2.xlsx").binaryUrl("bin2").categoryId("cat2").build())
            .contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
            .sizeInBytes(26033L)
            .build();

        List<ListValue<UploadedDocument>> uploadedDocs = List.of(
            ListValue.<UploadedDocument>builder().id("1").value(defDoc1).build(),
            ListValue.<UploadedDocument>builder().id("2").value(defDoc2).build()
        );

        when(documentNameService.appendDefendantPostfix(eq("file1.pdf"), any(), any()))
            .thenReturn("file1 - Defendant 2.pdf");
        when(documentNameService.appendDefendantPostfix(eq("file2.xlsx"), any(), any()))
            .thenReturn("file2 - Defendant 2.xlsx");
        when(documentRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        // When
        List<DocumentEntity> result =
            underTest.createDefendantUploadedDocuments(uploadedDocs, response, pcsCaseEntity, party);

        // Then
        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> entities = documentEntityListCaptor.getValue();
        assertThat(entities).hasSize(2);

        assertThat(entities).allSatisfy(entity -> {
            assertThat(entity.getType()).isNull();
            assertThat(entity.getCategoryId()).isEqualTo(CaseFileCategory.UNCATEGORISED_DOCUMENTS.getId());
            assertThat(entity.getDefendantResponse()).isEqualTo(response);
            assertThat(entity.getPcsCase()).isEqualTo(pcsCaseEntity);
            assertThat(entity.getParty()).isEqualTo(party);
        });

        assertThat(entities)
            .extracting(DocumentEntity::getFileName)
            .containsExactly("file1 - Defendant 2.pdf", "file2 - Defendant 2.xlsx");

        assertThat(entities)
            .extracting(DocumentEntity::getContentType)
            .containsExactly("application/pdf",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

        assertThat(entities)
            .extracting(DocumentEntity::getSize)
            .containsExactly(135529L, 26033L);

        assertThat(result).hasSize(2);
    }

    @Test
    void shouldReturnEmptyListWhenNoDefendantEvidenceDocuments() {
        // Given
        DefendantResponseEntity response = mock(DefendantResponseEntity.class);
        PartyEntity party = mock(PartyEntity.class);

        // When
        List<DocumentEntity> result = underTest.createDefendantUploadedDocuments(null, response, pcsCaseEntity, party);

        // Then
        assertThat(result).isEmpty();
        verify(documentRepository, never()).saveAll(anyList());
    }

    @Test
    void shouldReturnEmptyListWhenDefendantEvidenceDocumentsIsEmpty() {
        // Given
        DefendantResponseEntity response = mock(DefendantResponseEntity.class);
        PartyEntity party = mock(PartyEntity.class);

        // When
        List<DocumentEntity> result = underTest.createDefendantUploadedDocuments(
            Collections.emptyList(), response, pcsCaseEntity, party);

        // Then
        assertThat(result).isEmpty();
        verify(documentRepository, never()).saveAll(anyList());
    }

    @Test
    void shouldReturnEmptyListWhenNoClaimsOnCase() {
        // Given
        DefendantResponseEntity response = mock(DefendantResponseEntity.class);
        PartyEntity party = mock(PartyEntity.class);
        when(pcsCaseEntity.getClaims()).thenReturn(Collections.emptyList());

        UploadedDocument defDoc = UploadedDocument.builder()
            .document(Document.builder().url("url1").filename("file1.pdf").binaryUrl("bin1").build())
            .build();

        List<ListValue<UploadedDocument>> uploadedDocs = List.of(
            ListValue.<UploadedDocument>builder().id("1").value(defDoc).build()
        );

        // When
        List<DocumentEntity> result = underTest.createDefendantUploadedDocuments(
            uploadedDocs, response, pcsCaseEntity, party);

        // Then
        assertThat(result).isEmpty();
        verify(documentRepository, never()).saveAll(anyList());
    }

    @Test
    void shouldFilterOutNullValuesFromDefendantEvidenceDocuments() {
        // Given
        DefendantResponseEntity response = mock(DefendantResponseEntity.class);
        PartyEntity party = mock(PartyEntity.class);
        when(response.getId()).thenReturn(1);
        setUpDefendantParty(pcsCaseEntity, party, 1);

        UploadedDocument validDoc = UploadedDocument.builder()
            .document(Document.builder()
                .url("url1").filename("file1.pdf").binaryUrl("bin1").categoryId("cat1").build())
            .contentType("application/pdf")
            .sizeInBytes(100L)
            .build();

        List<ListValue<UploadedDocument>> uploadedDocs = List.of(
            ListValue.<UploadedDocument>builder().id("1").value(validDoc).build(),
            ListValue.<UploadedDocument>builder().id("2").value(null).build()
        );

        when(documentNameService.appendDefendantPostfix(eq("file1.pdf"), any(), any()))
            .thenReturn("file1 - Defendant 1.pdf");
        when(documentRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        // When
        underTest.createDefendantUploadedDocuments(uploadedDocs, response, pcsCaseEntity, party);

        // Then
        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> entities = documentEntityListCaptor.getValue();
        assertThat(entities).hasSize(1);
        assertThat(entities.getFirst().getFileName()).isEqualTo("file1 - Defendant 1.pdf");
    }

    @Test
    void shouldSaveDefendantEvidenceWithNullMetadata() {
        // Given
        DefendantResponseEntity response = mock(DefendantResponseEntity.class);
        PartyEntity party = mock(PartyEntity.class);
        when(response.getId()).thenReturn(1);
        setUpDefendantParty(pcsCaseEntity, party, 1);

        UploadedDocument defDoc = UploadedDocument.builder()
            .document(Document.builder()
                .url("url1").filename("file1.pdf").binaryUrl("bin1").build())
            .build();

        List<ListValue<UploadedDocument>> uploadedDocs = List.of(
            ListValue.<UploadedDocument>builder().id("1").value(defDoc).build()
        );

        when(documentRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        // When
        underTest.createDefendantUploadedDocuments(uploadedDocs, response, pcsCaseEntity, party);

        // Then
        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> entities = documentEntityListCaptor.getValue();
        assertThat(entities.getFirst().getContentType()).isNull();
        assertThat(entities.getFirst().getSize()).isNull();
    }

    private static void setUpDefendantParty(PcsCaseEntity pcsCase, PartyEntity party, int defendantRank) {
        UUID defendantId = UUID.randomUUID();
        when(party.getId()).thenReturn(defendantId);

        PartyEntity claimParty = PartyEntity.builder()
            .id(defendantId)
            .build();

        ClaimEntity mainClaim = ClaimEntity.builder()
            .claimParties(List.of(ClaimPartyEntity.builder()
                .party(claimParty)
                .role(PartyRole.DEFENDANT)
                .rank(defendantRank)
                .build()))
            .build();

        when(pcsCase.getClaims()).thenReturn(List.of(mainClaim));
    }


    @Test
    void shouldSaveAdditionalDocumentsForPartyAsOtherTypeWithPartyPostfixWhenNoGenAppSelected() {
        // Given
        PartyEntity party = mock(PartyEntity.class);
        UUID partyId = UUID.randomUUID();
        ClaimEntity mainClaim = mock(ClaimEntity.class);
        when(party.getId()).thenReturn(partyId);
        when(pcsCaseEntity.getDocuments()).thenReturn(new ArrayList<>());
        when(pcsCaseEntity.getClaims()).thenReturn(List.of(mainClaim));
        when(documentNameService.appendPartyPostfix("file-new.pdf", mainClaim, partyId))
            .thenReturn("file-new - Defendant 1.pdf");

        UploadedDocument uploaded = UploadedDocument.builder()
            .document(Document.builder()
                .url("url-new").filename("file-new.pdf").binaryUrl("bin-new").build())
            .contentType("application/pdf")
            .sizeInBytes(123L)
            .build();

        List<ListValue<UploadedDocument>> uploadedDocs = List.of(
            ListValue.<UploadedDocument>builder().id("1").value(uploaded).build()
        );

        when(documentRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        String description = "some task description";
        when(taskDescriptionService.createClaimAdditionalDocumentsDescription(
            eq(CASE_REFERENCE), eq(mainClaim), eq(party), anyList()
        )).thenReturn(description);

        // When
        underTest.linkAdditionalDocumentsToCase(uploadedDocs, pcsCaseEntity, party, null, null);

        // Then
        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> entities = documentEntityListCaptor.getValue();
        assertThat(entities).hasSize(1);
        DocumentEntity entity = entities.getFirst();
        assertThat(entity.getType()).isEqualTo(DocumentType.OTHER);
        assertThat(entity.getCategoryId()).isEqualTo(CaseFileCategory.UNCATEGORISED_DOCUMENTS.getId());
        assertThat(entity.getGeneralApplication()).isNull();
        assertThat(entity.getUrl()).isEqualTo("url-new");
        assertThat(entity.getFileName()).isEqualTo("file-new - Defendant 1.pdf");
        assertThat(entity.getBinaryUrl()).isEqualTo("bin-new");
        assertThat(entity.getContentType()).isEqualTo("application/pdf");
        assertThat(entity.getSize()).isEqualTo(123L);
        assertThat(entity.getPcsCase()).isSameAs(pcsCaseEntity);
        assertThat(entity.getParty()).isSameAs(party);
        verify(camundaService).createTask(CASE_REFERENCE, TaskType.REVIEW_ADDITIONAL_DOCS_CLAIM, description);
    }

    @Test
    void shouldAttachGenAppAndApplicationsCategoryWhenGenAppSelected() {
        // Given
        PartyEntity party = mock(PartyEntity.class);
        UUID partyId = UUID.randomUUID();
        ClaimEntity mainClaim = mock(ClaimEntity.class);
        GenAppEntity selectedGenApp = mock(GenAppEntity.class);
        when(party.getId()).thenReturn(partyId);
        when(pcsCaseEntity.getDocuments()).thenReturn(new ArrayList<>());
        when(pcsCaseEntity.getClaims()).thenReturn(List.of(mainClaim));
        when(documentNameService.appendGenAppPostfix("file-new.pdf", selectedGenApp, mainClaim, partyId))
            .thenReturn("file-new GA1 - Defendant 1.pdf");
        UUID genAppId = UUID.randomUUID();
        when(selectedGenApp.getId()).thenReturn(genAppId);

        UploadedDocument uploaded = UploadedDocument.builder()
            .document(Document.builder()
                .url("url-new").filename("file-new.pdf").binaryUrl("bin-new").build())
            .contentType("application/pdf")
            .sizeInBytes(123L)
            .build();

        List<ListValue<UploadedDocument>> uploadedDocs = List.of(
            ListValue.<UploadedDocument>builder().id("1").value(uploaded).build()
        );

        when(documentRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        String expectedTaskDescription = "some task description";
        when(taskDescriptionService.createGenAppAdditionalDocumentsDescription(
            eq(CASE_REFERENCE), eq(mainClaim), eq(party), eq(selectedGenApp), anyList()
        )).thenReturn(expectedTaskDescription);

        // When
        underTest.linkAdditionalDocumentsToCase(uploadedDocs, pcsCaseEntity, party, selectedGenApp, null);

        // Then
        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> entities = documentEntityListCaptor.getValue();
        assertThat(entities).hasSize(1);
        DocumentEntity entity = entities.getFirst();
        assertThat(entity.getType()).isEqualTo(DocumentType.OTHER);
        assertThat(entity.getCategoryId()).isEqualTo(CaseFileCategory.APPLICATIONS.getId());
        assertThat(entity.getGeneralApplication()).isSameAs(selectedGenApp);
        assertThat(entity.getFileName()).isEqualTo("file-new GA1 - Defendant 1.pdf");

        verify(camundaService).createTask(
            CASE_REFERENCE,
            TaskType.REVIEW_ADDITIONAL_DOCS_GEN_APP,
            expectedTaskDescription,
            Map.of("genAppId", genAppId)
        );
    }

    @Test
    void shouldAttachCounterClaimAndStatementsOfCaseCategoryWhenCounterClaimSelected() {
        // Given
        PartyEntity party = mock(PartyEntity.class);
        UUID partyId = UUID.randomUUID();
        ClaimEntity mainClaim = mock(ClaimEntity.class);
        CounterClaimEntity selectedCounterClaim = mock(CounterClaimEntity.class);
        UUID counterClaimId = UUID.randomUUID();
        when(selectedCounterClaim.getId()).thenReturn(counterClaimId);
        when(party.getId()).thenReturn(partyId);
        when(pcsCaseEntity.getDocuments()).thenReturn(new ArrayList<>());
        when(pcsCaseEntity.getClaims()).thenReturn(List.of(mainClaim));
        when(documentNameService.appendCounterClaimPostfix("file-new.pdf", selectedCounterClaim, mainClaim, partyId))
            .thenReturn("file-new - Defendant 1.pdf");

        UploadedDocument uploaded = UploadedDocument.builder()
            .document(Document.builder()
                .url("url-new").filename("file-new.pdf").binaryUrl("bin-new").build())
            .contentType("application/pdf")
            .sizeInBytes(123L)
            .build();

        List<ListValue<UploadedDocument>> uploadedDocs = List.of(
            ListValue.<UploadedDocument>builder().id("1").value(uploaded).build()
        );

        when(documentRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        // When
        underTest.linkAdditionalDocumentsToCase(uploadedDocs, pcsCaseEntity, party, null, selectedCounterClaim);

        // Then
        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> entities = documentEntityListCaptor.getValue();
        assertThat(entities).hasSize(1);
        DocumentEntity entity = entities.getFirst();
        assertThat(entity.getType()).isEqualTo(DocumentType.DOCUMENTS_SUPPORTING_A_COUNTERCLAIM);
        assertThat(entity.getCategoryId()).isEqualTo(CaseFileCategory.STATEMENTS_OF_CASE.getId());
        assertThat(entity.getCounterClaim()).isSameAs(selectedCounterClaim);
        assertThat(entity.getGeneralApplication()).isNull();
        assertThat(entity.getFileName()).isEqualTo("file-new - Defendant 1.pdf");
        assertThat(entity.getUrl()).isEqualTo("url-new");
        assertThat(entity.getParty()).isSameAs(party);
    }

    @Test
    void shouldRaiseReviewTaskForCounterClaimAdditionalDocuments() {
        // Given
        PartyEntity party = mock(PartyEntity.class);
        UUID partyId = UUID.randomUUID();
        ClaimEntity mainClaim = mock(ClaimEntity.class);
        CounterClaimEntity selectedCounterClaim = mock(CounterClaimEntity.class);
        UUID counterClaimId = UUID.randomUUID();
        when(selectedCounterClaim.getId()).thenReturn(counterClaimId);
        when(party.getId()).thenReturn(partyId);
        when(pcsCaseEntity.getDocuments()).thenReturn(new ArrayList<>());
        when(pcsCaseEntity.getClaims()).thenReturn(List.of(mainClaim));
        when(documentNameService.appendCounterClaimPostfix("file-new.pdf", selectedCounterClaim,
            mainClaim, partyId)).thenReturn("file-new - Defendant 1.pdf");

        UploadedDocument uploaded = UploadedDocument.builder()
            .document(Document.builder()
                .url("url-new").filename("file-new.pdf").binaryUrl("bin-new").build())
            .build();

        when(documentRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        String expectedTaskDescription = "some counterclaim task description";
        when(taskDescriptionService.createCounterClaimAdditionalDocumentsDescription(
            eq(CASE_REFERENCE), eq(mainClaim), eq(party), anyList()
        )).thenReturn(expectedTaskDescription);

        List<ListValue<UploadedDocument>> uploadedDocs = List.of(
            ListValue.<UploadedDocument>builder().id("1").value(uploaded).build()
        );

        // When
        underTest.linkAdditionalDocumentsToCase(uploadedDocs, pcsCaseEntity, party, null, selectedCounterClaim);

        // Then
        verify(camundaService).createTask(
            CASE_REFERENCE,
            TaskType.REVIEW_ADDITIONAL_DOCS_COUNTERCLAIM,
            expectedTaskDescription,
            Map.of("counterClaimId", counterClaimId)
        );
    }

    @Test
    void shouldSkipAdditionalDocumentsAlreadyPersistedByUrl() {
        // Given
        ClaimEntity mainClaim = mock(ClaimEntity.class);

        DocumentEntity existing = DocumentEntity.builder().url("url-existing").build();
        List<DocumentEntity> existingDocs = new ArrayList<>();
        existingDocs.add(existing);
        when(pcsCaseEntity.getDocuments()).thenReturn(existingDocs);
        when(pcsCaseEntity.getClaims()).thenReturn(List.of(mainClaim));

        UploadedDocument duplicate = UploadedDocument.builder()
            .document(Document.builder()
                .url("url-existing").filename("dup.pdf").binaryUrl("bin-dup").build())
            .build();
        UploadedDocument fresh = UploadedDocument.builder()
            .document(Document.builder()
                .url("url-new").filename("new.pdf").binaryUrl("bin-new").build())
            .build();

        when(documentRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        PartyEntity party = mock(PartyEntity.class);
        when(party.getId()).thenReturn(UUID.randomUUID());
        when(documentNameService.appendPartyPostfix("new.pdf", mainClaim, party.getId()))
            .thenReturn("new - Defendant 1.pdf");

        List<ListValue<UploadedDocument>> uploadedDocs = List.of(
            ListValue.<UploadedDocument>builder().id("1").value(duplicate).build(),
            ListValue.<UploadedDocument>builder().id("2").value(fresh).build()
        );

        // When
        underTest.linkAdditionalDocumentsToCase(uploadedDocs, pcsCaseEntity, party, null, null);

        // Then
        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> entities = documentEntityListCaptor.getValue();
        assertThat(entities).hasSize(1);
        assertThat(entities.getFirst().getUrl()).isEqualTo("url-new");
    }

    @Test
    void shouldNotCallRepositoryWhenAllAdditionalDocumentsAreDuplicates() {
        // Given
        List<DocumentEntity> existingDocs = new ArrayList<>();
        existingDocs.add(DocumentEntity.builder().url("url-existing").build());
        when(pcsCaseEntity.getDocuments()).thenReturn(existingDocs);
        when(pcsCaseEntity.getClaims()).thenReturn(List.of(mock(ClaimEntity.class)));

        UploadedDocument duplicate = UploadedDocument.builder()
            .document(Document.builder()
                .url("url-existing").filename("dup.pdf").binaryUrl("bin-dup").build())
            .build();

        PartyEntity party = mock(PartyEntity.class);
        List<ListValue<UploadedDocument>> uploadedDocs = List.of(
            ListValue.<UploadedDocument>builder().id("1").value(duplicate).build()
        );

        // When
        underTest.linkAdditionalDocumentsToCase(uploadedDocs, pcsCaseEntity, party, null, null);

        // Then
        verify(documentRepository, never()).saveAll(anyList());
    }

    @Test
    void shouldReturnEmptyListWhenAdditionalDocumentsInputIsNullOrEmpty() {
        // Given
        PartyEntity party = mock(PartyEntity.class);

        // When
        underTest.linkAdditionalDocumentsToCase(null, pcsCaseEntity, party, null, null);
        underTest.linkAdditionalDocumentsToCase(Collections.emptyList(), pcsCaseEntity, party, null, null);

        // Then
        verify(documentRepository, never()).saveAll(anyList());
    }

    @Test
    void shouldThrowClaimNotFoundExceptionWhenCaseHasNoClaims() {
        // Given
        PartyEntity party = mock(PartyEntity.class);
        when(pcsCaseEntity.getDocuments()).thenReturn(new ArrayList<>());
        when(pcsCaseEntity.getClaims()).thenReturn(Collections.emptyList());

        UploadedDocument uploaded = UploadedDocument.builder()
            .document(Document.builder()
                .url("url-new").filename("file-new.pdf").binaryUrl("bin-new").build())
            .build();
        List<ListValue<UploadedDocument>> uploadedDocs = List.of(
            ListValue.<UploadedDocument>builder().id("1").value(uploaded).build()
        );

        // When / Then
        assertThatThrownBy(() ->
            underTest.linkAdditionalDocumentsToCase(uploadedDocs, pcsCaseEntity, party, null, null))
            .isInstanceOf(ClaimNotFoundException.class)
            .hasMessageContaining(String.valueOf(CASE_REFERENCE));

        verify(documentRepository, never()).saveAll(anyList());
    }

    private static Stream<Arguments> documentCategoryScenarios() {
        return Stream.of(
            Arguments.of(
                DocumentType.NOTICE_FOR_SERVICE_OUT_OF_JURISDICTION,
                CaseFileCategory.STATEMENTS_OF_CASE.getId()
            ),
            Arguments.of(DocumentType.RENT_STATEMENT, CaseFileCategory.PROPERTY_DOCUMENTS.getId()),
            Arguments.of(DocumentType.TENANCY_AGREEMENT, CaseFileCategory.PROPERTY_DOCUMENTS.getId()),
            Arguments.of(DocumentType.POSSESSION_NOTICE, CaseFileCategory.PROPERTY_DOCUMENTS.getId()),
            Arguments.of(DocumentType.WITNESS_STATEMENT, CaseFileCategory.EVIDENCE.getId()),
            Arguments.of(DocumentType.CERTIFICATE_OF_SERVICE, CaseFileCategory.EVIDENCE.getId()),
            Arguments.of(DocumentType.CORRESPONDENCE_FROM_DEFENDANT, CaseFileCategory.CORRESPONDENCE.getId()),
            Arguments.of(DocumentType.CORRESPONDENCE_FROM_CLAIMANT, CaseFileCategory.CORRESPONDENCE.getId()),
            Arguments.of(DocumentType.PHOTOGRAPHIC_EVIDENCE, CaseFileCategory.EVIDENCE.getId()),
            Arguments.of(DocumentType.INSPECTION_OR_REPORT, CaseFileCategory.EVIDENCE.getId()),
            Arguments.of(DocumentType.CERTIFICATE_OF_SUITABILITY_AS_LF,
                         CaseFileCategory.CORRESPONDENCE.getId()),
            Arguments.of(DocumentType.LEGAL_AID_CERTIFICATE, CaseFileCategory.CORRESPONDENCE.getId()),
            Arguments.of(DocumentType.OTHER, CaseFileCategory.UNCATEGORISED_DOCUMENTS.getId())
        );
    }

    @Nested
    @DisplayName("Legal Rep document tests")
    class LegalRepDocumentTests {

        @Mock
        private ClaimEntity mainClaim;
        @Mock
        private PartyEntity party;

        @BeforeEach
        void setUp() {
            when(pcsCaseEntity.getMainClaim()).thenReturn(mainClaim);
        }

        @Test
        void shouldCreateEmptyDocumentListWhenNoLegalRepDocuments() {
            // When
            underTest.createDocumentEntitiesFromLegalRepDocuments(List.of(), pcsCaseEntity, null, null);

            // Then
            assertThat(pcsCaseEntity.getDocuments()).isEmpty();
        }

        @Test
        void shouldSaveLegalRepDocuments() {
            String description = "test description";
            String docUrl = "test url";
            String fileName = "test-filename.pdf";

            Document document = Document.builder()
                .filename(fileName)
                .url(docUrl)
                .binaryUrl("test binary url")
                .categoryId(CaseFileCategory.EVIDENCE.getId())
                .build();

            LegalRepDocument legalRepDocument = LegalRepDocument.builder()
                .document(document)
                .defendantDocumentType(DefendantDocumentType.PHOTOGRAPHIC_EVIDENCE)
                .description(description)
                .contentType("application/pdf")
                .sizeInBytes(123L)
                .build();

            DocumentType expectedDocumentType = mock(DocumentType.class);
            when(documentTypeMapper.mapToDocumentType(DefendantDocumentType.PHOTOGRAPHIC_EVIDENCE))
                .thenReturn(expectedDocumentType);

            UUID partyId = UUID.randomUUID();
            when(party.getId()).thenReturn(partyId);

            final List<LegalRepDocument> legalRepDocList = List.of(legalRepDocument);

            UUID expectedDocumentId = UUID.fromString("bf112cdf-76d7-4d15-bb92-cd7c3483a7ef");
            when(documentIdExtractor.extractDocumentId(docUrl)).thenReturn(expectedDocumentId);

            GenAppEntity selectedGenApp = mock(GenAppEntity.class);
            when(selectedGenApp.getId()).thenReturn(UUID.randomUUID());

            String expectedRenamedFile = fileName + " GA1 - Defendant 2.pdf";
            when(documentNameService.appendGenAppPostfix(fileName, selectedGenApp, mainClaim, partyId))
                .thenReturn(expectedRenamedFile);

            // When
            documentService.createDocumentEntitiesFromLegalRepDocuments(legalRepDocList, pcsCaseEntity, party,
                                                                        selectedGenApp
            );

            // Then
            verify(pcsCaseEntity).addDocuments(listCaptor.capture());

            List<DocumentEntity> capturedDocumentList = listCaptor.getValue();
            assertThat(capturedDocumentList).hasSize(1);

            DocumentEntity documentEntity = capturedDocumentList.getFirst();

            assertThat(documentEntity.getUrl()).isEqualTo(docUrl);
            assertThat(documentEntity.getDocumentId()).isEqualTo(expectedDocumentId);
            assertThat(documentEntity.getFileName()).isEqualTo(expectedRenamedFile);
            assertThat(documentEntity.getType()).isEqualTo(expectedDocumentType);
            assertThat(documentEntity.getDescription()).isEqualTo(description);
            assertThat(documentEntity.getContentType()).isEqualTo("application/pdf");
            assertThat(documentEntity.getSize()).isEqualTo(123L);
            assertThat(documentEntity.getGeneralApplication()).isEqualTo(selectedGenApp);
        }

        @Test
        void shouldSaveLegalRepDocumentsForCounterClaim() {
            String description = "test description";
            String docUrl = "test url";
            String fileName = "test-filename.pdf";

            Document document = Document.builder()
                .filename(fileName)
                .url(docUrl)
                .binaryUrl("test binary url")
                .categoryId(CaseFileCategory.EVIDENCE.getId())
                .build();

            LegalRepDocument legalRepDocument = LegalRepDocument.builder()
                .document(document)
                .defendantDocumentType(DefendantDocumentType.PHOTOGRAPHIC_EVIDENCE)
                .description(description)
                .contentType("application/pdf")
                .sizeInBytes(123L)
                .build();

            DocumentType expectedDocumentType = mock(DocumentType.class);
            when(documentTypeMapper.mapToDocumentType(DefendantDocumentType.PHOTOGRAPHIC_EVIDENCE))
                .thenReturn(expectedDocumentType);

            UUID partyId = UUID.randomUUID();
            when(party.getId()).thenReturn(partyId);

            final List<LegalRepDocument> legalRepDocList = List.of(legalRepDocument);

            UUID expectedDocumentId = UUID.fromString("bf112cdf-76d7-4d15-bb92-cd7c3483a7ef");
            when(documentIdExtractor.extractDocumentId(docUrl)).thenReturn(expectedDocumentId);

            CounterClaimEntity selectedCounterClaim = mock(CounterClaimEntity.class);
            when(selectedCounterClaim.getId()).thenReturn(UUID.randomUUID());

            String expectedRenamedFile = "test-filename CC1 - Defendant 1.pdf";
            when(documentNameService.appendCounterClaimPostfix(fileName, selectedCounterClaim, mainClaim, partyId))
                .thenReturn(expectedRenamedFile);

            // When
            documentService.createDocumentEntitiesFromLegalRepDocuments(
                legalRepDocList, pcsCaseEntity, party, null, selectedCounterClaim
            );

            // Then
            verify(pcsCaseEntity).addDocuments(listCaptor.capture());

            List<DocumentEntity> capturedDocumentList = listCaptor.getValue();
            assertThat(capturedDocumentList).hasSize(1);

            DocumentEntity documentEntity = capturedDocumentList.getFirst();

            assertThat(documentEntity.getUrl()).isEqualTo(docUrl);
            assertThat(documentEntity.getDocumentId()).isEqualTo(expectedDocumentId);
            assertThat(documentEntity.getFileName()).isEqualTo(expectedRenamedFile);
            assertThat(documentEntity.getType()).isEqualTo(expectedDocumentType);
            assertThat(documentEntity.getDescription()).isEqualTo(description);
            assertThat(documentEntity.getContentType()).isEqualTo("application/pdf");
            assertThat(documentEntity.getSize()).isEqualTo(123L);
            assertThat(documentEntity.getCounterClaim()).isEqualTo(selectedCounterClaim);
            assertThat(documentEntity.getCategoryId()).isEqualTo(CaseFileCategory.STATEMENTS_OF_CASE.getId());
        }

        @Test
        void shouldCreateWATaskForLegalRepClaimAdditionalDocuments() {
            // Given
            GenAppEntity selectedGenApp = null;

            String taskDescription = "some task description";
            when(taskDescriptionService.createClaimAdditionalDocumentsDescription(
                eq(CASE_REFERENCE), eq(mainClaim), eq(party), anyList()
            )).thenReturn(taskDescription);

            LegalRepDocument legalRepDocument = LegalRepDocument.builder()
                .document(Document.builder().build())
                .defendantDocumentType(DefendantDocumentType.RENT_STATEMENT)
                .build();

            List<LegalRepDocument> legalRepDocList = List.of(legalRepDocument, legalRepDocument);

            // When
            underTest.createDocumentEntitiesFromLegalRepDocuments(
                legalRepDocList,
                pcsCaseEntity,
                party,
                selectedGenApp
            );

            // Then
            verify(camundaService).createTask(CASE_REFERENCE, TaskType.REVIEW_ADDITIONAL_DOCS_CLAIM, taskDescription);
        }

    }

    @Test
    void shouldSaveCounterClaimDocuments() {
        // Given
        final UUID partyId = UUID.randomUUID();
        ClaimEntity claim = ClaimEntity.builder().build();
        PcsCaseEntity pcsCase = PcsCaseEntity.builder().build();
        pcsCase.addClaim(claim);
        CounterClaimEntity counterClaim = mock(CounterClaimEntity.class);
        PartyEntity party = mock(PartyEntity.class);

        when(counterClaim.getId()).thenReturn(UUID.randomUUID());
        when(party.getId()).thenReturn(partyId);
        when(documentNameService.appendCounterClaimPostfix("file1.pdf", counterClaim, claim, partyId))
            .thenReturn("file1 - Defendant 1.pdf");
        when(documentNameService.appendCounterClaimPostfix("file2.docx", counterClaim, claim, partyId))
            .thenReturn("file2 - Defendant 1.docx");

        UploadedDocument ccDoc1 = UploadedDocument.builder()
            .document(Document.builder()
                .url("url1").filename("file1.pdf").binaryUrl("bin1").categoryId("cat1").build())
            .contentType("application/pdf")
            .sizeInBytes(135529L)
            .build();

        UploadedDocument ccDoc2 = UploadedDocument.builder()
            .document(Document.builder()
                .url("url2").filename("file2.docx").binaryUrl("bin2").categoryId("cat2").build())
            .contentType("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
            .sizeInBytes(20000L)
            .build();

        List<ListValue<UploadedDocument>> counterClaimDocs = List.of(
            ListValue.<UploadedDocument>builder().id("1").value(ccDoc1).build(),
            ListValue.<UploadedDocument>builder().id("2").value(ccDoc2).build()
        );

        when(documentRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        // When
        List<DocumentEntity> result =
            underTest.createCounterClaimUploadedDocuments(counterClaimDocs, counterClaim, pcsCase, party);

        // Then
        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> entities = documentEntityListCaptor.getValue();
        assertThat(entities).hasSize(2);

        assertThat(entities).allSatisfy(entity -> {
            assertThat(entity.getType()).isEqualTo(DocumentType.DOCUMENTS_SUPPORTING_A_COUNTERCLAIM);
            assertThat(entity.getCategoryId()).isEqualTo(CaseFileCategory.STATEMENTS_OF_CASE.getId());
            assertThat(entity.getCounterClaim()).isEqualTo(counterClaim);
            assertThat(entity.getPcsCase()).isEqualTo(pcsCase);
            assertThat(entity.getParty()).isEqualTo(party);
        });

        assertThat(entities)
            .extracting(DocumentEntity::getFileName)
            .containsExactly("file1 - Defendant 1.pdf", "file2 - Defendant 1.docx");

        assertThat(result).hasSize(2);
    }

    @Test
    void shouldReturnEmptyListWhenNoCounterClaimDocuments() {
        // Given
        CounterClaimEntity counterClaim = mock(CounterClaimEntity.class);
        PartyEntity party = mock(PartyEntity.class);

        // When
        List<DocumentEntity> result =
            underTest.createCounterClaimUploadedDocuments(null, counterClaim, pcsCaseEntity, party);

        // Then
        assertThat(result).isEmpty();
        verify(documentRepository, never()).saveAll(anyList());
    }

    @Test
    void shouldReturnEmptyListWhenCounterClaimDocumentsIsEmpty() {
        // Given
        CounterClaimEntity counterClaim = mock(CounterClaimEntity.class);
        PartyEntity party = mock(PartyEntity.class);

        // When
        List<DocumentEntity> result =
            underTest.createCounterClaimUploadedDocuments(
                Collections.emptyList(), counterClaim, pcsCaseEntity, party);

        // Then
        assertThat(result).isEmpty();
        verify(documentRepository, never()).saveAll(anyList());
    }

    @Test
    void shouldFilterOutNullValuesFromCounterClaimDocuments() {
        // Given
        final UUID partyId = UUID.randomUUID();
        ClaimEntity claim = ClaimEntity.builder().build();
        PcsCaseEntity pcsCase = PcsCaseEntity.builder().build();
        pcsCase.addClaim(claim);
        CounterClaimEntity counterClaim = mock(CounterClaimEntity.class);
        PartyEntity party = mock(PartyEntity.class);

        when(counterClaim.getId()).thenReturn(UUID.randomUUID());
        when(party.getId()).thenReturn(partyId);
        when(documentNameService.appendCounterClaimPostfix("file1.pdf", counterClaim, claim, partyId))
            .thenReturn("file1 - Defendant 1.pdf");

        UploadedDocument validDoc = UploadedDocument.builder()
            .document(Document.builder()
                .url("url1").filename("file1.pdf").binaryUrl("bin1").build())
            .contentType("application/pdf")
            .sizeInBytes(100L)
            .build();

        List<ListValue<UploadedDocument>> docsWithNull = List.of(
            ListValue.<UploadedDocument>builder().id("1").value(validDoc).build(),
            ListValue.<UploadedDocument>builder().id("2").value(null).build()
        );

        when(documentRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        // When
        underTest.createCounterClaimUploadedDocuments(docsWithNull, counterClaim, pcsCase, party);

        // Then
        verify(documentRepository).saveAll(documentEntityListCaptor.capture());
        List<DocumentEntity> entities = documentEntityListCaptor.getValue();
        assertThat(entities).hasSize(1);
        assertThat(entities.getFirst().getFileName()).isEqualTo("file1 - Defendant 1.pdf");
    }

    @ParameterizedTest
    @MethodSource("documentTypeToCategoryScenarios")
    void shouldMapDocumentTypeToCategory(DocumentType documentType, CaseFileCategory expectedCaseFileCategory) {
        // When
        Optional<CaseFileCategory> optionalCaseFileCategory = underTest.mapDocumentTypeToCategory(documentType);

        // Then
        if (expectedCaseFileCategory != null) {
            assertThat(optionalCaseFileCategory).contains(expectedCaseFileCategory);
        } else {
            assertThat(optionalCaseFileCategory).isEmpty();
        }
    }

    @ParameterizedTest
    @MethodSource("caseworkerDocumentTypeScenarios")
    void shouldMapCaseworkerDocumentTypeToDocumentType(CaseworkerDocumentType caseworkerDocumentType,
                                                       DocumentType expectedDocumentType) {
        assertThat(underTest.mapCaseworkerDocumentTypeToDocumentType(caseworkerDocumentType))
            .isEqualTo(expectedDocumentType);
    }

    @Test
    void shouldReturnNullWhenCaseworkerDocumentTypeIsNull() {
        assertThat(underTest.mapCaseworkerDocumentTypeToDocumentType(null)).isNull();
    }

    @Test
    void shouldReturnCategoryIdForDocumentType() {
        assertThat(underTest.categoryIdForDocumentType(DocumentType.RENT_STATEMENT))
            .isEqualTo(CaseFileCategory.PROPERTY_DOCUMENTS.getId());
    }

    @Test
    void shouldReturnDefaultCategoryIdForUnmappedDocumentType() {
        assertThat(underTest.categoryIdForDocumentType(DocumentType.OTHER))
            .isEqualTo(CaseFileCategory.UNCATEGORISED_DOCUMENTS.getId());
    }

    @Test
    void shouldReturnDefaultCategoryIdForNullDocumentType() {
        assertThat(underTest.categoryIdForDocumentType(null))
            .isEqualTo(CaseFileCategory.UNCATEGORISED_DOCUMENTS.getId());
    }

    @Nested
    @DisplayName("Resolve document type tests")
    class ResolveDocumentTypeTests {
        @Test
        void shouldCheckClaimantDocumentTypeFirstWhenResolvingType() {
            // Given
            ClaimantDocumentType claimantDocumentType = mock(ClaimantDocumentType.class);
            LegalRepDocument legalRepDocument = LegalRepDocument.builder()
                .claimantDocumentType(claimantDocumentType)
                .claimantDocumentTypeWales(mock(ClaimantDocumentTypeWales.class))
                .defendantDocumentType(mock(DefendantDocumentType.class))
                .defendantDocumentTypeWales(mock(DefendantDocumentTypeWales.class))
                .build();

            DocumentType expectedDocumentType = mock(DocumentType.class);
            when(documentTypeMapper.mapToDocumentType(claimantDocumentType)).thenReturn(expectedDocumentType);

            // When
            DocumentType actualDocumentType = underTest.resolveDocumentType(legalRepDocument);

            // Then
            assertThat(actualDocumentType).isEqualTo(expectedDocumentType);
            verifyNoMoreInteractions(documentTypeMapper);
        }

        @Test
        void shouldCheckClaimantDocumentTypeWalesSecondWhenResolvingType() {
            // Given
            ClaimantDocumentTypeWales claimantDocumentTypeWales = mock(ClaimantDocumentTypeWales.class);
            LegalRepDocument legalRepDocument = LegalRepDocument.builder()
                .claimantDocumentType(null)
                .claimantDocumentTypeWales(claimantDocumentTypeWales)
                .defendantDocumentType(mock(DefendantDocumentType.class))
                .defendantDocumentTypeWales(mock(DefendantDocumentTypeWales.class))
                .build();

            DocumentType expectedDocumentType = mock(DocumentType.class);
            when(documentTypeMapper.mapToDocumentType(claimantDocumentTypeWales)).thenReturn(expectedDocumentType);

            // When
            DocumentType actualDocumentType = underTest.resolveDocumentType(legalRepDocument);

            // Then
            assertThat(actualDocumentType).isEqualTo(expectedDocumentType);
            verifyNoMoreInteractions(documentTypeMapper);
        }

        @Test
        void shouldCheckDefendantDocumentTypeThirdWhenResolvingType() {
            // Given
            DefendantDocumentType defendantDocumentType = mock(DefendantDocumentType.class);
            LegalRepDocument legalRepDocument = LegalRepDocument.builder()
                .claimantDocumentType(null)
                .claimantDocumentTypeWales(null)
                .defendantDocumentType(defendantDocumentType)
                .defendantDocumentTypeWales(mock(DefendantDocumentTypeWales.class))
                .build();

            DocumentType expectedDocumentType = mock(DocumentType.class);
            when(documentTypeMapper.mapToDocumentType(defendantDocumentType)).thenReturn(expectedDocumentType);

            // When
            DocumentType actualDocumentType = underTest.resolveDocumentType(legalRepDocument);

            // Then
            assertThat(actualDocumentType).isEqualTo(expectedDocumentType);
            verifyNoMoreInteractions(documentTypeMapper);
        }

        @Test
        void shouldCheckDefendantDocumentTypeFourthWhenResolvingType() {
            // Given
            DefendantDocumentTypeWales defendantDocumentTypeWales = mock(DefendantDocumentTypeWales.class);
            LegalRepDocument legalRepDocument = LegalRepDocument.builder()
                .claimantDocumentType(null)
                .claimantDocumentTypeWales(null)
                .defendantDocumentType(null)
                .defendantDocumentTypeWales(defendantDocumentTypeWales)
                .build();

            DocumentType expectedDocumentType = mock(DocumentType.class);
            when(documentTypeMapper.mapToDocumentType(defendantDocumentTypeWales)).thenReturn(expectedDocumentType);

            // When
            DocumentType actualDocumentType = underTest.resolveDocumentType(legalRepDocument);

            // Then
            assertThat(actualDocumentType).isEqualTo(expectedDocumentType);
            verifyNoMoreInteractions(documentTypeMapper);
        }
    }

    @Nested
    @DisplayName("Resolve document category tests")
    class ResolveDocumentCategoryTests {
        @Test
        void shouldCheckClaimantDocumentTypeFirstWhenResolvingCategory() {
            // Given
            ClaimantDocumentType claimantDocumentType = mock(ClaimantDocumentType.class);
            LegalRepDocument legalRepDocument = LegalRepDocument.builder()
                .claimantDocumentType(claimantDocumentType)
                .claimantDocumentTypeWales(mock(ClaimantDocumentTypeWales.class))
                .defendantDocumentType(mock(DefendantDocumentType.class))
                .defendantDocumentTypeWales(mock(DefendantDocumentTypeWales.class))
                .build();

            CaseFileCategory expectedCategory = mock(CaseFileCategory.class);
            when(documentCategoryMapper.mapToCategory(claimantDocumentType)).thenReturn(Optional.of(expectedCategory));

            // When
            Optional<CaseFileCategory> actualCategory = underTest.resolveDocumentCategory(legalRepDocument);

            // Then
            assertThat(actualCategory).contains(expectedCategory);
            verifyNoMoreInteractions(documentCategoryMapper);
        }

        @Test
        void shouldCheckClaimantDocumentTypeWalesSecondWhenResolvingCategory() {
            // Given
            ClaimantDocumentTypeWales claimantDocumentTypeWales = mock(ClaimantDocumentTypeWales.class);
            LegalRepDocument legalRepDocument = LegalRepDocument.builder()
                .claimantDocumentType(null)
                .claimantDocumentTypeWales(claimantDocumentTypeWales)
                .defendantDocumentType(mock(DefendantDocumentType.class))
                .defendantDocumentTypeWales(mock(DefendantDocumentTypeWales.class))
                .build();

            CaseFileCategory expectedCategory = mock(CaseFileCategory.class);
            when(documentCategoryMapper.mapToCategory(claimantDocumentTypeWales))
                .thenReturn(Optional.of(expectedCategory));

            // When
            Optional<CaseFileCategory> actualCategory = underTest.resolveDocumentCategory(legalRepDocument);

            // Then
            assertThat(actualCategory).contains(expectedCategory);
            verifyNoMoreInteractions(documentCategoryMapper);
        }

        @Test
        void shouldCheckDefendantDocumentTypeThirdWhenResolvingCategory() {
            // Given
            DefendantDocumentType defendantDocumentType = mock(DefendantDocumentType.class);
            LegalRepDocument legalRepDocument = LegalRepDocument.builder()
                .claimantDocumentType(null)
                .claimantDocumentTypeWales(null)
                .defendantDocumentType(defendantDocumentType)
                .defendantDocumentTypeWales(mock(DefendantDocumentTypeWales.class))
                .build();

            CaseFileCategory expectedCategory = mock(CaseFileCategory.class);
            when(documentCategoryMapper.mapToCategory(defendantDocumentType)).thenReturn(Optional.of(expectedCategory));

            // When
            Optional<CaseFileCategory> actualCategory = underTest.resolveDocumentCategory(legalRepDocument);

            // Then
            assertThat(actualCategory).contains(expectedCategory);
            verifyNoMoreInteractions(documentCategoryMapper);
        }

        @Test
        void shouldCheckDefendantDocumentTypeFourthWhenResolvingCategory() {
            // Given
            DefendantDocumentTypeWales defendantDocumentTypeWales = mock(DefendantDocumentTypeWales.class);
            LegalRepDocument legalRepDocument = LegalRepDocument.builder()
                .claimantDocumentType(null)
                .claimantDocumentTypeWales(null)
                .defendantDocumentType(null)
                .defendantDocumentTypeWales(defendantDocumentTypeWales)
                .build();

            CaseFileCategory expectedCategory = mock(CaseFileCategory.class);
            when(documentCategoryMapper.mapToCategory(defendantDocumentTypeWales))
                .thenReturn(Optional.of(expectedCategory));

            // When
            Optional<CaseFileCategory> actualCategory = underTest.resolveDocumentCategory(legalRepDocument);

            // Then
            assertThat(actualCategory).contains(expectedCategory);
            verifyNoMoreInteractions(documentCategoryMapper);
        }
    }

    private static Stream<Arguments> documentTypeToCategoryScenarios() {
        return Stream.of(
            Arguments.of(DocumentType.ENERGY_PERFORMANCE_CERTIFICATE, CaseFileCategory.PROPERTY_DOCUMENTS),
            Arguments.of(DocumentType.RENT_STATEMENT, CaseFileCategory.PROPERTY_DOCUMENTS),
            Arguments.of(DocumentType.OCCUPATION_LICENCE, CaseFileCategory.PROPERTY_DOCUMENTS),
            Arguments.of(DocumentType.ENERGY_PERFORMANCE_CERTIFICATE, CaseFileCategory.PROPERTY_DOCUMENTS),
            Arguments.of(DocumentType.GAS_SAFETY_CERTIFICATE, CaseFileCategory.PROPERTY_DOCUMENTS),
            Arguments.of(DocumentType.EICR_REPORT, CaseFileCategory.PROPERTY_DOCUMENTS),
            Arguments.of(DocumentType.TENANCY_LICENCE, CaseFileCategory.PROPERTY_DOCUMENTS),
            Arguments.of(DocumentType.NOTICE_SERVED, null),
            Arguments.of(DocumentType.WITNESS_STATEMENT, CaseFileCategory.EVIDENCE),
            Arguments.of(DocumentType.TENANCY_AGREEMENT, CaseFileCategory.PROPERTY_DOCUMENTS),
            Arguments.of(DocumentType.CERTIFICATE_OF_SERVICE, CaseFileCategory.EVIDENCE),
            Arguments.of(DocumentType.CORRESPONDENCE_BETWEEN_PARTIES, CaseFileCategory.EVIDENCE),
            Arguments.of(DocumentType.CORRESPONDENCE_FROM_DEFENDANT, CaseFileCategory.CORRESPONDENCE),
            Arguments.of(DocumentType.CORRESPONDENCE_FROM_CLAIMANT, CaseFileCategory.CORRESPONDENCE),
            Arguments.of(DocumentType.POSSESSION_NOTICE, CaseFileCategory.PROPERTY_DOCUMENTS),
            Arguments.of(DocumentType.NOTICE_FOR_SERVICE_OUT_OF_JURISDICTION, CaseFileCategory.STATEMENTS_OF_CASE),
            Arguments.of(DocumentType.PHOTOGRAPHIC_EVIDENCE, CaseFileCategory.EVIDENCE),
            Arguments.of(DocumentType.INSPECTION_OR_REPORT, CaseFileCategory.EVIDENCE),
            Arguments.of(DocumentType.AMENDED_CLAIM_FORM, CaseFileCategory.STATEMENTS_OF_CASE),
            Arguments.of(DocumentType.PART_20_COUNTERCLAIM, CaseFileCategory.STATEMENTS_OF_CASE),
            Arguments.of(DocumentType.COUNTERCLAIM, CaseFileCategory.STATEMENTS_OF_CASE),
            Arguments.of(DocumentType.CERTIFICATE_OF_SUITABILITY_AS_LF, CaseFileCategory.CORRESPONDENCE),
            Arguments.of(DocumentType.LEGAL_AID_CERTIFICATE, CaseFileCategory.CORRESPONDENCE),
            Arguments.of(DocumentType.POLICE_REPORT, null),
            Arguments.of(DocumentType.CLAIM, CaseFileCategory.STATEMENTS_OF_CASE),
            Arguments.of(DocumentType.DEFENDANT_ACCESS_CODE, null),
            Arguments.of(DocumentType.DOCUMENTS_SUPPORTING_A_COUNTERCLAIM, null),
            Arguments.of(DocumentType.GAS_SAFETY_REPORT, CaseFileCategory.PROPERTY_DOCUMENTS),
            Arguments.of(DocumentType.ELECTRICAL_INSTALLATION_CONDITION, CaseFileCategory.PROPERTY_DOCUMENTS),
            Arguments.of(DocumentType.DEFENDANT_RESPONSE, CaseFileCategory.STATEMENTS_OF_CASE),
            Arguments.of(DocumentType.NOTICE_OF_HEARING, CaseFileCategory.ORDERS_AND_NOTICE_OF_HEARINGS),
            Arguments.of(DocumentType.WITH_NOTICE_ORDER, CaseFileCategory.ORDERS_AND_NOTICE_OF_HEARINGS),
            Arguments.of(DocumentType.WITHOUT_NOTICE_ORDER, CaseFileCategory.ORDERS_AND_NOTICE_OF_HEARINGS),
            Arguments.of(DocumentType.NOTICE_OF_ALLOCATION_TO_TRACK, CaseFileCategory.ORDERS_AND_NOTICE_OF_HEARINGS),
            Arguments.of(DocumentType.OTHER, null),
            Arguments.of(DocumentType.GENERAL_APPLICATION, CaseFileCategory.APPLICATIONS),
            Arguments.of(DocumentType.WRIT_OF_POSSESSION, CaseFileCategory.ENFORCEMENT),
            Arguments.of(DocumentType.WARRANT_OF_POSSESSION, CaseFileCategory.ENFORCEMENT),
            Arguments.of(DocumentType.RISK_ASSESSMENT, CaseFileCategory.ENFORCEMENT)
        );
    }

    private static Stream<Arguments> caseworkerDocumentTypeScenarios() {
        return Stream.of(
            Arguments.of(CaseworkerDocumentType.WITNESS_STATEMENT, DocumentType.WITNESS_STATEMENT),
            Arguments.of(CaseworkerDocumentType.RENT_STATEMENT, DocumentType.RENT_STATEMENT),
            Arguments.of(CaseworkerDocumentType.TENANCY_AGREEMENT, DocumentType.TENANCY_AGREEMENT),
            Arguments.of(CaseworkerDocumentType.OCCUPATION_LICENCE, DocumentType.OCCUPATION_LICENCE),
            Arguments.of(CaseworkerDocumentType.CERTIFICATE_OF_SERVICE, DocumentType.CERTIFICATE_OF_SERVICE),
            Arguments.of(
                CaseworkerDocumentType.ENERGY_PERFORMANCE_CERTIFICATE,
                DocumentType.ENERGY_PERFORMANCE_CERTIFICATE
            ),
            Arguments.of(CaseworkerDocumentType.GAS_SAFETY_CERTIFICATE, DocumentType.GAS_SAFETY_CERTIFICATE),
            Arguments.of(CaseworkerDocumentType.EICR_REPORT, DocumentType.EICR_REPORT),
            Arguments.of(
                CaseworkerDocumentType.CORRESPONDENCE_BETWEEN_PARTIES,
                DocumentType.CORRESPONDENCE_BETWEEN_PARTIES
            ),
            Arguments.of(
                CaseworkerDocumentType.CORRESPONDENCE_FROM_CLAIMANT,
                DocumentType.CORRESPONDENCE_FROM_CLAIMANT
            ),
            Arguments.of(
                CaseworkerDocumentType.CORRESPONDENCE_FROM_DEFENDANT,
                DocumentType.CORRESPONDENCE_FROM_DEFENDANT
            ),
            Arguments.of(CaseworkerDocumentType.POSSESSION_NOTICE, DocumentType.POSSESSION_NOTICE),
            Arguments.of(
                CaseworkerDocumentType.NOTICE_FOR_SERVICE_OUT_OF_JURISDICTION,
                DocumentType.NOTICE_FOR_SERVICE_OUT_OF_JURISDICTION
            ),
            Arguments.of(CaseworkerDocumentType.PHOTOGRAPHIC_EVIDENCE, DocumentType.PHOTOGRAPHIC_EVIDENCE),
            Arguments.of(CaseworkerDocumentType.INSPECTION_OR_REPORT, DocumentType.INSPECTION_OR_REPORT),
            Arguments.of(CaseworkerDocumentType.AMENDED_CLAIM_FORM, DocumentType.AMENDED_CLAIM_FORM),
            Arguments.of(CaseworkerDocumentType.PART_20_COUNTERCLAIM, DocumentType.PART_20_COUNTERCLAIM),
            Arguments.of(
                CaseworkerDocumentType.CERTIFICATE_OF_SUITABILITY_AS_LF,
                DocumentType.CERTIFICATE_OF_SUITABILITY_AS_LF
            ),
            Arguments.of(CaseworkerDocumentType.LEGAL_AID_CERTIFICATE, DocumentType.LEGAL_AID_CERTIFICATE),
            Arguments.of(CaseworkerDocumentType.NOTICE_OF_HEARING, DocumentType.NOTICE_OF_HEARING),
            Arguments.of(CaseworkerDocumentType.WITH_NOTICE_ORDER, DocumentType.WITH_NOTICE_ORDER),
            Arguments.of(CaseworkerDocumentType.WITHOUT_NOTICE_ORDER, DocumentType.WITHOUT_NOTICE_ORDER),
            Arguments.of(
                CaseworkerDocumentType.NOTICE_OF_ALLOCATION_TO_TRACK,
                DocumentType.NOTICE_OF_ALLOCATION_TO_TRACK
            ),
            Arguments.of(CaseworkerDocumentType.OTHER, DocumentType.OTHER)
        );
    }

    private static Stream<Arguments> requiredDocumentsWalesScenarios() {
        return Stream.of(
            Arguments.of(DocumentType.ENERGY_PERFORMANCE_CERTIFICATE),
            Arguments.of(DocumentType.GAS_SAFETY_CERTIFICATE),
            Arguments.of(DocumentType.EICR_REPORT)
        );
    }

    private static WalesDocuments buildRequiredDocumentsWales(DocumentType documentType,
                                                              List<ListValue<Document>> documents) {
        return switch (documentType) {
            case ENERGY_PERFORMANCE_CERTIFICATE -> WalesDocuments.builder().energyPerformance(documents).build();
            case GAS_SAFETY_CERTIFICATE -> WalesDocuments.builder().gasSafetyReport(documents).build();
            case EICR_REPORT ->
                WalesDocuments.builder().electricalInstallation(documents).build();
            default -> throw new IllegalArgumentException("Unsupported document type: " + documentType);
        };
    }

}
