package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.doctoolkit.DocToolkitException;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.service.coverletter.CoveringLetterProvider;
import uk.gov.hmcts.reform.pcs.ccd.service.coversheet.CoversheetProvider;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseReferenceFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentIdExtractor;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;
import uk.gov.hmcts.reform.sendletter.api.SendLetterApi;
import uk.gov.hmcts.reform.sendletter.api.model.v3.Document;
import uk.gov.hmcts.reform.sendletter.api.model.v3.LetterV3;

import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Assembles one pack — coversheet then documents, made into a single print-ready PDF by
 * {@link BulkPrintLetterAssembler} when {@link FeatureFlag#BULK_PRINT_2} is on, otherwise merged as uploaded by
 * {@link PdfMerger} — into a Send Letter letter and posts it. Recording the outcome is the caller's job.
 * Defendant claim packs also append the static blank defence and counterclaim forms after the case documents.
 * The Welsh pack appends each Welsh form after its English one.
 */
@Service
@Slf4j
public class BulkPrintService {

    private static final int SINGLE_COPY = 1;
    private static final String RECIPIENTS = "recipients";
    private static final String CASE_REFERENCE = "caseReference";
    private static final String APPLICATION_PDF = "application/pdf";
    private static final String BLANK_RESPONSE_FORM_NAME = "ONC-002R-defence-form.pdf";
    private static final String BLANK_RESPONSE_FORM_WELSH_NAME = "ONC-002RW-defence-form-welsh.pdf";
    private static final String BLANK_COUNTERCLAIM_FORM_NAME = "ONC-003-counterclaim.pdf";
    private static final String BLANK_COUNTERCLAIM_FORM_WELSH_NAME = "ONC-003-counterclaim-welsh.pdf";

    private final CoversheetProvider coversheetProvider;
    private final CoveringLetterProvider coveringLetterProvider;
    private final LetterDocumentFetcher letterDocumentFetcher;
    private final BulkPrintLetterAssembler letterAssembler;
    private final PdfMerger pdfMerger;
    private final SendLetterApi sendLetterApi;
    private final AuthTokenGenerator authTokenGenerator;
    private final CaseReferenceFormatter caseReferenceFormatter;
    private final FeatureToggleService featureToggleService;
    private final BlankClaimPackFormsProvider blankClaimPackFormsProvider;
    private final DocumentIdExtractor documentIdExtractor;
    private final PostedEvidenceStore postedEvidenceStore;

    // Xerox posts at most this many pages in one envelope; a claim pack with more goes without its evidence.
    @Value("${bulk-print.claim-pack-max-pages:150}")
    private int claimPackMaxPages = 150;

    public BulkPrintService(CoversheetProvider coversheetProvider,
                            CoveringLetterProvider coveringLetterProvider,
                            LetterDocumentFetcher letterDocumentFetcher,
                            BulkPrintLetterAssembler letterAssembler,
                            PdfMerger pdfMerger,
                            SendLetterApi sendLetterApi,
                            AuthTokenGenerator authTokenGenerator,
                            CaseReferenceFormatter caseReferenceFormatter,
                            FeatureToggleService featureToggleService,
                            BlankClaimPackFormsProvider blankClaimPackFormsProvider,
                            DocumentIdExtractor documentIdExtractor,
                            PostedEvidenceStore postedEvidenceStore) {
        this.coversheetProvider = coversheetProvider;
        this.coveringLetterProvider = coveringLetterProvider;
        this.letterDocumentFetcher = letterDocumentFetcher;
        this.letterAssembler = letterAssembler;
        this.pdfMerger = pdfMerger;
        this.sendLetterApi = sendLetterApi;
        this.authTokenGenerator = authTokenGenerator;
        this.caseReferenceFormatter = caseReferenceFormatter;
        this.featureToggleService = featureToggleService;
        this.blankClaimPackFormsProvider = blankClaimPackFormsProvider;
        this.documentIdExtractor = documentIdExtractor;
        this.postedEvidenceStore = postedEvidenceStore;
    }

    public SentLetter sendPack(PcsCaseEntity pcsCase, PartyEntity recipient, LetterType letterType,
                         String recipientName, AddressUK address, List<DocumentEntity> documents) {
        return sendPack(pcsCase, recipient, letterType, recipientName, address, documents, List.of());
    }

    /**
     * Sends the pack. Evidence, a subset of {@code documents}, goes in a print-ready letter only while the letter
     * stays within {@link #claimPackMaxPages} pages and every piece of evidence can be printed; otherwise the pack
     * goes without it, as it did before evidence was posted, and the returned letter says what was left out.
     */
    public SentLetter sendPack(PcsCaseEntity pcsCase, PartyEntity recipient, LetterType letterType,
                               String recipientName, AddressUK address, List<DocumentEntity> documents,
                               List<DocumentEntity> evidence) {
        requirePostalAddress(address, recipient);
        String caseReference = caseReferenceFormatter.formatCaseReferenceWithDashes(pcsCase.getCaseReference());
        final byte[] coversheet = coversheetProvider.render(recipientName, address, caseReference);
        String title = letterType.getCode() + " " + caseReference;
        if (!evidence.isEmpty() && printReady(letterType)) {
            String reason = oversizeEvidence(evidence);
            if (reason == null) {
                try {
                    BulkPrintLetterAssembler.AssembledLetter letter = printReadyLetter(title, coversheet,
                        letterDocuments(pcsCase, recipient, letterType, recipientName, address, caseReference,
                            documents, evidence));
                    if (letter.pageCount() <= claimPackMaxPages) {
                        return post(pcsCase, letterType, caseReference, recipientName, address, letter,
                            List.of());
                    }
                    reason = letter.pageCount() + " pages, over the " + claimPackMaxPages + " page limit";
                } catch (BulkPrintMergeException e) {
                    if (!unprintable(e)) {
                        throw e;
                    }
                    reason = e.getMessage();
                }
            }
            log.warn("Sending the claim pack without its evidence - case: {}, party: {}, letterType: {}: {}",
                pcsCase.getCaseReference(), recipient.getId(), letterType.getCode(), reason);
            List<DocumentEntity> withoutEvidence = documents.stream().filter(d -> !evidence.contains(d)).toList();
            BulkPrintLetterAssembler.AssembledLetter letter = printReadyLetter(title, coversheet,
                letterDocuments(pcsCase, recipient, letterType, recipientName, address, caseReference,
                    withoutEvidence, List.of()));
            return post(pcsCase, letterType, caseReference, recipientName, address, letter, evidence);
        }
        LetterDocuments letterDocuments = letterDocuments(pcsCase, recipient, letterType, recipientName, address,
            caseReference, documents, evidence);
        BulkPrintLetterAssembler.AssembledLetter letter = printReady(letterType)
            ? printReadyLetter(title, coversheet, letterDocuments)
            : new BulkPrintLetterAssembler.AssembledLetter(mergeAsUploaded(coversheet, letterDocuments.all()), 0);
        return post(pcsCase, letterType, caseReference, recipientName, address, letter, List.of());
    }

    /**
     * The print-ready letter. Its evidence, the only part changed for printing, is made print-ready on its own so
     * that whenever evidence is posted it is kept on the case as posted.
     */
    private BulkPrintLetterAssembler.AssembledLetter printReadyLetter(String title, byte[] coversheet,
                                                                     LetterDocuments letterDocuments) {
        return letterDocuments.evidence().isEmpty()
            ? letterAssembler.assembleLetter(title, coversheet, letterDocuments.all())
            : letterAssembler.assembleKeepingEvidence(title, coversheet, letterDocuments.before(),
                letterDocuments.evidence(), letterDocuments.after());
    }

    /**
     * The letter's documents in order, split around its evidence: the covering letter, access code letters and
     * claim form before it, the blank forms after it.
     */
    private LetterDocuments letterDocuments(
        PcsCaseEntity pcsCase, PartyEntity recipient, LetterType letterType, String recipientName,
        AddressUK address, String caseReference, List<DocumentEntity> documents, List<DocumentEntity> evidence) {
        List<BulkPrintLetterAssembler.LetterDocument> before = new ArrayList<>();
        List<BulkPrintLetterAssembler.LetterDocument> kept = new ArrayList<>();
        List<BulkPrintLetterAssembler.LetterDocument> after = new ArrayList<>();
        if (letterType.includesCoveringLetter()
            && featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)) {
            before.add(new BulkPrintLetterAssembler.LetterDocument(
                "covering-letter.pdf", APPLICATION_PDF,
                coveringLetterProvider.render(pcsCase, recipient, recipientName, address, caseReference)));
        }
        for (DocumentEntity document : documents) {
            boolean isEvidence = evidence.contains(document);
            if (!isEvidence && document.getType() == DocumentType.DEFENDANT_ACCESS_CODE && !kept.isEmpty()) {
                throw new IllegalStateException("An access code letter must come before the pack's evidence");
            }
            (isEvidence ? kept : kept.isEmpty() ? before : after).add(new BulkPrintLetterAssembler.LetterDocument(
                document.getFileName(), document.getContentType(),
                letterDocumentFetcher.fetchBytes(storeDocumentId(document))));
        }
        addBlankForms(after, letterType);
        return new LetterDocuments(before, kept, after);
    }

    private record LetterDocuments(List<BulkPrintLetterAssembler.LetterDocument> before,
                                   List<BulkPrintLetterAssembler.LetterDocument> evidence,
                                   List<BulkPrintLetterAssembler.LetterDocument> after) {

        List<BulkPrintLetterAssembler.LetterDocument> all() {
            List<BulkPrintLetterAssembler.LetterDocument> all = new ArrayList<>(before);
            all.addAll(evidence);
            all.addAll(after);
            return all;
        }
    }

    /**
     * Posts the letter. Evidence the letter was built to keep is stored first, so a letter is never posted
     * without it; it is attached to the case only once Send Letter has accepted the letter.
     */
    private SentLetter post(PcsCaseEntity pcsCase, LetterType letterType, String caseReference,
                            String recipientName, AddressUK address, BulkPrintLetterAssembler.AssembledLetter letter,
                            List<DocumentEntity> leftOut) {
        PostedEvidence postedEvidence = letter.evidence() == null ? null
            : postedEvidenceStore.store(letterType, letter.evidence());
        Document mergedLetter = new Document(Base64.getEncoder().encodeToString(letter.pdf()), SINGLE_COPY);
        List<String> addressLines = addressLines(address);
        LetterV3 letterV3 = new LetterV3(letterType.getCode(), List.of(mergedLetter),
            additionalData(caseReference, recipientName, addressLines));
        UUID letterId = sendLetterApi.sendLetter(authTokenGenerator.generate(), letterV3).letterId;
        return new SentLetter(letterId, recipientName, addressLines, leftOut, postedEvidence);
    }

    // Evidence the letter could never hold is not downloaded: the stored size alone puts it over the letter cap.
    private static String oversizeEvidence(List<DocumentEntity> evidence) {
        return evidence.stream()
            .filter(document -> document.getSize() != null
                && document.getSize() > BulkPrintLetterAssembler.MAX_LETTER_BYTES)
            .findFirst()
            .map(document -> "evidence " + document.getId() + " is " + document.getSize() + " bytes")
            .orElse(null);
    }

    // Failures that would recur on every retry: the letter is too big, or a document cannot be converted.
    private static boolean unprintable(BulkPrintMergeException e) {
        return e.getCause() instanceof DocToolkitException cause
            && !cause.isTransient()
            && (cause.reason() == DocToolkitException.Reason.OUTPUT_TOO_LARGE
                || cause.reason() == DocToolkitException.Reason.DOCUMENTS_FAILED);
    }

    /**
     * Whether the letter is made print-ready by {@link BulkPrintLetterAssembler}, which converts non-PDF evidence:
     * every letter with {@link FeatureFlag#BULK_PRINT_2}, or only defendant claim packs, which carry the evidence,
     * with {@link FeatureFlag#CLAIM_PACK_EVIDENCE}.
     */
    private boolean printReady(LetterType letterType) {
        return featureToggleService.isEnabled(FeatureFlag.BULK_PRINT_2)
            || featureToggleService.isEnabled(FeatureFlag.CLAIM_PACK_EVIDENCE)
            && (letterType == LetterType.DEFENDANT_CLAIM_PACK || letterType == LetterType.DEFENDANT_CLAIM_PACK_WELSH);
    }

    // Defence, counterclaim and later-linked uploads are saved without the store ID, only the URL, whose last
    // segment is the ID. They only go in a pack with bulk print 2 on; with it off, documents are fetched as before.
    private UUID storeDocumentId(DocumentEntity document) {
        if (document.getDocumentId() != null || !featureToggleService.isEnabled(FeatureFlag.BULK_PRINT_2)) {
            return document.getDocumentId();
        }
        if (StringUtils.isBlank(document.getUrl())) {
            throw new IllegalStateException("Document " + document.getId() + " has neither a store ID nor a URL");
        }
        return documentIdExtractor.extractDocumentId(document.getUrl());
    }

    /**
     * The letter as built before the print-ready assembler: every part merged as it is, which only works for PDFs.
     * Used for every other letter while {@link FeatureFlag#BULK_PRINT_2} is off.
     */
    private byte[] mergeAsUploaded(byte[] coversheet, List<BulkPrintLetterAssembler.LetterDocument> letterDocuments) {
        List<byte[]> pdfs = new ArrayList<>();
        pdfs.add(coversheet);
        letterDocuments.forEach(document -> pdfs.add(document.content()));
        return pdfMerger.merge(pdfs);
    }

    // Blank forms always go last, however many documents come before them; each Welsh form follows its English one.
    private void addBlankForms(List<BulkPrintLetterAssembler.LetterDocument> letterDocuments,
                               LetterType letterType) {
        if (letterType == LetterType.DEFENDANT_CLAIM_PACK) {
            addBlankForm(letterDocuments, BLANK_RESPONSE_FORM_NAME,
                blankClaimPackFormsProvider.getBlankResponseForm());
            addBlankForm(letterDocuments, BLANK_COUNTERCLAIM_FORM_NAME,
                blankClaimPackFormsProvider.getBlankCounterclaimForm());
        } else if (letterType == LetterType.DEFENDANT_CLAIM_PACK_WELSH) {
            addBlankForm(letterDocuments, BLANK_RESPONSE_FORM_NAME,
                blankClaimPackFormsProvider.getBlankResponseForm());
            addBlankForm(letterDocuments, BLANK_RESPONSE_FORM_WELSH_NAME,
                blankClaimPackFormsProvider.getBlankResponseFormWelsh());
            addBlankForm(letterDocuments, BLANK_COUNTERCLAIM_FORM_NAME,
                blankClaimPackFormsProvider.getBlankCounterclaimForm());
            addBlankForm(letterDocuments, BLANK_COUNTERCLAIM_FORM_WELSH_NAME,
                blankClaimPackFormsProvider.getBlankCounterclaimFormWelsh());
        }
    }

    private void addBlankForm(List<BulkPrintLetterAssembler.LetterDocument> letterDocuments,
                              String fileName, byte[] content) {
        letterDocuments.add(new BulkPrintLetterAssembler.LetterDocument(fileName, APPLICATION_PDF, content));
    }

    private void requirePostalAddress(AddressUK address, PartyEntity recipient) {
        if (address == null || StringUtils.isBlank(address.getAddressLine1())) {
            throw new MissingPostalAddressException("No postal address for party " + recipient.getId());
        }
    }

    private Map<String, Object> additionalData(String caseReference, String recipientName,
                                               List<String> addressLines) {
        List<String> recipients = new ArrayList<>();
        recipients.add(recipientName);
        recipients.addAll(addressLines);
        Map<String, Object> additionalData = new HashMap<>();
        additionalData.put(CASE_REFERENCE, caseReference);
        additionalData.put(RECIPIENTS, recipients);
        return additionalData;
    }

    private List<String> addressLines(AddressUK address) {
        return Stream.of(address.getAddressLine1(), address.getAddressLine2(), address.getAddressLine3(),
                address.getPostTown(), address.getPostCode())
            .filter(StringUtils::isNotBlank)
            .toList();
    }
}
