package uk.gov.hmcts.reform.pcs.ccd.service.translateddocument;

import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentEntry;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslationLanguage;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslationRelatesToKind;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslationType;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The translated documents being submitted: the first one, then the "Add new" ones for the page 1 answer.
 * The other kinds' fields and collections are ignored, as are the extra ones when "No" was chosen, so
 * answers left behind by changing page 1 or the Yes/No are never saved.
 */
public final class TranslatedDocumentEntries {

    private TranslatedDocumentEntries() {
    }

    public static List<TranslatedDocumentEntry> of(TranslatedDocumentDetails details) {
        if (details == null || details.getRelatesToKind() == null) {
            return List.of();
        }
        TranslationRelatesToKind kind = details.getRelatesToKind();

        List<TranslatedDocumentEntry> entries = new ArrayList<>();
        entries.add(new FirstEntry(details.getDocument(), details.getLanguage(), firstWhatTranslated(details, kind)));
        if (details.getAddAnother() == VerticalYesNo.YES) {
            entries.addAll(additional(details, kind));
        }
        return entries;
    }

    private static TranslationType firstWhatTranslated(TranslatedDocumentDetails details,
                                                       TranslationRelatesToKind kind) {
        return switch (kind) {
            case MAIN_CLAIM -> details.getClaimTranslationType();
            case GEN_APP -> details.getGenAppTranslationType();
            case COUNTERCLAIM -> details.getCounterclaimTranslationType();
            case RESPONSE -> details.getResponseTranslationType();
            case OTHER -> null;
        };
    }

    private static List<? extends TranslatedDocumentEntry> additional(TranslatedDocumentDetails details,
                                                                      TranslationRelatesToKind kind) {
        return switch (kind) {
            case MAIN_CLAIM -> unwrap(details.getAdditionalClaimDocuments());
            case GEN_APP -> unwrap(details.getAdditionalGenAppDocuments());
            case COUNTERCLAIM -> unwrap(details.getAdditionalCounterclaimDocuments());
            case RESPONSE -> unwrap(details.getAdditionalResponseDocuments());
            case OTHER -> unwrap(details.getAdditionalOtherDocuments());
        };
    }

    private static <T extends TranslatedDocumentEntry> List<T> unwrap(List<ListValue<T>> items) {
        if (items == null) {
            return List.of();
        }
        return items.stream()
            .filter(Objects::nonNull)
            .map(ListValue::getValue)
            .filter(Objects::nonNull)
            .toList();
    }

    private record FirstEntry(Document document, TranslationLanguage language, TranslationType whatTranslated)
        implements TranslatedDocumentEntry {

        @Override
        public Document getDocument() {
            return document;
        }

        @Override
        public TranslationLanguage getLanguage() {
            return language;
        }

        @Override
        public TranslationType getWhatTranslated() {
            return whatTranslated;
        }
    }
}
