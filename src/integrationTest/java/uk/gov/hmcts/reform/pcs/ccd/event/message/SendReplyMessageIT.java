package uk.gov.hmcts.reform.pcs.ccd.event.message;

import com.google.common.collect.ImmutableSet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.ccd.sdk.ConfigBuilderImpl;
import uk.gov.hmcts.ccd.sdk.ResolvedCCDConfig;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.Event;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.api.callback.MidEvent;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport.Actor;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport.UnexpectedResponse;
import uk.gov.hmcts.ccd.sdk.type.DynamicList;
import uk.gov.hmcts.ccd.sdk.type.DynamicListElement;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.camunda.TaskType;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.message.MessageAction;
import uk.gov.hmcts.reform.pcs.ccd.domain.message.MessageCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.message.MessageRecipient;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ApplicationDecision;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.GenAppDecision;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest.OrderChange;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderType;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.config.IssuedCases;
import uk.gov.hmcts.reform.pcs.config.OrderEventIT;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.AdditionalMatchers.and;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppState.GEN_APP_ISSUED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppState.PENDING_GEN_APP_ISSUED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppType.ADJOURN;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest.Action.SUBMIT_FOR_REVIEW;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.sendReplyMessage;
import static uk.gov.hmcts.reform.pcs.ccd.event.order.MakeOrder.MAKE_ORDER;

/**
 * Court staff and judges message each other on a case: a message gives the recipient role's pool a task, a reply
 * gives the other side one, and closing it without a reply tells the other side with a task. The Messages tab
 * shows each thread.
 */
@DisplayName("Send and reply to messages")
class SendReplyMessageIT extends OrderEventIT {

    @Autowired
    private CcdEventTestSupport<PCSCase, State> events;
    @Autowired
    private IssuedCases cases;
    @Autowired
    private SendReplyMessage sendReplyMessageEvent;
    @Autowired
    private SecurityContextService securityContextService;
    @Autowired
    private TransactionTemplate transaction;

    private long caseReference;
    private Actor caseworker;
    private Actor judge;

    @BeforeEach
    void setUp() {
        caseReference = cases.issue();
        cases.update(caseReference, pcsCase -> {
            PartyEntity defendant = pcsCase.getParties().stream()
                .filter(party -> party.getOrgName() == null).findFirst().orElseThrow();
            pcsCase.addGenApp(GenAppEntity.builder().party(defendant).type(ADJOURN).state(GEN_APP_ISSUED)
                .applicationSubmittedDate(LocalDateTime.of(2026, 10, 1, 9, 30))
                .whatOrderWanted("The hearing is adjourned.").build());
        });
        caseworker = events.registerActor("Tom", "Caseworker", "caseworker-pcs");
        judge = events.registerActor("Sarah", "Hughes", "caseworker-pcs", "judiciary");
    }

    @Test
    @DisplayName("sends an urgent message about an application to the judges, whose task links to deciding it and to "
        + "replying, which closes the task")
    void sendsAMessageAboutAnApplication() {
        UUID genAppId = send();

        verify(camundaService).createTask(eq(caseReference), eq(TaskType.REVIEW_MESSAGE_JUDGE),
            and(contains("ext:makeOrder?expected_sub=${[EXPECTED_SUB]}&genAppId=" + genAppId),
                contains("/cases/case-details/%d/trigger/sendReplyMessage?tid=${[id]}".formatted(caseReference))),
            eq(true), any(UUID.class));
        String tab = events.view(caseReference, caseworker).getMessagesMarkdown();
        assertThat(tab).contains("Decide GA1", "Urgent", "Tom Caseworker", "District Judge",
            "Please decide this before the hearing on Friday.", "GA1: Adjourn the hearing");
        // Only a judge can decide the application, so only a judge is offered the link to.
        assertThat(tab).doesNotContain("Decide the application");
        assertThat(events.view(caseReference, judge).getMessagesMarkdown())
            .contains("Decide the application", "/event/ext:makeOrder?expected_sub=", "genAppId=" + genAppId);
    }

