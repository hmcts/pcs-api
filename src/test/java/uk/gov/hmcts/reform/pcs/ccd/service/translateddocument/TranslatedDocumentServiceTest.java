package uk.gov.hmcts.reform.pcs.ccd.service.translateddocument;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.ClaimTranslationType;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.CounterclaimTranslationType;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.GenAppTranslatedDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.GenAppTranslationType;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.OtherTranslatedDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.ResponseTranslationType;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslationLanguage;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslationRelatesToKind;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.DefendantResponseEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.DocumentRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.accesscode.AccessCodeLetterLanguage;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentIdExtractor;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TranslatedDocumentServiceTest {

    private static final long CASE_REFERENCE = 1234L;
    private static final UUID DOCUMENT_ID = UUID.randomUUID();

    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private DocumentRepository documentRepository;
    @Mock
    private DocumentIdExtractor documentIdExtractor;

    @InjectMocks
    private TranslatedDocumentService underTest;

    private final PcsCaseEntity pcsCase = new PcsCaseEntity();

    @BeforeEach
    void setUp() {
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCase);
        lenient().when(documentIdExtractor.extractDocumentId(anyString())).thenReturn(DOCUMENT_ID);
        lenient().when(documentRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void shouldSaveEachDocumentUncategorisedWithItsLanguageAndType() {
        DefendantResponseEntity response = DefendantResponseEntity.builder().id(7).build();
        pcsCase.getDefendantResponses().add(response);
        TranslatedDocumentDetails details = TranslatedDocumentDetails.builder()
            .relatesTo(relatesTo("RESPONSE:7"))
            .relatesToKind(TranslationRelatesToKind.RESPONSE)
            .document(document("defence-cy.pdf"))
            .language(TranslationLanguage.WELSH)
            .responseTranslationType(ResponseTranslationType.RESPONSE)
            .addAnother(VerticalYesNo.NO)
            .build();

        List<DocumentEntity> saved = underTest.saveTranslatedDocuments(CASE_REFERENCE, details);

        assertThat(saved)
            .extracting(DocumentEntity::getFileName, DocumentEntity::getUrl, DocumentEntity::getBinaryUrl,
                        DocumentEntity::getDocumentId, DocumentEntity::getCategoryId, DocumentEntity::getLanguage,
                        DocumentEntity::getType, DocumentEntity::getPcsCase, DocumentEntity::getDefendantResponse)
            .containsExactly(tuple("defence-cy.pdf", "http://dm/documents/defence-cy.pdf",
                                   "http://dm/documents/defence-cy.pdf/binary", DOCUMENT_ID, "uncategorisedDocuments",
                                   AccessCodeLetterLanguage.WELSH, DocumentType.DEFENDANT_RESPONSE_TRANSLATED,
                                   pcsCase, response));
        assertThat(pcsCase.getDocuments()).containsExactlyElementsOf(saved);
    }

    @Test
    void shouldLinkEveryTranslationToTheWithoutNoticeGenAppItTranslates() {
        // DocumentsView shows a document linked to a without-notice application only to who can see that application.
        GenAppEntity withoutNoticeGenApp = GenAppEntity.builder()
            .id(UUID.randomUUID())
            .withoutNotice(VerticalYesNo.YES)
            .build();
        GenAppEntity otherGenApp = GenAppEntity.builder().id(UUID.randomUUID()).build();
        pcsCase.getGenApps().add(otherGenApp);
        pcsCase.getGenApps().add(withoutNoticeGenApp);
        TranslatedDocumentDetails details = TranslatedDocumentDetails.builder()
            .relatesTo(relatesTo("GEN_APP:" + withoutNoticeGenApp.getId()))
            .relatesToKind(TranslationRelatesToKind.GEN_APP)
            .document(document("ga-cy.pdf"))
            .language(TranslationLanguage.WELSH)
            .genAppTranslationType(GenAppTranslationType.GENERAL_APPLICATION_FORM)
            .addAnother(VerticalYesNo.YES)
            .additionalGenAppDocuments(List.of(ListValue.<GenAppTranslatedDocument>builder()
                .value(GenAppTranslatedDocument.builder()
                    .document(document("ga-evidence-cy.pdf"))
                    .language(TranslationLanguage.WELSH)
                    .whatTranslated(GenAppTranslationType.SUPPORTING_DOCUMENT)
                    .build())
                .build()))
            .build();

        List<DocumentEntity> saved = underTest.saveTranslatedDocuments(CASE_REFERENCE, details);

        assertThat(saved)
            .extracting(DocumentEntity::getFileName, DocumentEntity::getGeneralApplication,
                        DocumentEntity::getCounterClaim, DocumentEntity::getDefendantResponse)
            .containsExactly(tuple("ga-cy.pdf", withoutNoticeGenApp, null, null),
                             tuple("ga-evidence-cy.pdf", withoutNoticeGenApp, null, null));
    }

    @Test
    void shouldLinkTranslationsToTheCounterclaimTheyTranslate() {
        CounterClaimEntity counterClaim = CounterClaimEntity.builder().id(UUID.randomUUID()).build();
        pcsCase.getCounterClaims().add(counterClaim);
        TranslatedDocumentDetails details = TranslatedDocumentDetails.builder()
            .relatesTo(relatesTo("COUNTERCLAIM:" + counterClaim.getId()))
            .relatesToKind(TranslationRelatesToKind.COUNTERCLAIM)
            .document(document("cc-cy.pdf"))
            .language(TranslationLanguage.WELSH)
            .counterclaimTranslationType(CounterclaimTranslationType.COUNTERCLAIM)
            .addAnother(VerticalYesNo.NO)
            .build();

        List<DocumentEntity> saved = underTest.saveTranslatedDocuments(CASE_REFERENCE, details);

        assertThat(saved)
            .extracting(DocumentEntity::getCounterClaim, DocumentEntity::getGeneralApplication)
            .containsExactly(tuple(counterClaim, null));
    }

    @Test
    void shouldLinkMainClaimTranslationsToTheMainClaimWithNoDescription() {
        ClaimEntity mainClaim = ClaimEntity.builder().id(UUID.randomUUID()).build();
        pcsCase.addClaim(mainClaim);
        TranslatedDocumentDetails details = TranslatedDocumentDetails.builder()
            .relatesTo(relatesTo("MAIN_CLAIM"))
            .relatesToKind(TranslationRelatesToKind.MAIN_CLAIM)
            .otherDocumentType("left over from choosing Other first")
            .document(document("claim-cy.pdf"))
            .language(TranslationLanguage.WELSH)
            .claimTranslationType(ClaimTranslationType.CLAIM_FORM)
            .addAnother(VerticalYesNo.NO)
            .build();

        List<DocumentEntity> saved = underTest.saveTranslatedDocuments(CASE_REFERENCE, details);

        assertThat(saved)
            .extracting(DocumentEntity::getType, DocumentEntity::getDescription, DocumentEntity::getClaim,
                        DocumentEntity::getGeneralApplication, DocumentEntity::getCounterClaim,
                        DocumentEntity::getDefendantResponse)
            .containsExactly(tuple(DocumentType.CLAIM_TRANSLATED, null, mainClaim, null, null, null));
    }

    @Test
    void shouldSaveOtherTranslationsAsSupportingDocumentsDescribedByWhatWasTyped() {
        TranslatedDocumentDetails details = TranslatedDocumentDetails.builder()
            .relatesTo(relatesTo("OTHER"))
            .relatesToKind(TranslationRelatesToKind.OTHER)
            .otherDocumentType("  rent statement ")
            .document(document("rent-cy.pdf"))
            .language(TranslationLanguage.WELSH)
            .addAnother(VerticalYesNo.YES)
            .additionalOtherDocuments(List.of(ListValue.<OtherTranslatedDocument>builder()
                .value(OtherTranslatedDocument.builder()
                    .document(document("rent-en.pdf"))
                    .language(TranslationLanguage.ENGLISH)
                    .build())
                .build()))
            .build();

        List<DocumentEntity> saved = underTest.saveTranslatedDocuments(CASE_REFERENCE, details);

        assertThat(saved)
            .extracting(DocumentEntity::getFileName, DocumentEntity::getLanguage, DocumentEntity::getType,
                        DocumentEntity::getDescription, DocumentEntity::getGeneralApplication)
            .containsExactly(
                tuple("rent-cy.pdf", AccessCodeLetterLanguage.WELSH, DocumentType.SUPPORTING_DOCUMENT_TRANSLATED,
                      "rent statement", null),
                tuple("rent-en.pdf", AccessCodeLetterLanguage.ENGLISH, DocumentType.SUPPORTING_DOCUMENT_TRANSLATED,
                      "rent statement", null));
        assertThat(saved).extracting(DocumentEntity::getClaim).containsOnlyNulls();
    }

    @Test
    void shouldNotSaveATranslationOfAGenAppThatIsNotOnTheCase() {
        pcsCase.getGenApps().add(GenAppEntity.builder().id(UUID.randomUUID()).build());
        UUID elsewhere = UUID.randomUUID();
        TranslatedDocumentDetails details = TranslatedDocumentDetails.builder()
            .relatesTo(relatesTo("GEN_APP:" + elsewhere))
            .relatesToKind(TranslationRelatesToKind.GEN_APP)
            .document(document("ga-cy.pdf"))
            .language(TranslationLanguage.WELSH)
            .genAppTranslationType(GenAppTranslationType.GENERAL_APPLICATION_FORM)
            .addAnother(VerticalYesNo.NO)
            .build();

        assertThatThrownBy(() -> underTest.saveTranslatedDocuments(CASE_REFERENCE, details))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("No general application " + elsewhere + " on this case");
        verifyNoInteractions(documentRepository);
    }

    private static DynamicStringList relatesTo(String code) {
        return DynamicStringList.builder()
            .value(DynamicStringListElement.builder().code(code).label(code).build())
            .build();
    }

    private static Document document(String filename) {
        String url = "http://dm/documents/" + filename;
        return Document.builder().filename(filename).url(url).binaryUrl(url + "/binary").build();
    }
}
