package uk.gov.hmcts.reform.pcs.ccd.service.message;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.camunda.CamundaService;
import uk.gov.hmcts.reform.pcs.camunda.TaskType;
import uk.gov.hmcts.reform.pcs.ccd.domain.message.MessageCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.message.MessageRecipient;
import uk.gov.hmcts.reform.pcs.ccd.domain.message.MessageSide;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderState;
import uk.gov.hmcts.reform.pcs.ccd.entity.CaseMessageEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.CaseMessageEntryEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.OrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.OrderStepEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.order.OrderTasks;
import uk.gov.hmcts.reform.pcs.ccd.repository.OrderStepRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.workallocation.TaskDescriptionService;

import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import static uk.gov.hmcts.reform.pcs.config.ClockConfiguration.UK_ZONE_ID;

/**
 * Messages between court staff and judges on a case. Sending or replying gives the recipient role's pool a task to
 * review the message; closing one without a reply gives the pool of whoever wrote its latest message a task to see
 * that it is closed. What a judge and court staff write to each other as an order goes between them, the judge's
 * message submitting it and court staff's query returning it, goes in an open thread for the order, each entry pointed
 * at by the step it came with, until the order is issued. Those entries give no task, as the order's own task asks
 * the other side to act on it; either side may still reply in the thread, as in any other.
 */
@Service
@RequiredArgsConstructor
public class MessageService {

    private static final DateTimeFormatter WRITTEN = DateTimeFormatter.ofPattern("d MMM yyyy");

    private final CamundaService camundaService;
    private final TaskDescriptionService taskDescriptionService;
    private final OrderTasks orderTasks;
    private final OrderStepRepository orderStepRepository;
    private final Clock utcClock;

    /** What someone writes in a message: who, on which side, to whom, whether it is urgent, and what it says. */
    public record Writing(String senderIdamUserId, String senderName, MessageSide senderSide,
                          MessageRecipient recipient, boolean urgent, String body) {
    }

    /** The case's open messages whose latest message is for the user's side: a judge's, or court staff's. */
    public List<CaseMessageEntity> awaiting(PcsCaseEntity pcsCase, boolean judge) {
        return pcsCase.getMessages().stream()
            .filter(CaseMessageEntity::isOpen)
            .filter(message -> message.latest().getRecipientRole().isJudicial() == judge)
            .sorted(Comparator.comparing(CaseMessageEntity::createdAt))
            .toList();
    }

    public void send(PcsCaseEntity pcsCase, String subject, Collection<MessageCategory> categories,
                     GenAppEntity genApp, Writing writing) {
        CaseMessageEntity message = CaseMessageEntity.builder()
            .subject(subject)
            .categories(EnumSet.copyOf(categories))
            .genApp(genApp)
            .build();
        message.addEntry(entry(writing, Instant.now(utcClock)));
        pcsCase.addMessage(message);
        // Saved so it has the id its task names.
        orderStepRepository.flush();
        askToReview(message);
    }

    /**
     * Replies to the message; {@code fromItsTask} says whether the replier came from its task, which XUI closes.
     */
    public void reply(CaseMessageEntity message, Writing writing, boolean fromItsTask) {
        // A reply to the same side gets a task that only the time it is made tells apart from the one it answers.
        closeTaskUnlessFrom(message, fromItsTask
            || writing.recipient().isJudicial() == message.latest().getRecipientRole().isJudicial());
        message.addEntry(entry(writing, Instant.now(utcClock)));
        askToReview(message);
    }

    /**
     * The side the message waits for may answer it without its task, such as from the case's events; XUI then leaves
     * the task open with nothing to do, so it is cancelled. A task the user came from is XUI's to close.
     */
    private void closeTaskUnlessFrom(CaseMessageEntity message, boolean keepTask) {
        if (!keepTask) {
            camundaService.cancelMessageTask(message.getPcsCase().getCaseReference(), message.getId(),
                taskFor(message.latest().getRecipientRole().isJudicial()));
        }
    }