    @Test
    @DisplayName("lets the judge reply, giving court staff a task, then court staff close it, giving the judges one")
    void repliesThenCloses() {
        send();
        clearInvocations(camundaService);

        assertThat(replyList(caseworker)).isEmpty();
        List<DynamicListElement> forJudge = replyList(judge);
        assertThat(forJudge).extracting(DynamicListElement::getLabel).singleElement().asString()
            .startsWith("Decide GA1, from Tom Caseworker");
        events.start(caseReference, sendReplyMessage.name()).as(judge).startExpectingSuccess()
            .edit(pcsCase -> {
                pcsCase.setMessageAction(MessageAction.REPLY);
                pcsCase.setMessageReplyList(chosen(forJudge));
                pcsCase.setMessageNeedReply(VerticalYesNo.YES);
                pcsCase.setMessageReplyRecipient(MessageRecipient.COURT_STAFF);
                pcsCase.setMessageReplyUrgent(VerticalYesNo.NO);
                pcsCase.setMessageReply("Please list it for a hearing on notice.");
            })
            .as(judge).submitExpectingSuccess();
        verify(camundaService).createTask(eq(caseReference), eq(TaskType.REVIEW_MESSAGE_STAFF),
            contains("Sarah Hughes sent a message"), eq(false), any(UUID.class));
        // The judge answered without their task, which XUI leaves open, so it goes.
        UUID messageId = forJudge.getFirst().getCode();
        verify(camundaService).cancelMessageTask(caseReference, messageId, TaskType.REVIEW_MESSAGE_JUDGE);
        clearInvocations(camundaService);

        assertThat(replyList(judge)).isEmpty();
        List<DynamicListElement> forStaff = replyList(caseworker);
        events.start(caseReference, sendReplyMessage.name()).as(caseworker).startExpectingSuccess()
            .edit(pcsCase -> {
                pcsCase.setMessageAction(MessageAction.REPLY);
                pcsCase.setMessageReplyList(chosen(forStaff));
                pcsCase.setMessageNeedReply(VerticalYesNo.NO);
                pcsCase.setMessageClosureNote("Listed.");
            })
            .as(caseworker).submitExpectingSuccess();

        verify(camundaService).cancelMessageTask(caseReference, messageId, TaskType.REVIEW_MESSAGE_STAFF);
        verify(camundaService).createTask(eq(caseReference), eq(TaskType.REVIEW_MESSAGE_JUDGE),
            contains("Tom Caseworker closed the message without replying: Decide GA1. Their note: Listed."),
            eq(false), isNull());
        assertThat(replyList(caseworker)).isEmpty();
        String tab = events.view(caseReference, caseworker).getMessagesMarkdown();
        assertThat(tab).contains("Closed messages", "Please list it for a hearing on notice.",
            "Closed by Tom Caseworker: Listed.");
        // Each entry and the closure name who wrote it, and on which side.
        assertThat(jdbcTemplate.queryForList("SELECT sender_idam_user_id, sender_side FROM case_message_entry "
            + "WHERE message_id = ? ORDER BY created_at", messageId)).extracting(row -> List.copyOf(row.values()))
            .containsExactly(List.of(caseworker.uid(), "COURT_STAFF"), List.of(judge.uid(), "JUDGE"));
        assertThat(jdbcTemplate.queryForObject("SELECT closed_by_idam_user_id FROM case_message WHERE id = ?",
            String.class, messageId)).isEqualTo(caseworker.uid());
    }

    @Test
    @DisplayName("asks which message to reply to on the first page, and continues to that message's summary")
    void choosesTheMessageOnTheFirstPage() {
        send();
        PCSCase form = events.start(caseReference, sendReplyMessage.name()).as(judge).startExpectingSuccess()
            .caseData();
        assertThat(form.getMessageHasOpenMessages()).isEqualTo(YesOrNo.YES);
        form.setMessageAction(MessageAction.REPLY);
        form.setMessageReplyList(chosen(form.getMessageReplyList().getListItems()));

        AboutToStartOrSubmitResponse<PCSCase, State> continued = continueFirstPage(judge, form);

        assertThat(continued.getErrors()).isEmpty();
        assertThat(continued.getData().getMessageSummaryMarkdown()).startsWith("### Decide GA1");
        assertThat(continued.getData().getMessageHistory())
            .contains("Please decide this before the hearing on Friday.");
        assertThat(continued.getData().getMessageReplyRecipient()).isEqualTo(MessageRecipient.COURT_STAFF);
    }

