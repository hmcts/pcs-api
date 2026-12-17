package uk.gov.hmcts.reform.pcs.ccd.view;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.CaseworkerRoles;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.OrderRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.UserRoleService;
import uk.gov.hmcts.reform.pcs.ccd.service.UserRoles;
import uk.gov.hmcts.reform.pcs.ccd.service.accesscode.AccessCodeFormDocumentGenerator;
import uk.gov.hmcts.reform.pcs.ccd.service.accesscode.AccessCodeLetterLanguage;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.EnforcementDocumentVisibilityService;
import uk.gov.hmcts.reform.pcs.ccd.service.genapp.GenAppVisibilityService;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DocumentsViewTest {

    private static final String CURRENT_USER_ID = UUID.randomUUID().toString();
    private static final long TEST_CASE_REFERENCE = 123456789L;
    private static final String ORGANISATION_ID = "org";

    @Mock
    private UserRoleService userRoleService;
    @Mock
    private GenAppVisibilityService genAppVisibilityService;
    @Mock
    private PcsCaseEntity pcsCaseEntity;
    @Mock
    private SecurityContextService securityContextService;
    @Mock
    private EnforcementDocumentVisibilityService enforcementDocumentVisibilityService;

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private FeatureToggleService featureToggleService;

    private PCSCase pcsCase;

    private DocumentsView underTest;

    @BeforeEach
    void setUp() {
        lenient().when(pcsCaseEntity.getCaseReference()).thenReturn(TEST_CASE_REFERENCE);
        lenient().when(userRoleService.getCurrentUserCaseRoles(TEST_CASE_REFERENCE))
            .thenReturn(new UserRoles(CURRENT_USER_ID, List.of()));

        pcsCase = PCSCase.builder().build();

        underTest = new DocumentsView(userRoleService, genAppVisibilityService,
            enforcementDocumentVisibilityService, new UploadTimestampProvider(), securityContextService,
            orderRepository, featureToggleService);
    }

    @Test
    void shouldMapDocuments() {
        // Given
        Instant submittedDate = Instant.parse("2026-05-14T09:30:00Z");
        UUID document1Id = UUID.randomUUID();
        DocumentEntity entity1 = DocumentEntity.builder()
            .id(document1Id)
            .fileName("doc1.pdf")
            .url("url1")
            .binaryUrl("binary url1")
            .categoryId("category 1")
            .submittedDate(submittedDate)
            .build();

        UUID document2Id = UUID.randomUUID();
        DocumentEntity entity2 = DocumentEntity.builder()
            .id(document2Id)
            .fileName("doc2.pdf")
            .url("url2")
            .binaryUrl("binary url2")
            .categoryId("category 2")
            .build();

        when(pcsCaseEntity.getDocuments()).thenReturn(List.of(entity1, entity2));

        // When
        underTest.setCaseFields(pcsCase, pcsCaseEntity, ORGANISATION_ID);

        // Then
        List<ListValue<Document>> allDocuments = pcsCase.getAllDocuments();
        assertThat(allDocuments).hasSize(2);

        ListValue<Document> document1ListValue = allDocuments.get(0);
        ListValue<Document> document2ListValue = allDocuments.get(1);

        assertThat(document1ListValue.getId()).isEqualTo(document1Id.toString());
        assertThat(document1ListValue.getValue())
            .satisfies(
                document -> {
                    assertThat(document.getFilename()).isEqualTo("doc1.pdf");
                    assertThat(document.getUrl()).isEqualTo("url1");
                    assertThat(document.getBinaryUrl()).isEqualTo("binary url1");
                    assertThat(document.getCategoryId()).isEqualTo("category 1");
                    assertThat(document.getUploadTimestamp())
                        .isEqualTo(LocalDateTime.of(2026, 5, 14, 9, 30));
                }
            );

        assertThat(document2ListValue.getId()).isEqualTo(document2Id.toString());
        assertThat(document2ListValue.getValue())
            .satisfies(
                document -> {
                    assertThat(document.getFilename()).isEqualTo("doc2.pdf");
                    assertThat(document.getUrl()).isEqualTo("url2");
                    assertThat(document.getBinaryUrl()).isEqualTo("binary url2");
                    assertThat(document.getCategoryId()).isEqualTo("category 2");
                    assertThat(document.getUploadTimestamp()).isNull();
                }
            );

    }

    @Test
    void shouldHideEnforcementDocumentsWhenNotVisibleToTheUser() {
        DocumentEntity warrant = enforcementDocument(DocumentType.WARRANT_OF_POSSESSION);
        when(pcsCaseEntity.getDocuments()).thenReturn(List.of(warrant));
        when(enforcementDocumentVisibilityService.isEnforcementDocument(DocumentType.WARRANT_OF_POSSESSION))
            .thenReturn(true);
        when(enforcementDocumentVisibilityService.isVisibleToUser(List.of(), pcsCaseEntity, ORGANISATION_ID))
            .thenReturn(false);

        underTest.setCaseFields(pcsCase, pcsCaseEntity, ORGANISATION_ID);

        assertThat(pcsCase.getAllDocuments()).isEmpty();
        verify(enforcementDocumentVisibilityService).isVisibleToUser(List.of(), pcsCaseEntity, ORGANISATION_ID);
    }

    @Test
    void shouldShowEnforcementDocumentsWhenVisibleToTheUser() {
        DocumentEntity warrant = enforcementDocument(DocumentType.WARRANT_OF_POSSESSION);
        when(pcsCaseEntity.getDocuments()).thenReturn(List.of(warrant));
        when(enforcementDocumentVisibilityService.isEnforcementDocument(DocumentType.WARRANT_OF_POSSESSION))
            .thenReturn(true);
        when(enforcementDocumentVisibilityService.isVisibleToUser(List.of(), pcsCaseEntity, ORGANISATION_ID))
            .thenReturn(true);

        underTest.setCaseFields(pcsCase, pcsCaseEntity, ORGANISATION_ID);

        assertThat(pcsCase.getAllDocuments()).hasSize(1);
        verify(enforcementDocumentVisibilityService).isVisibleToUser(List.of(), pcsCaseEntity, ORGANISATION_ID);
    }

    private static DocumentEntity enforcementDocument(DocumentType type) {
        return DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName(type.getLabel() + ".pdf")
            .url("url")
            .type(type)
            .build();
    }

    @Test
    void shouldExcludeDefendantAccessCodeLetterFromCaseFile() {
        DocumentEntity accessCodePack = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName("access-code-letter.pdf")
            .url("pin-url")
            .type(DocumentType.DEFENDANT_ACCESS_CODE)
            .build();

        DocumentEntity visibleDocument = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName("claim.pdf")
            .url("claim-url")
            .categoryId("category")
            .build();

        when(pcsCaseEntity.getDocuments()).thenReturn(List.of(accessCodePack, visibleDocument));

        underTest.setCaseFields(pcsCase, pcsCaseEntity, ORGANISATION_ID);

        assertThat(pcsCase.getAllDocuments()).singleElement()
            .satisfies(document -> assertThat(document.getValue().getFilename()).isEqualTo("claim.pdf"));
        assertThat(pcsCase.getSystemDocuments()).isNull();
    }

    @Test
    void shouldKeepPostedPostedEvidenceOutOfTheCaseFileAndTheBundle() {
        DocumentEntity postedEvidence = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName("CPD-01-IN1-evidence.pdf")
            .url("evidence-url")
            .type(DocumentType.POSTED_EVIDENCE)
            .build();
        DocumentEntity visibleDocument = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName("claim.pdf")
            .url("claim-url")
            .categoryId("category")
            .build();
        when(pcsCaseEntity.getDocuments()).thenReturn(List.of(postedEvidence, visibleDocument));

        underTest.setCaseFields(pcsCase, pcsCaseEntity, ORGANISATION_ID);

        assertThat(pcsCase.getAllDocuments()).singleElement()
            .satisfies(document -> assertThat(document.getValue().getFilename()).isEqualTo("claim.pdf"));
        // What internal users see is also what goes in the case bundle.
        assertThat(DocumentsView.isVisibleToInternalReaders(postedEvidence)).isFalse();
    }

    @Test
    void shouldShowPostedEvidenceInCorrespondenceToUsersGrantedTheFlag() {
        DocumentEntity postedEvidence = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName("CPD-01-IN1-evidence.pdf")
            .url("evidence-url")
            .categoryId("correspondence")
            .type(DocumentType.POSTED_EVIDENCE)
            .build();
        DocumentEntity accessCodeLetter = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName("access-code.pdf")
            .url("access-code-url")
            .type(DocumentType.DEFENDANT_ACCESS_CODE)
            .build();
        when(pcsCaseEntity.getDocuments()).thenReturn(List.of(postedEvidence, accessCodeLetter));
        when(userRoleService.getCurrentUserCaseRoles(TEST_CASE_REFERENCE))
            .thenReturn(new UserRoles(CURRENT_USER_ID, List.of(CaseworkerRoles.CASEWORKER_ROLES[0].getRole())));
        when(featureToggleService.isEnabled(FeatureFlag.POSTED_EVIDENCE_CASE_FILE_VIEW)).thenReturn(true);

        underTest.setCaseFields(pcsCase, pcsCaseEntity, ORGANISATION_ID);

        // Access code letters stay out; the flag only shows posted evidence.
        assertThat(pcsCase.getAllDocuments()).singleElement()
            .satisfies(document -> {
                assertThat(document.getValue().getFilename()).isEqualTo("CPD-01-IN1-evidence.pdf");
                assertThat(document.getValue().getCategoryId()).isEqualTo("correspondence");
            });
        // The case bundle is unchanged.
        assertThat(DocumentsView.isVisibleToInternalReaders(postedEvidence)).isFalse();
    }

    @Test
    void shouldNotShowPostedEvidenceToAPartyEvenIfGrantedTheFlag() {
        DocumentEntity postedEvidence = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName("CPD-01-IN1-evidence.pdf")
            .url("evidence-url")
            .type(DocumentType.POSTED_EVIDENCE)
            .build();
        when(pcsCaseEntity.getDocuments()).thenReturn(List.of(postedEvidence));
        lenient().when(featureToggleService.isEnabled(FeatureFlag.POSTED_EVIDENCE_CASE_FILE_VIEW)).thenReturn(true);

        underTest.setCaseFields(pcsCase, pcsCaseEntity, ORGANISATION_ID);

        assertThat(pcsCase.getAllDocuments()).isEmpty();
    }

    @Test
    void shouldNotEvaluateThePostedEvidenceFlagForACaseWithoutPostedEvidence() {
        DocumentEntity claim = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName("claim.pdf")
            .url("claim-url")
            .categoryId("statementsOfCase")
            .build();
        when(pcsCaseEntity.getDocuments()).thenReturn(List.of(claim));

        underTest.setCaseFields(pcsCase, pcsCaseEntity, ORGANISATION_ID);

        assertThat(pcsCase.getAllDocuments()).singleElement()
            .satisfies(document -> assertThat(document.getValue().getCategoryId()).isEqualTo("statementsOfCase"));
        verifyNoInteractions(featureToggleService);
    }

    @Test
    void shouldLeavePostedPostedEvidenceOutOfTheSystemUsersDocuments() {
        DocumentEntity postedEvidence = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName("CPD-01-IN1-evidence.pdf")
            .url("evidence-url")
            .type(DocumentType.POSTED_EVIDENCE)
            .build();
        when(pcsCaseEntity.getDocuments()).thenReturn(List.of(postedEvidence));
        when(securityContextService.isIdamSystemUser()).thenReturn(true);

        underTest.setCaseFields(pcsCase, pcsCaseEntity, ORGANISATION_ID);

        assertThat(pcsCase.getSystemDocuments()).isEmpty();
    }

    @Test
    void shouldGiveTheSystemUserAccessCodeLettersAndInternallyVisibleDocumentsInSystemDocuments() {
        DocumentEntity accessCodeLetter = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName("access-code-letter.pdf")
            .url("pin-url")
            .type(DocumentType.DEFENDANT_ACCESS_CODE)
            .build();
        DocumentEntity issuedCounterClaimDocument = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName("issued-counter-claim.pdf")
            .url("issued-counter-claim-url")
            .counterClaim(CounterClaimEntity.builder().status(CounterClaimState.COUNTER_CLAIM_ISSUED).build())
            .build();
        DocumentEntity unissuedCounterClaimDocument = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName("counter-claim.pdf")
            .url("counter-claim-url")
            .counterClaim(CounterClaimEntity.builder().status(CounterClaimState.PENDING_COUNTER_CLAIM_ISSUED).build())
            .build();
        DocumentEntity withoutNoticeApplicationDocument = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName("without-notice.pdf")
            .url("without-notice-url")
            .generalApplication(GenAppEntity.builder().withoutNotice(VerticalYesNo.YES).build())
            .build();
        DocumentEntity unissuedApplicationDocument = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName("unissued-application.pdf")
            .url("unissued-application-url")
            .generalApplication(GenAppEntity.builder().withoutNotice(VerticalYesNo.NO).build())
            .build();
        when(pcsCaseEntity.getDocuments()).thenReturn(List.of(accessCodeLetter, issuedCounterClaimDocument,
            unissuedCounterClaimDocument, withoutNoticeApplicationDocument, unissuedApplicationDocument));
        when(securityContextService.isIdamSystemUser()).thenReturn(true);

        underTest.setCaseFields(pcsCase, pcsCaseEntity, ORGANISATION_ID);

        assertThat(pcsCase.getSystemDocuments())
            .extracting(document -> document.getValue().getFilename())
            .containsExactly("access-code-letter.pdf", "issued-counter-claim.pdf", "without-notice.pdf");
        // CCD strips allDocuments for the system user, so it is not built and no case roles are looked up.
        assertThat(pcsCase.getAllDocuments()).isNull();
        verifyNoInteractions(userRoleService);
    }

    @Test
    void shouldExcludeTheWelshAccessCodeLetterFromCaseFile() {
        DocumentEntity welshAccessCodeLetter = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName(AccessCodeFormDocumentGenerator.outputFileName(UUID.randomUUID(), AccessCodeLetterLanguage.WELSH))
            .language(AccessCodeLetterLanguage.WELSH)
            .url("welsh-pin-url")
            .type(DocumentType.DEFENDANT_ACCESS_CODE)
            .build();

        DocumentEntity visibleDocument = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName("claim.pdf")
            .url("claim-url")
            .categoryId("category")
            .build();

        when(pcsCaseEntity.getDocuments()).thenReturn(List.of(welshAccessCodeLetter, visibleDocument));

        underTest.setCaseFields(pcsCase, pcsCaseEntity, ORGANISATION_ID);

        assertThat(pcsCase.getAllDocuments()).singleElement()
            .satisfies(document -> assertThat(document.getValue().getFilename()).isEqualTo("claim.pdf"));
    }

    @Test
    void shouldShowBothAccessCodeLettersToTheSystemUser() {
        UUID partyId = UUID.randomUUID();
        DocumentEntity englishAccessCodeLetter = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName("Defendant Access Code " + partyId + ".pdf")
            .language(AccessCodeLetterLanguage.ENGLISH)
            .url("english-pin-url")
            .type(DocumentType.DEFENDANT_ACCESS_CODE)
            .build();
        DocumentEntity welshAccessCodeLetter = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName("Defendant Access Code Welsh " + partyId + ".pdf")
            .language(AccessCodeLetterLanguage.WELSH)
            .url("welsh-pin-url")
            .type(DocumentType.DEFENDANT_ACCESS_CODE)
            .build();
        when(pcsCaseEntity.getDocuments()).thenReturn(List.of(englishAccessCodeLetter, welshAccessCodeLetter));
        when(securityContextService.isIdamSystemUser()).thenReturn(true);

        underTest.setCaseFields(pcsCase, pcsCaseEntity, ORGANISATION_ID);

        assertThat(pcsCase.getSystemDocuments())
            .extracting(document -> document.getValue().getFilename())
            .containsExactlyInAnyOrder("Defendant Access Code " + partyId + ".pdf",
                                       "Defendant Access Code Welsh " + partyId + ".pdf");
    }

    @Test
    void shouldIncludePossessionNoticeInCaseDocuments() {
        DocumentEntity possessionNotice = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName("possession-notice.pdf")
            .url("possession-notice-url")
            .type(DocumentType.POSSESSION_NOTICE)
            .build();

        when(pcsCaseEntity.getDocuments()).thenReturn(List.of(possessionNotice));

        underTest.setCaseFields(pcsCase, pcsCaseEntity, ORGANISATION_ID);

        assertThat(pcsCase.getAllDocuments()).singleElement()
            .satisfies(document -> {
                assertThat(document.getId()).isEqualTo(possessionNotice.getId().toString());
                assertThat(document.getValue().getFilename()).isEqualTo("possession-notice.pdf");
                assertThat(document.getValue().getUrl()).isEqualTo("possession-notice-url");
            });
    }

    @Test
    void shouldReturnEmptyListWhenNoDocumentsExist() {
        // Given
        when(pcsCaseEntity.getDocuments()).thenReturn(List.of());

        // When
        underTest.setCaseFields(pcsCase, pcsCaseEntity, ORGANISATION_ID);

        // Then
        assertThat(pcsCase.getAllDocuments()).isEmpty();
    }

    @Test
    void shouldShowCounterClaimDocumentWhenStateIsIssued() {
        // Given
        CounterClaimEntity counterClaim = mock(CounterClaimEntity.class);
        when(counterClaim.getStatus()).thenReturn(CounterClaimState.COUNTER_CLAIM_ISSUED);

        DocumentEntity documentEntity = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .url("url1")
            .counterClaim(counterClaim)
            .build();

        when(pcsCaseEntity.getDocuments()).thenReturn(List.of(documentEntity));

        // When
        underTest.setCaseFields(pcsCase, pcsCaseEntity, ORGANISATION_ID);

        // Then
        assertThat(pcsCase.getAllDocuments()).hasSize(1);
    }

    @Test
    void shouldHideCounterClaimDocumentWhenStateIsNotIssued() {
        // Given
        CounterClaimEntity counterClaim = mock(CounterClaimEntity.class);
        when(counterClaim.getStatus()).thenReturn(CounterClaimState.PENDING_COUNTER_CLAIM_ISSUED);

        DocumentEntity documentEntity = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .url("url1")
            .counterClaim(counterClaim)
            .build();

        when(pcsCaseEntity.getDocuments()).thenReturn(List.of(documentEntity));

        // When
        underTest.setCaseFields(pcsCase, pcsCaseEntity, ORGANISATION_ID);

        // Then
        assertThat(pcsCase.getAllDocuments()).isEmpty();
    }

    @Test
    void shouldFilterGenAppDocumentsBasedOnVisibility() {
        // Given
        GenAppEntity genAppEntity1 = mock(GenAppEntity.class);
        when(genAppVisibilityService
                 .isGenAppDocumentVisibleToUser(genAppEntity1, CURRENT_USER_ID, ORGANISATION_ID, List.of()))
            .thenReturn(true);

        GenAppEntity genAppEntity2 = mock(GenAppEntity.class);
        when(genAppVisibilityService
                 .isGenAppDocumentVisibleToUser(genAppEntity2, CURRENT_USER_ID, ORGANISATION_ID, List.of()))
            .thenReturn(false);

        UUID document1Id = UUID.randomUUID();
        DocumentEntity documentEntity1 = DocumentEntity.builder()
            .id(document1Id)
            .url("url1")
            .generalApplication(genAppEntity1)
            .build();

        UUID document2Id = UUID.randomUUID();
        DocumentEntity documentEntity2 = DocumentEntity.builder()
            .id(document2Id)
            .url("url2")
            .generalApplication(genAppEntity2)
            .build();

        UUID document3Id = UUID.randomUUID();
        DocumentEntity documentEntity3 = DocumentEntity.builder()
            .id(document3Id)
            .url("url3")
            .generalApplication(genAppEntity1)
            .build();

        UUID document4Id = UUID.randomUUID();
        DocumentEntity documentEntity4 = DocumentEntity.builder()
            .id(document4Id)
            .url("url4")
            .generalApplication(null)
            .build();

        when(pcsCaseEntity.getDocuments()).thenReturn(
            List.of(documentEntity1, documentEntity2, documentEntity3, documentEntity4));

        // When
        underTest.setCaseFields(pcsCase, pcsCaseEntity, ORGANISATION_ID);

        // Then
        List<ListValue<Document>> allDocuments = pcsCase.getAllDocuments();
        assertThat(allDocuments)
            .extracting(ListValue::getValue)
            .extracting(Document::getUrl)
            .containsExactly("url1", "url3", "url4");
    }

    @Test
    void shouldHideDocumentLinkedToWithoutNoticeGenAppWhenGenAppIsNotVisibleToUser() {
        // Given
        GenAppEntity withoutNoticeGenApp = mock(GenAppEntity.class);
        when(genAppVisibilityService
                 .isGenAppDocumentVisibleToUser(withoutNoticeGenApp, CURRENT_USER_ID, ORGANISATION_ID, List.of()))
            .thenReturn(false);

        DocumentEntity documentEntity = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName("without notice application evidence.pdf")
            .url("without-notice-url")
            .generalApplication(withoutNoticeGenApp)
            .build();

        when(pcsCaseEntity.getDocuments()).thenReturn(List.of(documentEntity));

        // When
        underTest.setCaseFields(pcsCase, pcsCaseEntity, ORGANISATION_ID);

        // Then
        assertThat(pcsCase.getAllDocuments()).isEmpty();
    }

    @Test
    void shouldHideTranslationOfWithoutNoticeGenAppFromUserWhoCannotSeeTheGenApp() {
        // Given
        GenAppEntity withoutNoticeGenApp = mock(GenAppEntity.class);
        when(genAppVisibilityService
                 .isGenAppDocumentVisibleToUser(withoutNoticeGenApp, CURRENT_USER_ID, ORGANISATION_ID, List.of()))
            .thenReturn(false);

        DocumentEntity genAppTranslation = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName("application-cy.pdf")
            .url("ga-translation-url")
            .type(DocumentType.GENERAL_APPLICATION_TRANSLATED)
            .categoryId("uncategorisedDocuments")
            .generalApplication(withoutNoticeGenApp)
            .build();
        DocumentEntity claimTranslation = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName("claim-cy.pdf")
            .url("claim-translation-url")
            .type(DocumentType.CLAIM_TRANSLATED)
            .categoryId("uncategorisedDocuments")
            .build();

        when(pcsCaseEntity.getDocuments()).thenReturn(List.of(genAppTranslation, claimTranslation));

        // When
        underTest.setCaseFields(pcsCase, pcsCaseEntity, ORGANISATION_ID);

        // Then
        assertThat(pcsCase.getAllDocuments())
            .extracting(document -> document.getValue().getUrl())
            .containsExactly("claim-translation-url");
    }

    @Test
    void shouldHideStandaloneWithoutNoticeOrderWhenPartyScopedRuleDoesNotAllowAccess() {
        // Given
        PartyEntity relatedParty = PartyEntity.builder().id(UUID.randomUUID()).build();
        when(genAppVisibilityService
                 .isWithoutNoticeVisibleToUser(relatedParty, CURRENT_USER_ID, ORGANISATION_ID, List.of()))
            .thenReturn(false);

        DocumentEntity documentEntity = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName("without notice order.pdf")
            .url("without-notice-order-url")
            .type(DocumentType.WITHOUT_NOTICE_ORDER)
            .party(relatedParty)
            .build();

        when(pcsCaseEntity.getDocuments()).thenReturn(List.of(documentEntity));

        // When
        underTest.setCaseFields(pcsCase, pcsCaseEntity, ORGANISATION_ID);

        // Then
        assertThat(pcsCase.getAllDocuments()).isEmpty();
    }

    @Test
    void shouldShowStandaloneWithoutNoticeOrderWhenPartyScopedRuleAllowsAccess() {
        // Given
        PartyEntity relatedParty = PartyEntity.builder().id(UUID.randomUUID()).build();
        when(genAppVisibilityService
                 .isWithoutNoticeVisibleToUser(relatedParty, CURRENT_USER_ID, ORGANISATION_ID, List.of()))
            .thenReturn(true);

        DocumentEntity documentEntity = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName("without notice order.pdf")
            .url("without-notice-order-url")
            .type(DocumentType.WITHOUT_NOTICE_ORDER)
            .party(relatedParty)
            .build();

        when(pcsCaseEntity.getDocuments()).thenReturn(List.of(documentEntity));

        // When
        underTest.setCaseFields(pcsCase, pcsCaseEntity, ORGANISATION_ID);

        // Then
        assertThat(pcsCase.getAllDocuments()).singleElement()
            .satisfies(document -> assertThat(document.getValue().getFilename()).isEqualTo("without notice order.pdf"));
    }

    @ParameterizedTest(name = "visible to one of its parties: {0}")
    @ValueSource(booleans = {true, false})
    void shouldShowAGeneratedOrderOnlyToItsRecipients(boolean visibleToOne) {
        // Given
        PartyEntity served = PartyEntity.builder().id(UUID.randomUUID()).build();
        PartyEntity alsoServed = PartyEntity.builder().id(UUID.randomUUID()).build();
        when(genAppVisibilityService.isWithoutNoticeVisibleToUser(any(), eq(CURRENT_USER_ID), eq(ORGANISATION_ID),
            eq(List.of()))).thenAnswer(call -> visibleToOne && call.getArgument(0) == alsoServed);

        DocumentEntity documentEntity = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName("without notice order.pdf")
            .url("without-notice-order-url")
            .type(DocumentType.WITHOUT_NOTICE_ORDER)
            .build();

        when(orderRepository.findServedPartiesByDocumentIds(List.of(documentEntity.getId())))
            .thenReturn(Map.of(documentEntity.getId(), List.of(served, alsoServed)));
        when(pcsCaseEntity.getDocuments()).thenReturn(List.of(documentEntity));

        // When
        underTest.setCaseFields(pcsCase, pcsCaseEntity, ORGANISATION_ID);

        // Then
        assertThat(pcsCase.getAllDocuments()).hasSize(visibleToOne ? 1 : 0);
    }

    @Test
    void shouldNotLookUpAWithoutNoticeOrdersRecipientsForCourtStaff() {
        // Given
        String role = CaseworkerRoles.CASEWORKER_ROLES[0].getRole();
        when(userRoleService.getCurrentUserCaseRoles(TEST_CASE_REFERENCE))
            .thenReturn(new UserRoles(CURRENT_USER_ID, List.of(role)));
        when(genAppVisibilityService.isWithoutNoticeVisibleToUser(any(), eq(CURRENT_USER_ID), eq(ORGANISATION_ID),
            eq(List.of(role)))).thenReturn(true);
        DocumentEntity documentEntity = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName("without notice order.pdf")
            .type(DocumentType.WITHOUT_NOTICE_ORDER)
            .build();
        when(pcsCaseEntity.getDocuments()).thenReturn(List.of(documentEntity));

        // When
        underTest.setCaseFields(pcsCase, pcsCaseEntity, ORGANISATION_ID);

        // Then
        assertThat(pcsCase.getAllDocuments()).hasSize(1);
        verifyNoInteractions(orderRepository);
    }

    @ParameterizedTest(name = "court staff: {0}")
    @ValueSource(booleans = {true, false})
    void shouldShowAWithoutNoticeOrderWithNoPartyRecordedOnlyToCourtStaff(boolean courtStaff) {
        // Given
        when(genAppVisibilityService.isWithoutNoticeVisibleToUser(isNull(), eq(CURRENT_USER_ID), eq(ORGANISATION_ID),
            eq(List.of()))).thenReturn(courtStaff);

        DocumentEntity documentEntity = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName("without notice order.pdf")
            .url("without-notice-order-url")
            .type(DocumentType.WITHOUT_NOTICE_ORDER)
            .build();

        when(pcsCaseEntity.getDocuments()).thenReturn(List.of(documentEntity));

        // When
        underTest.setCaseFields(pcsCase, pcsCaseEntity, ORGANISATION_ID);

        // Then
        assertThat(pcsCase.getAllDocuments()).hasSize(courtStaff ? 1 : 0);
    }

    @ParameterizedTest(name = "[{index}] description={0} => isEmpty={1}")
    @MethodSource("descriptionProvider")
    void shouldCheckIfDescriptionIsEmpty(String description, boolean expectedEmpty) {
        // Given
        DocumentEntity documentEntity = DocumentEntity.builder()
                .description(description)
                .build();

        // When
        boolean result = DocumentsView.isDescriptionEmpty(documentEntity);

        // Then
        assertThat(result).isEqualTo(expectedEmpty);
    }

    private static Stream<Arguments> descriptionProvider() {
        return Stream.of(
                Arguments.of(null, true),
                Arguments.of("", true),
                Arguments.of("   ", true),
                Arguments.of("Valid description text", false)
        );
    }

}
