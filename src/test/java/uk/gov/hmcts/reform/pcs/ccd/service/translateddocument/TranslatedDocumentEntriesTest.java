package uk.gov.hmcts.reform.pcs.ccd.service.translateddocument;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.ClaimTranslatedDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.ClaimTranslationType;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.GenAppTranslatedDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.GenAppTranslationType;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.OtherTranslatedDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentEntry;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslationLanguage;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslationRelatesToKind;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class TranslatedDocumentEntriesTest {

    private static final Document FIRST = document("first.pdf");
    private static final Document SECOND = document("second.pdf");

    @Test
    void shouldReturnNothingWithoutAKind() {
        assertThat(TranslatedDocumentEntries.of(null)).isEmpty();
        assertThat(TranslatedDocumentEntries.of(TranslatedDocumentDetails.builder().build())).isEmpty();
    }

    @Test
    void shouldReturnOnlyTheFirstDocumentWhenNoMoreAreAdded() {
        TranslatedDocumentDetails details = mainClaim(VerticalYesNo.NO);

        assertThat(TranslatedDocumentEntries.of(details))
            .extracting(TranslatedDocumentEntry::getDocument, TranslatedDocumentEntry::getLanguage,
                        TranslatedDocumentEntry::getWhatTranslated)
            .containsExactly(tuple(FIRST, TranslationLanguage.WELSH, ClaimTranslationType.CLAIM_FORM));
    }

    @Test
    void shouldAddTheAdditionalDocumentsForThePage1Answer() {
        TranslatedDocumentDetails details = mainClaim(VerticalYesNo.YES);

        assertThat(TranslatedDocumentEntries.of(details))
            .extracting(TranslatedDocumentEntry::getDocument, TranslatedDocumentEntry::getWhatTranslated)
            .containsExactly(
                tuple(FIRST, ClaimTranslationType.CLAIM_FORM),
                tuple(SECOND, ClaimTranslationType.SUPPORTING_DOCUMENT));
    }

    @Test
    void shouldIgnoreAnswersLeftFromAnotherKind() {
        TranslatedDocumentDetails details = mainClaim(VerticalYesNo.YES);
        details.setGenAppTranslationType(GenAppTranslationType.GENERAL_APPLICATION_FORM);
        details.setAdditionalGenAppDocuments(List.of(item(GenAppTranslatedDocument.builder()
            .document(document("stale.pdf")).build())));

        assertThat(TranslatedDocumentEntries.of(details))
            .extracting(TranslatedDocumentEntry::getDocument)
            .containsExactly(FIRST, SECOND);
    }

    @Test
    void shouldIgnoreAdditionalDocumentsWhenNoIsChosen() {
        assertThat(TranslatedDocumentEntries.of(mainClaim(VerticalYesNo.NO))).hasSize(1);
    }

    @Test
    void shouldHaveNoWhatTranslatedAnswerForOther() {
        TranslatedDocumentDetails details = TranslatedDocumentDetails.builder()
            .relatesToKind(TranslationRelatesToKind.OTHER)
            .document(FIRST)
            .language(TranslationLanguage.ENGLISH)
            .addAnother(VerticalYesNo.YES)
            .additionalOtherDocuments(List.of(item(OtherTranslatedDocument.builder()
                .document(SECOND).language(TranslationLanguage.WELSH).build())))
            .build();

        assertThat(TranslatedDocumentEntries.of(details))
            .extracting(TranslatedDocumentEntry::getDocument, TranslatedDocumentEntry::getWhatTranslated)
            .containsExactly(tuple(FIRST, null), tuple(SECOND, null));
    }

    private static TranslatedDocumentDetails mainClaim(VerticalYesNo addAnother) {
        return TranslatedDocumentDetails.builder()
            .relatesToKind(TranslationRelatesToKind.MAIN_CLAIM)
            .document(FIRST)
            .language(TranslationLanguage.WELSH)
            .claimTranslationType(ClaimTranslationType.CLAIM_FORM)
            .addAnother(addAnother)
            .additionalClaimDocuments(List.of(item(ClaimTranslatedDocument.builder()
                .document(SECOND)
                .language(TranslationLanguage.ENGLISH)
                .whatTranslated(ClaimTranslationType.SUPPORTING_DOCUMENT)
                .build())))
            .build();
    }

    private static <T> ListValue<T> item(T value) {
        return ListValue.<T>builder().id("1").value(value).build();
    }

    private static Document document(String filename) {
        return Document.builder().filename(filename).url("http://dm/documents/" + filename).build();
    }
}