    @Test
    @DisplayName("offers no list and says so when the user replies with no message waiting for them")
    void saysWhenThereIsNothingToReplyTo() {
        send();
        PCSCase form = events.start(caseReference, sendReplyMessage.name()).as(caseworker).startExpectingSuccess()
            .caseData();
        assertThat(form.getMessageHasOpenMessages()).isEqualTo(YesOrNo.NO);
        form.setMessageAction(MessageAction.REPLY);

        assertThat(continueFirstPage(caseworker, form).getErrors()).containsExactly(SendReplyMessage.NO_MESSAGES);
    }

    @Test
    @DisplayName("continues to writing a new message when sending, with messages waiting to be replied to")
    void sendingLeavesTheMessagesAlone() {
        send();
        PCSCase form = events.start(caseReference, sendReplyMessage.name()).as(judge).startExpectingSuccess()
            .caseData();
        form.setMessageAction(MessageAction.SEND);

        AboutToStartOrSubmitResponse<PCSCase, State> continued = continueFirstPage(judge, form);

        assertThat(continued.getErrors()).isEmpty();
        assertThat(continued.getData().getMessageSummaryMarkdown()).isNull();
    }

    @Test
    @DisplayName("started from a message's task, starts on that message, and asks about it again if the user "
        + "answers another or sends a new one, as XUI completes the task whatever they do")
    void keepsTheTaskToItsMessage() {
        send();
        send();
        List<DynamicListElement> both = replyList(judge);
        UUID tasks = both.getFirst().getCode();
        Map<String, Object> fromTask = Map.of("client_context", Map.of("user_task", Map.of("task_data",
            Map.of("additional_properties", Map.of("messageId", tasks.toString())))));

        var started = events.start(caseReference, sendReplyMessage.name()).as(judge).withClientContext(fromTask)
            .startExpectingSuccess();
        assertThat(started.caseData().getMessageReplyList().getListItems()).hasSize(2);
        assertThat(started.caseData().getMessageReplyList().getValueCode()).isEqualTo(tasks);
        assertThat(started.caseData().getMessageAction()).isEqualTo(MessageAction.REPLY);
        AboutToStartOrSubmitResponse<PCSCase, State> continued = continueFirstPage(judge, started.caseData());
        assertThat(continued.getErrors()).isEmpty();
        assertThat(continued.getData().getMessageHistory()).isNotBlank();

        clearInvocations(camundaService);
        started.edit(pcsCase -> {
            pcsCase.setMessageReplyList(DynamicList.builder().value(both.getLast()).listItems(both).build());
            pcsCase.setMessageNeedReply(VerticalYesNo.NO);
        }).as(judge).submitExpectingSuccess();
        verify(camundaService).createTask(eq(caseReference), eq(TaskType.REVIEW_MESSAGE_JUDGE), anyString(),
            eq(true), eq(tasks));

        // Answered from its task, the task is XUI's to close.
        clearInvocations(camundaService);
        events.start(caseReference, sendReplyMessage.name()).as(judge).withClientContext(fromTask)
            .startExpectingSuccess()
            .edit(pcsCase -> pcsCase.setMessageNeedReply(VerticalYesNo.NO))
            .as(judge).submitExpectingSuccess();
        verify(camundaService, never()).cancelMessageTask(anyLong(), any(), any());
        verify(camundaService, never())
            .createTask(anyLong(), eq(TaskType.REVIEW_MESSAGE_JUDGE), anyString(), anyBoolean(), any());
    }

