package uk.gov.hmcts.reform.pcs.ccd.service.document;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.translation.TranslationStart;
import uk.gov.hmcts.reform.pcs.ccd.domain.translation.TranslationStart.Status;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentTranslationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.OrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.OrderRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static uk.gov.hmcts.reform.pcs.config.ClockConfiguration.UK_ZONE_ID;

/** A case's translations as staff see them: what each is of, its date, who it is for and how far it has got. */
@Service
@AllArgsConstructor
public class TranslationRows {

    static final String FOR_THE_COURT = "Court";
    static final String FOR_WELSH_PARTIES = "Parties who receive Welsh documents";

    private final OrderRepository orderRepository;
    private final PartyService partyService;

    /** The case's translations, pending ones first, each group oldest request first. */
    public List<TranslationStart.Translation> of(PcsCaseEntity pcsCase) {
        Map<UUID, DocumentEntity> documents = pcsCase.getDocuments().stream()
            .collect(Collectors.toMap(DocumentEntity::getId, Function.identity(), (first, second) -> first));
        String welshRecipients = welshRecipients(pcsCase);
        return pcsCase.getTranslations().stream()
            .sorted(Comparator
                .comparing((DocumentTranslationEntity translation) -> status(translation) != Status.PENDING)
                .thenComparing(DocumentTranslationEntity::getRequestedAt))
            .map(translation -> row(translation, documents, welshRecipients))
            .toList();
    }

    private TranslationStart.Translation row(DocumentTranslationEntity translation, Map<UUID, DocumentEntity> documents,
                                             String welshRecipients) {
        DocumentEntity source = translation.getDocument();
        Optional<OrderEntity> order = source == null ? Optional.empty()
            : orderRepository.findByDocument_Id(source.getId());
        LocalDate date = order.map(OrderEntity::getMadeOn).orElseGet(() -> dateOf(source));
        String dateLabel = date == null ? null : order.isPresent() ? "Order date" : "Date";
        DocumentEntity translated = translation.getTranslatedDocumentId() == null ? null
            : documents.get(translation.getTranslatedDocumentId());
        return new TranslationStart.Translation(
            translation.getId(),
            translation.sourceName(),
            date,
            dateLabel,
            translation.getToLanguage() == LanguageUsed.ENGLISH ? FOR_THE_COURT : welshRecipients,
            translation.getFromLanguage(),
            translation.getToLanguage(),
            status(translation),
            document(source),
            document(translated));
    }

    private String welshRecipients(PcsCaseEntity pcsCase) {
        String names = WelshParties.of(pcsCase).stream().map(partyService::getPartyName)
            .collect(Collectors.joining(", "));
        return names.isEmpty() ? FOR_WELSH_PARTIES : names;
    }

    private static Status status(DocumentTranslationEntity translation) {
        if (translation.getTranslatedDocumentId() != null) {
            return Status.UPLOADED;
        }
        return translation.getCancelledAt() == null ? Status.PENDING : Status.CANCELLED;
    }

    private static LocalDate dateOf(DocumentEntity document) {
        if (document == null) {
            return null;
        }
        if (document.getIssueDate() != null) {
            return document.getIssueDate();
        }
        return document.getSubmittedDate() == null ? null
            : document.getSubmittedDate().atZone(UK_ZONE_ID).toLocalDate();
    }

    private static TranslationStart.Document document(DocumentEntity document) {
        return document == null ? null
            : new TranslationStart.Document(document.getUrl(), document.getBinaryUrl(), document.getFileName(),
                document.getContentType(), document.getSize());
    }
}