    private static TaskType taskFor(boolean judicial) {
        return judicial ? TaskType.REVIEW_MESSAGE_JUDGE : TaskType.REVIEW_MESSAGE_STAFF;
    }

    private void close(CaseMessageEntity message, String closedByIdamUserId, String closedBy, String note) {
        message.setClosedAt(Instant.now(utcClock));
        message.setClosedByIdamUserId(closedByIdamUserId);
        message.setClosedByName(closedBy);
        message.setClosureNote(note);
    }

    /** Closes the message without a reply, telling the side that wrote its latest message, whose side it returns. */
    public MessageSide closeWithoutReply(CaseMessageEntity message, String closedByIdamUserId, String closedBy,
                                         String note, boolean fromItsTask) {
        closeTaskUnlessFrom(message, fromItsTask);
        close(message, closedByIdamUserId, closedBy, note);
        MessageSide told = message.latest().getSenderSide();
        long caseReference = message.getPcsCase().getCaseReference();
        String description = taskDescriptionService.createReviewClosedMessageDescription(closedBy,
            message.getSubject(), note, caseReference);
        camundaService.createTask(caseReference, taskFor(told.isJudicial()), description, false, null);
        return told;
    }

    /**
     * Court staff's query on the order they return to its judge, kept in the order's thread. Saved so the returning
     * step can point at it.
     */
    public CaseMessageEntryEntity recordOrderQuery(OrderEntity order, Instant written, String staffIdamUserId,
                                                   String staffName, String query) {
        // Signed with the role if IDAM gave them no name.
        String name = staffName == null || staffName.isBlank() ? MessageRecipient.COURT_STAFF.getLabel() : staffName;
        return writeAboutOrder(order, written, new Writing(staffIdamUserId, name, MessageSide.COURT_STAFF,
            MessageRecipient.DISTRICT_JUDGE, false, query));
    }

    /**
     * The judge's message for court staff, sent with the order they submit for review, kept in the order's thread. An
     * order resubmitted with the message it was last submitted with keeps that one, so the thread shows it once. Saved
     * so the submitting step can point at it.
     */
    public CaseMessageEntryEntity recordOrderMessage(OrderEntity order, String judgeIdamUserId, String judgeName,
                                                     String body) {
        Optional<CaseMessageEntryEntity> last = order.getId() == null ? Optional.empty()
            : orderStepRepository.findMessagesByOrderId(order.getId(), OrderState.SUBMITTED_FOR_REVIEW).stream()
                .findFirst()
                .map(OrderStepEntity::getMessageEntry);
        if (last.isPresent() && last.get().getBody().equals(body)) {
            return last.get();
        }
        return writeAboutOrder(order, Instant.now(utcClock),
            new Writing(judgeIdamUserId, judgeName, MessageSide.JUDGE, MessageRecipient.COURT_STAFF, false, body));
    }

    /** Closes the order's thread, if it has an open one, once court staff issue the order. */
    public void orderIssued(OrderEntity order, String staffIdamUserId, String staffName) {
        String name = staffName == null || staffName.isBlank() ? MessageRecipient.COURT_STAFF.getLabel() : staffName;
        thread(order).filter(CaseMessageEntity::isOpen).ifPresent(thread -> {
            cancelTaskOf(thread, thread.latest().getRecipientRole().isJudicial());
            close(thread, staffIdamUserId, name, "The order was issued");
        });
    }

    /** The order's thread on the Messages tab, if a judge or court staff have written in it. */
    private Optional<CaseMessageEntity> thread(OrderEntity order) {
        return order.getId() == null ? Optional.empty()
            : orderStepRepository.findFirstByOrderIdAndMessageEntryIsNotNullOrderByIdDesc(order.getId())
                .map(step -> step.getMessageEntry().getMessage());
    }