    @Test
    @DisplayName("leaves the task of a message answered to the same side, whose new task it could otherwise cancel")
    void keepsTheTaskOfAReplyToTheSameSide() {
        send();
        List<DynamicListElement> forJudge = replyList(judge);

        events.start(caseReference, sendReplyMessage.name()).as(judge).startExpectingSuccess()
            .edit(pcsCase -> {
                pcsCase.setMessageAction(MessageAction.REPLY);
                pcsCase.setMessageReplyList(chosen(forJudge));
                pcsCase.setMessageNeedReply(VerticalYesNo.YES);
                pcsCase.setMessageReplyRecipient(MessageRecipient.CIRCUIT_JUDGE);
                pcsCase.setMessageReplyUrgent(VerticalYesNo.NO);
                pcsCase.setMessageReply("Over to you.");
            })
            .as(judge).submitExpectingSuccess();

        verify(camundaService, never()).cancelMessageTask(anyLong(), any(), any());
    }

    @Test
    @DisplayName("ignores a task context XUI kept from another case's message, so the user can send a new message")
    void ignoresAnotherCasesTask() {
        send();
        Map<String, Object> staleTask = Map.of("client_context", Map.of("user_task", Map.of("task_data",
            Map.of("additional_properties", Map.of("messageId", UUID.randomUUID().toString())))));

        var started = events.start(caseReference, sendReplyMessage.name()).as(judge).withClientContext(staleTask)
            .startExpectingSuccess();

        assertThat(started.caseData().getMessageReplyList().getListItems()).hasSize(1);
        assertThat(started.caseData().getMessageTaskMessageId()).isNull();
    }

    @Test
    @DisplayName("closes the messages about an application that wait for a judge once a judge sends any order "
        + "deciding it for review, not only one from the message's link")
    void closesTheApplicationsMessagesWhenItsOrderIsSent() {
        UUID genAppId = send();
        UUID messageId = replyList(judge).getFirst().getCode();

        events.external(caseReference, MAKE_ORDER).as(judge).submitExpectingSuccess(new MakeOrderRequest(
            SUBMIT_FOR_REVIEW, new OrderChange(null, 0, OrderType.FREE_FORM,
                Map.of("app-" + genAppId + "-decision", "freeform"), WORDING,
                List.of(new ApplicationDecision(genAppId, GenAppDecision.DISPOSED))), null));

        assertThat(replyList(judge)).isEmpty();
        assertThat(events.view(caseReference, caseworker).getMessagesMarkdown())
            .contains("Closed messages", "Answered by an order on the application");
        verify(camundaService).cancelMessageTask(caseReference, messageId, TaskType.REVIEW_MESSAGE_JUDGE);
        // The message's task, opened after, offers nothing to reply to, so the judge marks it done.
        assertThat(events.start(caseReference, sendReplyMessage.name()).as(judge)
            .withClientContext(Map.of("client_context", Map.of("user_task", Map.of("task_data",
                Map.of("additional_properties", Map.of("messageId", messageId.toString()))))))
            .startExpectingSuccess().caseData().getMessageReplyList().getListItems()).isEmpty();
    }

    @Test
    @DisplayName("words a message's task with no semicolon, whatever its subject, so XUI can start its event")
    void keepsSemicolonsOutOfTheTask() {
        events.start(caseReference, sendReplyMessage.name()).as(caseworker).startExpectingSuccess()
            .edit(pcsCase -> {
                pcsCase.setMessageAction(MessageAction.SEND);
                pcsCase.setMessageCategories(Set.of(MessageCategory.OTHER));
                pcsCase.setMessageRecipient(MessageRecipient.DISTRICT_JUDGE);
                pcsCase.setMessageSubject("Tenant's rent; costs & \"arrears\" (GA1)");
                pcsCase.setMessageUrgent(VerticalYesNo.NO);
                pcsCase.setMessageBody("Body");
            })
            .as(caseworker).submitExpectingSuccess();

        verify(camundaService).createTask(eq(caseReference), eq(TaskType.REVIEW_MESSAGE_JUDGE),
            and(argThat(description -> !description.contains(";")),
                contains("Tenant’s rent, costs and ”arrears” [GA1]")),
            eq(false), any(UUID.class));
    }

