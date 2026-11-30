package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.service.coverletter.CoveringLetterProvider;
import uk.gov.hmcts.reform.pcs.ccd.service.coversheet.CoversheetProvider;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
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
                            DocumentIdExtractor documentIdExtractor) {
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
    }

    public UUID sendPack(PcsCaseEntity pcsCase, PartyEntity recipient, LetterType letterType,
                         String recipientName, AddressUK address, List<DocumentEntity> documents) {
        requirePostalAddress(address, recipient);
        String caseReference = caseReferenceFormatter.formatCaseReferenceWithDashes(pcsCase.getCaseReference());
        final byte[] coversheet = coversheetProvider.render(recipientName, address, caseReference);
        List<BulkPrintLetterAssembler.LetterDocument> letterDocuments = new ArrayList<>();
        if (letterType.includesCoveringLetter()
            && featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)) {
            letterDocuments.add(new BulkPrintLetterAssembler.LetterDocument(
                "covering-letter.pdf", APPLICATION_PDF,
                coveringLetterProvider.render(pcsCase, recipient, recipientName, address, caseReference)));
        }
        documents.forEach(document -> letterDocuments.add(new BulkPrintLetterAssembler.LetterDocument(
            document.getFileName(), document.getContentType(),
            letterDocumentFetcher.fetchBytes(storeDocumentId(document)))));
        addBlankForms(letterDocuments, letterType);
        byte[] letterPdf = featureToggleService.isEnabled(FeatureFlag.BULK_PRINT_2)
            ? letterAssembler.assemble(letterType.getCode() + " " + caseReference, coversheet, letterDocuments)
            : mergeAsUploaded(coversheet, letterDocuments);
        Document mergedLetter = new Document(Base64.getEncoder().encodeToString(letterPdf), SINGLE_COPY);

        LetterV3 letter = new LetterV3(letterType.getCode(), List.of(mergedLetter),
            additionalData(caseReference, recipientName, address));
        return sendLetterApi.sendLetter(authTokenGenerator.generate(), letter).letterId;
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

    private Map<String, Object> additionalData(String caseReference, String recipientName, AddressUK address) {
        Map<String, Object> additionalData = new HashMap<>();
        additionalData.put(CASE_REFERENCE, caseReference);
        additionalData.put(RECIPIENTS, recipients(recipientName, address));
        return additionalData;
    }

    private List<String> recipients(String recipientName, AddressUK address) {
        List<String> recipients = new ArrayList<>();
        recipients.add(recipientName);
        addIfPresent(recipients, address.getAddressLine1());
        addIfPresent(recipients, address.getAddressLine2());
        addIfPresent(recipients, address.getAddressLine3());
        addIfPresent(recipients, address.getPostTown());
        addIfPresent(recipients, address.getPostCode());
        return recipients;
    }

    private void addIfPresent(List<String> recipients, String value) {
        if (StringUtils.isNotBlank(value)) {
            recipients.add(value);
        }
    }
}
