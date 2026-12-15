package uk.gov.hmcts.reform.pcs.ccd.domain.translation;

import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderStart;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * What the translation workspace is sent when it opens: the case, each of its translations as staff know them, waiting
 * ones first, and the one the link opened. Only those who may upload translations are sent it.
 */
public record TranslationStart(OrderStart.CaseContext caseContext, List<Translation> translations, UUID selected,
                               int descriptionLimit) {

    /** Pending until its translated document arrives, unless it is cancelled first. */
    public enum Status { PENDING, UPLOADED, CANCELLED }

    /**
     * A translation: of the document named as Case File View names it, or of something described, dated as the
     * document is (an order by the date it was made), for whom it is wanted, between which languages, and how far
     * it has got. Its source and translated documents are given by their document store links, which the page
     * fetches as the user.
     */
    public record Translation(UUID id, String name, LocalDate date, String dateLabel, String recipient,
                              LanguageUsed from, LanguageUsed to, Status status, Document source,
                              Document translated) {
    }

    /** A document as the document store has it, with its type and size where they are known. */
    public record Document(String url, String binaryUrl, String filename, String contentType, Long size) {
    }
}
