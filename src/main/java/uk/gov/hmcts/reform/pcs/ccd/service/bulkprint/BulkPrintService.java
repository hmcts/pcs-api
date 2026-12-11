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
    private static final String HLPAS_LEAFLET_NAME = "hlpas-legal-advice-leaflet.pdf";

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
    private final HlpasLeafletProvider hlpasLeafletProvider;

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
                            HlpasLeafletProvider hlpasLeafletProvider) {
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
        this.hlpasLeafletProvider = hlpasLeafletProvider;
    }

    public SentLetter sendPack(PcsCaseEntity pcsCase, PartyEntity recipient, LetterType letterType,
                         String recipientName, AddressUK address, List<DocumentEntity> documents) {
        return sendPack(pcsCase, recipient, letterType, recipientName, address, documents, List.of(), false);
    }

    /**
     * Sends the pack. Evidence, a subset of {@code documents}, goes in a print-ready letter only while the letter
     * stays within {@link #claimPackMaxPages} pages and every piece of evidence can be printed; otherwise the pack
     * goes without it, as it did before evidence was posted, and the returned letter says what was left out.
     * The HLPAS legal advice leaflet, when asked for, is added to every version of the letter.
     */
    public SentLetter sendPack(PcsCaseEntity pcsCase, PartyEntity recipient, LetterType letterType,
                               String recipientName, AddressUK address, List<DocumentEntity> documents,
                               List<DocumentEntity> evidence, boolean includeHlpasLeaflet) {
        requirePostalAddress(address, recipient);
        String caseReference = caseReferenceFormatter.formatCaseReferenceWithDashes(pcsCase.getCaseReference());
        final byte[] coversheet = coversheetProvider.render(recipientName, address, caseReference);
        String title = letterType.getCode() + " " + caseReference;
        if (!evidence.isEmpty() && printReady(letterType)) {
            String reason = oversizeEvidence(evidence);
            if (reason == null) {
                try {
                    BulkPrintLetterAssembler.AssembledLetter letter = letterAssembler.assembleLetter(title,
                        coversheet, letterDocuments(pcsCase, recipient, letterType, recipientName, address,
                            caseReference, documents, includeHlpasLeaflet));
                    if (letter.pageCount() <= claimPackMaxPages) {
                        return post(letterType, caseReference, recipientName, address, letter.pdf(), List.of());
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
            byte[] letterPdf = letterAssembler.assemble(title, coversheet, letterDocuments(pcsCase, recipient,
                letterType, recipientName, address, caseReference, withoutEvidence, includeHlpasLeaflet));
            return post(letterType, caseReference, recipientName, address, letterPdf, evidence);
        }
        List<BulkPrintLetterAssembler.LetterDocument> letterDocuments = letterDocuments(pcsCase, recipient,
            letterType, recipientName, address, caseReference, documents, includeHlpasLeaflet);
        byte[] letterPdf = printReady(letterType)
            ? letterAssembler.assemble(title, coversheet, letterDocuments)
            : mergeAsUploaded(coversheet, letterDocuments);
        return post(letterType, caseReference, recipientName, address, letterPdf, List.of());
    }

    private List<BulkPrintLetterAssembler.LetterDocument> letterDocuments(
        PcsCaseEntity pcsCase, PartyEntity recipient, LetterType letterType, String recipientName,
        AddressUK address, String caseReference, List<DocumentEntity> documents,
        boolean includeHlpasLeaflet) {
        List<BulkPrintLetterAssembler.LetterDocument> letterDocuments = new ArrayList<>();
        if (letterType.includesCoveringLetter()
            && featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)) {
            letterDocuments.add(new BulkPrintLetterAssembler.LetterDocument(
                "covering-letter.pdf", APPLICATION_PDF,
                coveringLetterProvider.render(pcsCase, recipient, recipientName, address, caseReference)));
        }
        documents.forEach(document -> letterDocuments.add(new BulkPrintLetterAssembler.LetterDocument(
            document.getFileName(), document.getContentType(),
            letterDocumentFetcher.fetchBytes(document.getDocumentId()))));
        addBlankForms(letterDocuments, letterType);
        if (includeHlpasLeaflet) {
            addHlpasLeaflet(letterDocuments, caseReference);
        }
        return letterDocuments;
    }

    private SentLetter post(LetterType letterType, String caseReference, String recipientName, AddressUK address,
                            byte[] letterPdf, List<DocumentEntity> leftOut) {
        Document mergedLetter = new Document(Base64.getEncoder().encodeToString(letterPdf), SINGLE_COPY);
        List<String> addressLines = addressLines(address);
        LetterV3 letter = new LetterV3(letterType.getCode(), List.of(mergedLetter),
            additionalData(caseReference, recipientName, addressLines));
        UUID letterId = sendLetterApi.sendLetter(authTokenGenerator.generate(), letter).letterId;
        return new SentLetter(letterId, recipientName, addressLines, leftOut);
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

    // Blank forms follow every document and precede only the HLPAS leaflet; each Welsh form follows its English one.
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

    private void addHlpasLeaflet(List<BulkPrintLetterAssembler.LetterDocument> letterDocuments,
                                 String caseReference) {
        hlpasLeafletProvider.getLeaflet().ifPresentOrElse(
            leaflet -> addBlankForm(letterDocuments, HLPAS_LEAFLET_NAME, leaflet),
            () -> log.warn("Claim pack for case {} posted without the HLPAS legal advice leaflet: none configured",
                caseReference));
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
