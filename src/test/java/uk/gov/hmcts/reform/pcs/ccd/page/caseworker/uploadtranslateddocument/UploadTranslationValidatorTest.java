package uk.gov.hmcts.reform.pcs.ccd.page.caseworker.uploadtranslateddocument;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.ClaimTranslatedDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.ClaimTranslationType;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslationLanguage;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslationRelatesToKind;

import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.reform.pcs.ccd.page.caseworker.uploadtranslateddocument.UploadTranslationValidator.DOCUMENT_REQUIRED;
import static uk.gov.hmcts.reform.pcs.ccd.page.caseworker.uploadtranslateddocument.UploadTranslationValidator.LANGUAGE_REQUIRED;
import static uk.gov.hmcts.reform.pcs.ccd.page.caseworker.uploadtranslateddocument.UploadTranslationValidator.PDF_REQUIRED;
import static uk.gov.hmcts.reform.pcs.ccd.page.caseworker.uploadtranslateddocument.UploadTranslationValidator.TOO_MANY_DOCUMENTS;
import static uk.gov.hmcts.reform.pcs.ccd.page.caseworker.uploadtranslateddocument.UploadTranslationValidator.WHAT_TRANSLATED_REQUIRED;

class UploadTranslationValidatorTest {

    private final UploadTranslationValidator underTest = new UploadTranslationValidator();

    @Test
    void shouldPassACompleteFirstDocument() {
        assertThat(underTest.validate(mainClaim(document("claim.pdf")))).isEmpty();
    }

    @Test
    void shouldAcceptAnUpperCasePdfExtension() {
        assertThat(underTest.validate(mainClaim(document("CLAIM.PDF")))).isEmpty();
    }

    @Test
    void shouldGiveEachTicketErrorForAnEmptyFirstDocument() {
        TranslatedDocumentDetails details = TranslatedDocumentDetails.builder()
            .relatesToKind(TranslationRelatesToKind.MAIN_CLAIM)
            .build();

        assertThat(underTest.validate(details))
            .containsExactly(DOCUMENT_REQUIRED, LANGUAGE_REQUIRED, WHAT_TRANSLATED_REQUIRED);
    }

    @Test
    void shouldRejectAFileThatIsNotAPdf() {
        assertThat(underTest.validate(mainClaim(document("claim.docx")))).containsExactly(PDF_REQUIRED);
    }

    @Test
    void shouldNotAskWhatWasTranslatedForOther() {
        TranslatedDocumentDetails details = TranslatedDocumentDetails.builder()
            .relatesToKind(TranslationRelatesToKind.OTHER)
            .document(document("rent statement.pdf"))
            .language(TranslationLanguage.WELSH)
            .build();

        assertThat(underTest.validate(details)).isEmpty();
    }

    @Test
    void shouldCheckEachAdditionalDocumentAndReportEachErrorOnce() {
        TranslatedDocumentDetails details = mainClaim(document("claim.pdf"));
        details.setAddAnother(VerticalYesNo.YES);
        details.setAdditionalClaimDocuments(List.of(
            item(ClaimTranslatedDocument.builder().document(document("a.png")).build()),
            item(ClaimTranslatedDocument.builder().document(document("b.png")).build())));

        assertThat(underTest.validate(details))
            .containsExactly(PDF_REQUIRED, LANGUAGE_REQUIRED, WHAT_TRANSLATED_REQUIRED);
    }

    @Test
    void shouldAllow25DocumentsInTotal() {
        assertThat(underTest.validate(withAdditional(24))).isEmpty();
    }

    @Test
    void shouldRejectMoreThan25DocumentsInTotal() {
        assertThat(underTest.validate(withAdditional(25))).containsExactly(TOO_MANY_DOCUMENTS);
    }

    private static TranslatedDocumentDetails withAdditional(int count) {
        TranslatedDocumentDetails details = mainClaim(document("claim.pdf"));
        details.setAddAnother(VerticalYesNo.YES);
        details.setAdditionalClaimDocuments(IntStream.range(0, count)
            .mapToObj(i -> item(ClaimTranslatedDocument.builder()
                .document(document("doc" + i + ".pdf"))
                .language(TranslationLanguage.ENGLISH)
                .whatTranslated(ClaimTranslationType.SUPPORTING_DOCUMENT)
                .build()))
            .toList());
        return details;
    }

    private static TranslatedDocumentDetails mainClaim(Document document) {
        return TranslatedDocumentDetails.builder()
            .relatesToKind(TranslationRelatesToKind.MAIN_CLAIM)
            .document(document)
            .language(TranslationLanguage.WELSH)
            .claimTranslationType(ClaimTranslationType.CLAIM_FORM)
            .addAnother(VerticalYesNo.NO)
            .build();
    }

    private static <T> ListValue<T> item(T value) {
        return ListValue.<T>builder().value(value).build();
    }

    private static Document document(String filename) {
        return Document.builder().filename(filename).url("http://dm/documents/1").build();
    }
}
