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
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.OtherTranslatedDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.ResponseTranslationType;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslationLanguage;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslationRelatesToKind;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.DocumentRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.accesscode.AccessCodeLetterLanguage;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentIdExtractor;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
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
        when(documentIdExtractor.extractDocumentId(anyString())).thenReturn(DOCUMENT_ID);
        when(documentRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void shouldSaveEachDocumentUncategorisedWithItsLanguageAndType() {
        TranslatedDocumentDetails details = TranslatedDocumentDetails.builder()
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
                        DocumentEntity::getType, DocumentEntity::getPcsCase)
            .containsExactly(tuple("defence-cy.pdf", "http://dm/documents/defence-cy.pdf",
                                   "http://dm/documents/defence-cy.pdf/binary", DOCUMENT_ID, "uncategorisedDocuments",
                                   AccessCodeLetterLanguage.WELSH, DocumentType.DEFENDANT_RESPONSE_TRANSLATED,
                                   pcsCase));
        assertThat(pcsCase.getDocuments()).containsExactlyElementsOf(saved);
    }

    @Test
    void shouldSaveOtherTranslationsAsSupportingDocuments() {
        TranslatedDocumentDetails details = TranslatedDocumentDetails.builder()
            .relatesToKind(TranslationRelatesToKind.OTHER)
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
            .extracting(DocumentEntity::getFileName, DocumentEntity::getLanguage, DocumentEntity::getType)
            .containsExactly(
                tuple("rent-cy.pdf", AccessCodeLetterLanguage.WELSH, DocumentType.SUPPORTING_DOCUMENT_TRANSLATED),
                tuple("rent-en.pdf", AccessCodeLetterLanguage.ENGLISH, DocumentType.SUPPORTING_DOCUMENT_TRANSLATED));
    }

    private static Document document(String filename) {
        String url = "http://dm/documents/" + filename;
        return Document.builder().filename(filename).url(url).binaryUrl(url + "/binary").build();
    }
}
