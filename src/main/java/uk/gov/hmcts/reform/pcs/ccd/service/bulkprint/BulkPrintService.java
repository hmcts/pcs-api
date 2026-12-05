package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.service.coverletter.CoveringLetterProvider;
import uk.gov.hmcts.reform.pcs.ccd.service.coversheet.CoversheetProvider;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseReferenceFormatter;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;
import uk.gov.hmcts.reform.sendletter.api.SendLetterApi;
import uk.gov.hmcts.reform.sendletter.api.model.v3.Document;
import uk.gov.hmcts.reform.sendletter.api.model.v3.LetterV3;

import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
public class BulkPrintService {

    private static final int SINGLE_COPY = 1;
    private static final String RECIPIENTS = "recipients";
    private static final String CASE_REFERENCE = "caseReference";
    private static final String APPLICATION_PDF = "application/pdf";
    private static final String BLANK_RESPONSE_FORM_NAME = "ONC-002R-defence-form.pdf";
    private static final String BLANK_RESPONSE_FORM_WELSH_NAME = "ONC-002RW-defence-form-welsh.pdf";
    private static final String BLANK_COUNTERCLAIM_FORM_NAME = "ONC-003-counterclaim.pdf";
    private static final String BLANK_COUNTERCLAIM_FORM_WELSH_NAME = "ONC-003-counterclaim-welsh.pdf";
    // What merging adds to the documents' own sizes (shared objects, the cross-reference table), with room to spare.
    private static final long LETTER_OVERHEAD_ALLOWANCE = 1024L * 1024;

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
    private final ClaimPackEvidence claimPackEvidence;
    private long maxLetterBytes = BulkPrintLetterAssembler.MAX_LETTER_BYTES;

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
                            ClaimPackEvidence claimPackEvidence) {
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
        this.claimPackEvidence = claimPackEvidence;
    }

    /** The largest letter posted with evidence; evidence that would take a letter past it is left out. */
    @Value("${bulk-print.max-letter-bytes:52428800}")
    void setMaxLetterBytes(long maxLetterBytes) {
        this.maxLetterBytes = maxLetterBytes;
    }

    public SentLetter sendPack(PcsCaseEntity pcsCase, PartyEntity recipient, LetterType letterType,
                         String recipientName, AddressUK address, List<DocumentEntity> documents) {
        return sendPack(pcsCase, recipient, letterType, recipientName, address, documents, Set.of());
    }

    /**
     * Posts one pack. Documents whose ids are in {@code evidenceIds} are the claimant's supporting evidence: each is
     * made print-ready on its own by {@link ClaimPackEvidence}, goes after the pack's own documents and before the
     * blank forms, and is left out, rather than holding back the pack, when it cannot be posted. A pack with no
     * evidence is built exactly as before.
     */
    public SentLetter sendPack(PcsCaseEntity pcsCase, PartyEntity recipient, LetterType letterType,
                               String recipientName, AddressUK address, List<DocumentEntity> documents,
                               Set<UUID> evidenceIds) {
        requirePostalAddress(address, recipient);
        String caseReference = caseReferenceFormatter.formatCaseReferenceWithDashes(pcsCase.getCaseReference());
        final String title = letterType.getCode() + " " + caseReference;
        final byte[] coversheet = coversheetProvider.render(recipientName, address, caseReference);
        List<BulkPrintLetterAssembler.LetterDocument> letterDocuments = new ArrayList<>();
        if (letterType.includesCoveringLetter()
            && featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)) {
            letterDocuments.add(new BulkPrintLetterAssembler.LetterDocument(
                "covering-letter.pdf", APPLICATION_PDF,
                coveringLetterProvider.render(pcsCase, recipient, recipientName, address, caseReference)));
        }
        List<DocumentEntity> evidence = documents.stream()
            .filter(document -> evidenceIds.contains(document.getId()))
            .toList();
        documents.stream()
            .filter(document -> !evidenceIds.contains(document.getId()))
            .forEach(document -> letterDocuments.add(new BulkPrintLetterAssembler.LetterDocument(
                document.getFileName(), document.getContentType(),
                letterDocumentFetcher.fetchBytes(document.getDocumentId()))));
        List<BulkPrintLetterAssembler.LetterDocument> blankForms = new ArrayList<>();
        addBlankForms(blankForms, letterType);
        boolean printReady = featureToggleService.isEnabled(FeatureFlag.BULK_PRINT_2);

        byte[] letterPdf;
        List<OmittedEvidence> omitted = new ArrayList<>();
        if (evidence.isEmpty()) {
            letterDocuments.addAll(blankForms);
            letterPdf = printReady
                ? letterAssembler.assemble(title, coversheet, letterDocuments)
                : mergeAsUploaded(coversheet, letterDocuments);
        } else {
            long packBytes = coversheet.length + totalBytes(letterDocuments) + totalBytes(blankForms);
            ClaimPackEvidence.Prepared prepared = claimPackEvidence.prepare(title, evidence,
                maxLetterBytes - packBytes - LETTER_OVERHEAD_ALLOWANCE);
            omitted.addAll(prepared.omitted());
            List<ClaimPackEvidence.Included> included = new ArrayList<>(prepared.included());
            letterPdf = withEvidence(title, coversheet, letterDocuments, included, blankForms, printReady);
            // The allowance covers what merging adds; should it not, the largest evidence makes way until it fits.
            while (letterPdf.length > maxLetterBytes && !included.isEmpty()) {
                ClaimPackEvidence.Included largest = included.stream()
                    .max(Comparator.comparingInt(item -> item.pdf().length)).orElseThrow();
                included.remove(largest);
                omitted.add(new OmittedEvidence(largest.document(), OmittedEvidence.Reason.LETTER_TOO_LARGE,
                    "the letter was " + letterPdf.length + " bytes with it, above the " + maxLetterBytes
                        + " byte limit"));
                letterPdf = withEvidence(title, coversheet, letterDocuments, included, blankForms, printReady);
            }
        }
        Document mergedLetter = new Document(Base64.getEncoder().encodeToString(letterPdf), SINGLE_COPY);

        List<String> addressLines = addressLines(address);
        LetterV3 letter = new LetterV3(letterType.getCode(), List.of(mergedLetter),
            additionalData(caseReference, recipientName, addressLines));
        UUID letterId = sendLetterApi.sendLetter(authTokenGenerator.generate(), letter).letterId;
        return new SentLetter(letterId, recipientName, addressLines, omitted);
    }

    /**
     * The pack's own documents as they would be posted without evidence, then each document of evidence starting on
     * a new sheet, then the blank forms. With bulk print 2 the whole letter is made print-ready; otherwise the pack's
     * own documents are merged exactly as they are today and the evidence, already print-ready, is added after them.
     */
    private byte[] withEvidence(String title, byte[] coversheet, List<BulkPrintLetterAssembler.LetterDocument> pack,
                                List<ClaimPackEvidence.Included> evidence,
                                List<BulkPrintLetterAssembler.LetterDocument> blankForms, boolean printReady) {
        List<BulkPrintLetterAssembler.LetterDocument> evidencePdfs = evidence.stream()
            .map(item -> new BulkPrintLetterAssembler.LetterDocument(item.document().getFileName(), APPLICATION_PDF,
                item.pdf()))
            .toList();
        if (printReady) {
            List<BulkPrintLetterAssembler.LetterDocument> all = new ArrayList<>(pack);
            all.addAll(evidencePdfs);
            all.addAll(blankForms);
            return letterAssembler.assemble(title, coversheet, all);
        }
        List<byte[]> pdfs = new ArrayList<>();
        pdfs.add(coversheet);
        pack.forEach(document -> pdfs.add(document.content()));
        if (!evidencePdfs.isEmpty() && pdfMerger.pageCount(pdfs) % 2 == 1) {
            // So the evidence starts on a new sheet when printed duplex, not on the back of the claim form.
            pdfs.add(PdfMerger.blankPage());
        }
        evidencePdfs.forEach(document -> pdfs.add(document.content()));
        blankForms.forEach(document -> pdfs.add(document.content()));
        return pdfMerger.merge(pdfs);
    }

    private static long totalBytes(List<BulkPrintLetterAssembler.LetterDocument> documents) {
        return documents.stream().mapToLong(document -> document.content().length).sum();
    }

    /**
     * The letter as built before the print-ready assembler: every part merged as it is, which only works for PDFs.
     * Used while {@link FeatureFlag#BULK_PRINT_2} is off.
     */
    private byte[] mergeAsUploaded(byte[] coversheet, List<BulkPrintLetterAssembler.LetterDocument> letterDocuments) {
        List<byte[]> pdfs = new ArrayList<>();
        pdfs.add(coversheet);
        letterDocuments.forEach(document -> pdfs.add(document.content()));
        return pdfMerger.merge(pdfs);
    }

    // Blank forms always go last, however many documents come before them; each Welsh form follows its English one.
    private void addBlankForms(List<BulkPrintLetterAssembler.LetterDocument> letterDocuments, LetterType letterType) {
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
