package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.doctoolkit.PdfResult;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.service.coverletter.CoveringLetterProvider;
import uk.gov.hmcts.reform.pcs.ccd.service.coversheet.CoversheetProvider;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseReferenceFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.BulkPrintLetterAssembler.LetterPart;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.PrintReadyBlankForms.BlankForm;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Assembles one pack — coversheet then documents, made into a single print-ready PDF by
 * {@link BulkPrintLetterAssembler} — into a Send Letter letter and posts it. Recording the outcome is the caller's job.
 * Defendant claim packs also append the static blank defence and counterclaim forms after the case documents.
 * The Welsh pack appends each Welsh form after its English one. Stored documents are streamed from CDAM and the
 * letter is streamed to Send Letter, so a pack is not held in memory.
 */
@Service
public class BulkPrintService {

    private static final String RECIPIENTS = "recipients";
    private static final String CASE_REFERENCE = "caseReference";

    private final CoversheetProvider coversheetProvider;
    private final CoveringLetterProvider coveringLetterProvider;
    private final BulkPrintLetterAssembler letterAssembler;
    private final SendLetterUploader sendLetterUploader;
    private final CaseReferenceFormatter caseReferenceFormatter;
    private final FeatureToggleService featureToggleService;

    public BulkPrintService(CoversheetProvider coversheetProvider,
                            CoveringLetterProvider coveringLetterProvider,
                            BulkPrintLetterAssembler letterAssembler,
                            SendLetterUploader sendLetterUploader,
                            CaseReferenceFormatter caseReferenceFormatter,
                            FeatureToggleService featureToggleService) {
        this.coversheetProvider = coversheetProvider;
        this.coveringLetterProvider = coveringLetterProvider;
        this.letterAssembler = letterAssembler;
        this.sendLetterUploader = sendLetterUploader;
        this.caseReferenceFormatter = caseReferenceFormatter;
        this.featureToggleService = featureToggleService;
    }

    public UUID sendPack(PcsCaseEntity pcsCase, PartyEntity recipient, LetterType letterType,
                         String recipientName, AddressUK address, List<DocumentEntity> documents) {
        requirePostalAddress(address, recipient);
        String caseReference = caseReferenceFormatter.formatCaseReferenceWithDashes(pcsCase.getCaseReference());
        final byte[] coversheet = coversheetProvider.render(recipientName, address, caseReference);
        List<LetterPart> parts = new ArrayList<>();
        if (letterType.includesCoveringLetter()
            && featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)) {
            parts.add(new LetterPart.Generated("covering-letter.pdf",
                coveringLetterProvider.render(pcsCase, recipient, recipientName, address, caseReference)));
        }
        documents.forEach(document -> parts.add(
            new LetterPart.Stored(document.getDocumentId(), document.getFileName())));
        addBlankForms(parts, letterType);
        try (PdfResult letter = letterAssembler.assemble(
            letterType.getCode() + " " + caseReference, coversheet, parts)) {
            return sendLetterUploader.send(letterType.getCode(), letter.file(),
                additionalData(caseReference, recipientName, address));
        }
    }

    // Blank forms always go last, however many documents come before them; each Welsh form follows its English one.
    private static void addBlankForms(List<LetterPart> parts, LetterType letterType) {
        List<BlankForm> forms = switch (letterType) {
            case DEFENDANT_CLAIM_PACK -> List.of(BlankForm.DEFENCE, BlankForm.COUNTERCLAIM);
            case DEFENDANT_CLAIM_PACK_WELSH -> List.of(BlankForm.DEFENCE, BlankForm.DEFENCE_WELSH,
                BlankForm.COUNTERCLAIM, BlankForm.COUNTERCLAIM_WELSH);
            default -> List.of();
        };
        forms.forEach(form -> parts.add(new LetterPart.Blank(form)));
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
