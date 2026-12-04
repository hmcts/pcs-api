package uk.gov.hmcts.reform.pcs.ccd.service.workallocation;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.reform.pcs.ccd.domain.WelshTranslation;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.OrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.OrderRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentIdExtractor;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.HearingNoticePersistenceService;
import uk.gov.hmcts.reform.pcs.ccd.service.order.OrderDocumentService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;

import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;

/**
 * Releases an order or hearing notice the Welsh Language Unit held, once it uploads the Welsh version: the Welsh
 * version is added to the case beside it, both become visible to whoever the original is for, they are emailed and
 * posted as the original would have been, and the unit's task for it closes. Released once: a document no longer
 * held cannot be released again, so a retry sends nothing twice.
 */
@Service
@AllArgsConstructor
public class WelshTranslationRelease {

    static final String NOT_AWAITING = "That document is no longer waiting for a Welsh translation. Choose another";

    private final WelshLanguageUnit welshLanguageUnit;
    private final OrderRepository orderRepository;
    private final OrderDocumentService orderDocumentService;
    private final HearingNoticePersistenceService hearingNoticePersistenceService;
    private final DocumentIdExtractor documentIdExtractor;
    private final PartyService partyService;

    /** The held documents the unit can upload a Welsh version of, oldest first; null when there are none. */
    public DynamicStringList choices(PcsCaseEntity pcsCase) {
        var held = WelshLanguageUnit.awaitingTranslation(pcsCase).stream()
            .sorted(Comparator.comparing(DocumentEntity::getSubmittedDate,
                Comparator.nullsLast(Comparator.naturalOrder())))
            .map(document -> new DynamicStringListElement(document.getId().toString(), label(document)))
            .toList();
        return held.isEmpty() ? null : DynamicStringList.builder().listItems(held).build();
    }

    /**
     * Adds the Welsh version and sends both out.
     *
     * @throws IllegalArgumentException when the original is not held for a translation on this case
     */
    public DocumentEntity release(PcsCaseEntity pcsCase, UUID originalId, Document translation) {
        DocumentEntity original = WelshLanguageUnit.awaitingTranslation(pcsCase).stream()
            .filter(document -> document.getId().equals(originalId))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException(NOT_AWAITING));

        DocumentEntity welsh = DocumentEntity.builder()
            .url(translation.getUrl())
            .binaryUrl(translation.getBinaryUrl())
            .documentId(documentIdExtractor.extractDocumentId(translation.getUrl()))
            .fileName(translation.getFilename())
            .type(original.getType())
            .party(original.getParty())
            .categoryId(original.getCategoryId())
            .issueDate(original.getIssueDate())
            .translationOf(original)
            .build();
        pcsCase.addDocument(welsh);
        original.setWelshTranslation(WelshTranslation.RELEASED);

        Optional<OrderEntity> order = orderRepository.findByDocument_Id(original.getId());
        if (order.isPresent()) {
            orderDocumentService.send(order.get());
        } else {
            hearingNoticePersistenceService.send(pcsCase, original);
        }
        welshLanguageUnit.closeTaskFor(pcsCase, original, order.orElse(null));
        return welsh;
    }

    private String label(DocumentEntity document) {
        return document.getParty() == null
            ? document.getFileName()
            : "%s (for %s)".formatted(document.getFileName(), partyService.getPartyName(document.getParty()));
    }
}
