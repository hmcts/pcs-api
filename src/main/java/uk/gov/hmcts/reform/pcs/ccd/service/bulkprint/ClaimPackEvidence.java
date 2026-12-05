package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.doctoolkit.DocToolkitException;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.ArrayList;
import java.util.List;

/**
 * The claimant's supporting evidence in a defendant claim pack (HDPI-9548, HDPI-9818). Each document is fetched and
 * made print-ready on its own, so one that cannot be printed is left out on its own: the claim form, access code and
 * blank forms always go. Only a failure that a retry may cure (CDAM or Docmosis unavailable) fails the pack, which the
 * next sweep then retries whole, as for any other document.
 *
 * <p>A document is left out, and the defendant is posted the rest, when it:
 * <ul>
 *     <li>is larger than {@code bulk-print.evidence.max-file-bytes} as uploaded, checked from its metadata before
 *     anything is downloaded, so a huge upload can never exhaust the sweep's memory;</li>
 *     <li>no longer exists in CDAM;</li>
 *     <li>cannot be printed: a type the converter does not handle (audio, video), corrupt, or password protected;</li>
 *     <li>would take the letter over {@link BulkPrintLetterAssembler#MAX_LETTER_BYTES} with the documents before it.
 *     Later, smaller documents still go.</li>
 * </ul>
 * Every document left out is recorded on the pack's {@code PACK_SENT} row and logged as an error, so it can be
 * posted by hand.
 */
@Service
@Slf4j
public class ClaimPackEvidence {

    private final LetterDocumentFetcher letterDocumentFetcher;
    private final BulkPrintLetterAssembler letterAssembler;
    private final long maxFileBytes;

    public ClaimPackEvidence(LetterDocumentFetcher letterDocumentFetcher,
                             BulkPrintLetterAssembler letterAssembler,
                             @Value("${bulk-print.evidence.max-file-bytes:104857600}") long maxFileBytes) {
        this.letterDocumentFetcher = letterDocumentFetcher;
        this.letterAssembler = letterAssembler;
        this.maxFileBytes = maxFileBytes;
    }

    /** Whether claim packs carry the claimant's supporting evidence. */
    public static boolean enabled(FeatureToggleService featureToggleService) {
        return featureToggleService.isEnabled(FeatureFlag.CLAIM_PACK_EVIDENCE)
            || featureToggleService.isEnabled(FeatureFlag.BULK_PRINT_2);
    }

    /**
     * Makes each document print-ready, in order, within {@code budgetBytes} for all of them together.
     *
     * @throws BulkPrintMergeException when a retry may succeed; nothing should be posted this sweep
     */
    public Prepared prepare(String letterTitle, List<DocumentEntity> evidence, long budgetBytes) {
        List<Included> included = new ArrayList<>();
        List<OmittedEvidence> omitted = new ArrayList<>();
        long used = 0;
        for (DocumentEntity document : evidence) {
            Outcome outcome = printReady(letterTitle, document);
            if (outcome.omitted() != null) {
                omitted.add(outcome.omitted());
            } else if (used + outcome.pdf().length > budgetBytes) {
                omitted.add(new OmittedEvidence(document, OmittedEvidence.Reason.LETTER_TOO_LARGE,
                    outcome.pdf().length + " bytes print-ready; " + (budgetBytes - used)
                        + " bytes left of the letter's " + budgetBytes + " byte allowance for evidence"));
            } else {
                included.add(new Included(document, outcome.pdf()));
                used += outcome.pdf().length;
            }
        }
        return new Prepared(included, omitted);
    }

    private Outcome printReady(String letterTitle, DocumentEntity document) {
        long size;
        try {
            size = letterDocumentFetcher.sizeOf(document.getDocumentId());
        } catch (FeignException.NotFound e) {
            return omit(document, OmittedEvidence.Reason.NOT_FOUND, "CDAM has no document " + document.getDocumentId());
        }
        if (size > maxFileBytes) {
            return omit(document, OmittedEvidence.Reason.FILE_TOO_LARGE,
                size + " bytes uploaded, above the " + maxFileBytes + " byte limit for posting");
        }
        byte[] content;
        try {
            content = letterDocumentFetcher.fetchBytes(document.getDocumentId());
        } catch (FeignException.NotFound e) {
            return omit(document, OmittedEvidence.Reason.NOT_FOUND, "CDAM has no document " + document.getDocumentId());
        }
        try {
            BulkPrintLetterAssembler.LetterDocument upload = new BulkPrintLetterAssembler.LetterDocument(
                document.getFileName(), document.getContentType(), content);
            return new Outcome(letterAssembler.assembleEvidence(letterTitle, upload), null);
        } catch (DocToolkitException e) {
            if (e.isTransient()) {
                throw new BulkPrintMergeException("Could not convert evidence " + document.getId() + " for "
                    + letterTitle + " (will retry): " + e.getMessage(), e);
            }
            OmittedEvidence.Reason reason = e.reason() == DocToolkitException.Reason.OUTPUT_TOO_LARGE
                ? OmittedEvidence.Reason.LETTER_TOO_LARGE : OmittedEvidence.Reason.NOT_PRINTABLE;
            return omit(document, reason, e.getMessage());
        }
    }

    private static Outcome omit(DocumentEntity document, OmittedEvidence.Reason reason, String detail) {
        return new Outcome(null, new OmittedEvidence(document, reason, detail));
    }

    private record Outcome(byte[] pdf, OmittedEvidence omitted) {
    }

    /** One document of evidence made print-ready. */
    public record Included(DocumentEntity document, byte[] pdf) {
    }

    /** The evidence that goes, in order, and the evidence left out. */
    public record Prepared(List<Included> included, List<OmittedEvidence> omitted) {
    }
}