    @Test
    @DisplayName("with the make order flag off, refuses to start or submit the event and leaves the Messages tab "
        + "empty")
    void refusedWhenMakeOrderIsOff() {
        send();
        doReturn(false).when(featureToggleService).isEnabled(FeatureFlag.MAKE_ORDER);

        UnexpectedResponse refused = catchThrowableOfType(UnexpectedResponse.class,
            () -> events.start(caseReference, sendReplyMessage.name()).as(caseworker).start());
        assertThat(refused.status()).isEqualTo(403);
        PCSCase message = PCSCase.builder().messageAction(MessageAction.SEND)
            .messageCategories(Set.of(MessageCategory.OTHER)).messageRecipient(MessageRecipient.DISTRICT_JUDGE)
            .messageSubject("Another").messageUrgent(VerticalYesNo.NO).messageBody("Body").build();
        assertThat(events.event(caseReference, sendReplyMessage.name(), message).as(caseworker)
            .submitExpectingErrors().errors()).containsExactly(SendReplyMessage.NOT_AVAILABLE);
        assertThat(events.view(caseReference, caseworker).getMessagesMarkdown()).isNull();
    }

    @Test
    @DisplayName("sends a message about an application on a case with no open application, naming none")
    void sendsAboutAnApplicationWithNoneOpen() {
        cases.update(caseReference, pcsCase -> pcsCase.getGenApps()
            .forEach(genApp -> genApp.setState(PENDING_GEN_APP_ISSUED)));
        var started = events.start(caseReference, sendReplyMessage.name()).as(caseworker).startExpectingSuccess();
        assertThat(started.caseData().getMessageHasOpenGenApps()).isEqualTo(YesOrNo.NO);

        started.edit(pcsCase -> {
            pcsCase.setMessageAction(MessageAction.SEND);
            pcsCase.setMessageCategories(Set.of(MessageCategory.APPLICATION));
            pcsCase.setMessageRecipient(MessageRecipient.DISTRICT_JUDGE);
            pcsCase.setMessageSubject("New application");
            pcsCase.setMessageUrgent(VerticalYesNo.NO);
            pcsCase.setMessageBody("One arrived today, not yet entered.");
        }).as(caseworker).submitExpectingSuccess();

        assertThat(events.view(caseReference, caseworker).getMessagesMarkdown()).contains("New application");
        // Naming no application, it offers the judges none to decide.
        assertThat(events.view(caseReference, judge).getMessagesMarkdown()).doesNotContain("Decide the application");
    }

    @Test
    @DisplayName("still asks which open application a message is about when the case has one")
    void asksWhichApplicationWhenOneIsOpen() {
        PCSCase message = PCSCase.builder().messageAction(MessageAction.SEND)
            .messageCategories(Set.of(MessageCategory.APPLICATION)).messageRecipient(MessageRecipient.DISTRICT_JUDGE)
            .messageSubject("Which?").messageUrgent(VerticalYesNo.NO).messageBody("Body").build();

        assertThat(events.event(caseReference, sendReplyMessage.name(), message).as(caseworker)
            .submitExpectingErrors().errors()).containsExactly("Choose the open application the message is about");
    }

    @Test
    @DisplayName("asks whether to send or reply when neither is chosen, on its page and on submit")
    void asksWhetherToSendOrReply() {
        PCSCase chosen = PCSCase.builder().build();

        assertThat(continueFirstPage(chosen).getErrors()).containsExactly(SendReplyMessage.NO_ACTION);
        assertThat(events.event(caseReference, sendReplyMessage.name(), chosen).as(caseworker)
            .submitExpectingErrors().errors()).containsExactly(SendReplyMessage.NO_ACTION);

        chosen.setMessageAction(MessageAction.SEND);
        assertThat(continueFirstPage(chosen).getErrors()).isEmpty();
    }

    @Test
    @DisplayName("shows a message on the Messages tab as typed, not as markdown or with the case's fields in it")
    void showsAMessageAsTyped() {
        PCSCase message = PCSCase.builder().messageAction(MessageAction.SEND)
            .messageCategories(Set.of(MessageCategory.OTHER)).messageRecipient(MessageRecipient.DISTRICT_JUDGE)
            .messageSubject("*Re* ${caseTitleMarkdown}").messageUrgent(VerticalYesNo.NO)
            .messageBody("They ask for:\n\n1. more time\r\n\r\n2. a hearing\r\r    [a link](http://x)").build();
        events.event(caseReference, sendReplyMessage.name(), message).as(caseworker).submitExpectingSuccess();

        // One line of HTML, as a blank line would end the tab's HTML and leave the rest to markdown.
        assertThat(events.view(caseReference, caseworker).getMessagesMarkdown())
            .contains("&#42;Re&#42; &#36;&#123;caseTitleMarkdown&#125;",
                "They ask for:<br><br>1. more time<br><br>2. a hearing<br><br>    &#91;a link&#93;(http://x)")
            .doesNotContain("${");
    }