    /**
     * Adds to the order's open thread, or starts one, named for when the order was written, if no one has written in it
     * yet or someone closed it. A reply in the thread that waits for the writer is answered by the order they send.
     */
    private CaseMessageEntryEntity writeAboutOrder(OrderEntity order, Instant written, Writing writing) {
        Optional<CaseMessageEntity> open = thread(order).filter(CaseMessageEntity::isOpen);
        open.filter(thread -> thread.latest().getRecipientRole().isJudicial() == writing.senderSide().isJudicial())
            .ifPresent(thread -> cancelTaskOf(thread, writing.senderSide().isJudicial()));
        CaseMessageEntity thread = open.orElseGet(() -> {
            CaseMessageEntity started = CaseMessageEntity.builder()
                .subject("Review of the order written " + WRITTEN.format(written.atZone(UK_ZONE_ID)))
                .categories(EnumSet.of(MessageCategory.OTHER))
                .build();
            order.getPcsCase().addMessage(started);
            return started;
        });
        CaseMessageEntryEntity entry = entry(writing, Instant.now(utcClock));
        thread.addEntry(entry);
        // The case cascades to its messages, so flushing inserts the entry the step is about to point at.
        orderStepRepository.flush();
        return entry;
    }

    private void cancelTaskOf(CaseMessageEntity thread, boolean judicial) {
        camundaService.cancelMessageTask(thread.getPcsCase().getCaseReference(), thread.getId(), taskFor(judicial));
    }

    /**
     * Closes the case's open messages about the applications that wait for a judge, once a judge sends an order
     * deciding them for review: the order answers them.
     */
    public void closeAnsweredByOrder(OrderEntity order, Collection<GenAppEntity> decided, String judgeIdamUserId,
                                     String judgeName) {
        PcsCaseEntity pcsCase = order.getPcsCase();
        pcsCase.getMessages().stream()
            .filter(CaseMessageEntity::isOpen)
            .filter(message -> decided.contains(message.getGenApp()))
            .filter(message -> message.latest().getRecipientRole().isJudicial())
            .forEach(message -> {
                close(message, judgeIdamUserId, judgeName, "Answered by an order on the application");
                // Its task, if the judge did not come from it, has nothing left to do.
                camundaService.cancelMessageTask(pcsCase.getCaseReference(), message.getId(),
                    TaskType.REVIEW_MESSAGE_JUDGE);
            });
    }

    /** Court staff's last query on the order, which they returned it with. */
    public Optional<String> lastQuery(OrderEntity order) {
        return orderStepRepository.findMessagesByOrderId(order.getId(), OrderState.RETURNED_TO_JUDGE).stream()
            .findFirst()
            .map(step -> step.getMessageEntry().getBody());
    }

    /** Gives the pool of the side the message waits for a task to review it. */
    public void askToReview(CaseMessageEntity message) {
        CaseMessageEntryEntity latest = message.latest();
        GenAppEntity genApp = message.getGenApp();
        long caseReference = message.getPcsCase().getCaseReference();
        boolean toJudge = latest.getRecipientRole().isJudicial();
        String decideUrl = genApp == null || !toJudge || !orderTasks.canDecide(genApp) ? null
            : orderTasks.decideUrl(caseReference, genApp);
        String description = taskDescriptionService.createReviewMessageDescription(
            latest.getSenderName(), message.getSubject(), latest.isUrgent(), caseReference,
            genApp == null ? null : "GA" + genApp.getRank(), decideUrl);
        camundaService.createTask(caseReference, taskFor(toJudge), description, latest.isUrgent(),
            message.getId());
    }

    private static CaseMessageEntryEntity entry(Writing writing, Instant at) {
        return CaseMessageEntryEntity.builder()
            .createdAt(at)
            .senderIdamUserId(writing.senderIdamUserId())
            .senderName(writing.senderName())
            .senderSide(writing.senderSide())
            .recipientRole(writing.recipient())
            .urgent(writing.urgent())
            .body(writing.body())
            .build();
    }
}