    /** Continues from the event's first page, whose check CCD calls as a mid-event that the test support skips. */
    @SuppressWarnings("unchecked")
    private AboutToStartOrSubmitResponse<PCSCase, State> continueFirstPage(PCSCase caseData) {
        ConfigBuilderImpl<PCSCase, State, UserRole> config = new ConfigBuilderImpl<>(new ResolvedCCDConfig<>(
            PCSCase.class, State.class, UserRole.class, Map.of(), ImmutableSet.of()));
        sendReplyMessageEvent.configureDecentralised(config);
        Event<PCSCase, UserRole, State> event = config.build().getEvents().get(sendReplyMessage.name());
        MidEvent<PCSCase, State> firstPage = event.getFields().getPagesToMidEvent().get("messageAction");
        return firstPage.handle(CaseDetails.<PCSCase, State>builder().id(caseReference).data(caseData).build(), null);
    }

    /** Court staff send the judges an urgent message about the case's application, and return it. */
    private UUID send() {
        var started = events.start(caseReference, sendReplyMessage.name()).as(caseworker).startExpectingSuccess();
        List<DynamicListElement> applications = started.caseData().getMessageGenAppList().getListItems();
        started
            .edit(pcsCase -> {
                pcsCase.setMessageAction(MessageAction.SEND);
                pcsCase.setMessageCategories(Set.of(MessageCategory.APPLICATION));
                pcsCase.setMessageGenAppList(chosen(applications));
                pcsCase.setMessageRecipient(MessageRecipient.DISTRICT_JUDGE);
                pcsCase.setMessageSubject("Decide GA1");
                pcsCase.setMessageUrgent(VerticalYesNo.YES);
                pcsCase.setMessageBody("Please decide this before the hearing on Friday.");
            })
            .as(caseworker).submitExpectingSuccess();
        return applications.getFirst().getCode();
    }

    /**
     * The first page's mid-event, as CCD calls it when the user continues. The test support drives events through
     * CCD's start and submit only, so the mid-event is called here as the actor.
     */
    @SuppressWarnings("unchecked")
    private AboutToStartOrSubmitResponse<PCSCase, State> continueFirstPage(Actor actor, PCSCase form) {
        doReturn(UserInfo.builder().uid(actor.uid()).roles(List.copyOf(actor.details().roles())).build())
            .when(securityContextService).getCurrentUserDetails();
        doReturn(actor.authorisation()).when(securityContextService).getCurrentUserAuthToken();
        ConfigBuilderImpl<PCSCase, State, UserRole> configBuilder = new ConfigBuilderImpl<>(
            new ResolvedCCDConfig<>(PCSCase.class, State.class, UserRole.class, Map.of(), ImmutableSet.of()));
        sendReplyMessageEvent.configureDecentralised(configBuilder);
        MidEvent<PCSCase, State> midEvent = configBuilder.build().getEvents().get(sendReplyMessage.name())
            .getFields().getPagesToMidEvent().get("messageAction");
        try {
            return transaction.execute(status -> midEvent.handle(
                CaseDetails.<PCSCase, State>builder().id(caseReference).data(form).build(), null));
        } finally {
            reset(securityContextService);
        }
    }

    private List<DynamicListElement> replyList(Actor actor) {
        return events.start(caseReference, sendReplyMessage.name()).as(actor).startExpectingSuccess()
            .caseData().getMessageReplyList().getListItems();
    }

    private static DynamicList chosen(List<DynamicListElement> items) {
        return DynamicList.builder().value(items.getFirst()).listItems(items).build();
    }
}
