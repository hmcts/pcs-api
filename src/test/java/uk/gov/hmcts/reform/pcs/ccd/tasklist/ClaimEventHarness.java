package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.google.common.collect.ImmutableSet;
import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.springframework.util.ClassUtils;
import uk.gov.hmcts.ccd.sdk.ConfigBuilderImpl;
import uk.gov.hmcts.ccd.sdk.ResolvedCCDConfig;
import uk.gov.hmcts.ccd.sdk.ResolvedConfigRegistry;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.Event;
import uk.gov.hmcts.ccd.sdk.api.Event.EventBuilder;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.api.callback.MidEvent;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.ccd.sdk.runtime.TaskListRuntime;
import uk.gov.hmcts.ccd.sdk.runtime.TaskListSession;
import uk.gov.hmcts.ccd.sdk.tasklist.SectionStatus;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskListDraftChanges;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskListDraftStore;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskListHooks;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskStatus;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.event.ClaimTaskListSections;
import uk.gov.hmcts.reform.pcs.ccd.event.ResumePossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.event.ResumePossessionClaimConfigurer;
import uk.gov.hmcts.reform.pcs.ccd.service.FileUploadValidationService;
import uk.gov.hmcts.reform.pcs.ccd.service.NoticeDetailsService;
import uk.gov.hmcts.reform.pcs.ccd.service.PossessiveNameService;
import uk.gov.hmcts.reform.pcs.ccd.service.PrivateLandlordTenancyAnswersCleaner;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;
import uk.gov.hmcts.reform.pcs.ccd.util.MoneyFormatter;
import uk.gov.hmcts.reform.pcs.ccd.view.FeatureFlagView;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.lang.reflect.ParameterizedType;
import java.time.Clock;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

/**
 * The legal representative's make a claim event as the task list runs it, with every real page of
 * {@link ResumePossessionClaimConfigurer} and the claim's real task list hooks, over a draft held in memory. The pages'
 * own services are real; anything outside pcs-api's pages, routing and validation is a mock.
 */
final class ClaimEventHarness {

    static final long CASE_REFERENCE = 1798458605369895L;
    static final String CASE_TYPE = "PCS";
    static final String EVENT = "resumePossessionClaim";

    private static final Set<FeatureFlag> FLAGS_ON = Set.of(
        FeatureFlag.LR_PRIVATE_LANDLORD_MAKE_A_CLAIM, FeatureFlag.MAKE_A_CLAIM_LEGAL_REP_TASK_LIST);

    private static final Set<Class<?>> REAL = Set.of(
        TextAreaValidationService.class, PossessiveNameService.class, NoticeDetailsService.class,
        FileUploadValidationService.class, MoneyFormatter.class, PrivateLandlordTenancyAnswersCleaner.class,
        FeatureFlagView.class, ModelMapper.class, ClaimSummaryFormats.class, ClaimTaskListHooks.class);

    final ObjectMapper mapper = new JacksonConfiguration().getMapper();
    final AtomicReference<String> storedDraft = new AtomicReference<>();
    private final Map<Class<?>, Object> beans = new HashMap<>();
    final ResolvedCCDConfig<PCSCase, State, UserRole> config;
    private final TaskListRuntime runtime;

    ClaimEventHarness() {
        FeatureToggleService toggles = mock(FeatureToggleService.class);
        lenient().when(toggles.isEnabled(any())).thenAnswer(call -> FLAGS_ON.contains(call.getArgument(0)));
        beans.put(FeatureToggleService.class, toggles);
        SecurityContextService security = mock(SecurityContextService.class);
        lenient().when(security.isLegalRepresentative()).thenReturn(true);
        beans.put(SecurityContextService.class, security);
        beans.put(ObjectMapper.class, mapper);
        beans.put(Clock.class, Clock.systemUTC());
        config = config();
        runtime = runtime();
    }

    /**
     * Continues from the page with the payload Manage Case sends, and returns the response.
     */
    @SuppressWarnings("unchecked")
    AboutToStartOrSubmitResponse<PCSCase, State> continueFrom(String pageId, PCSCase payload) {
        CaseDetails<PCSCase, State> details = CaseDetails.<PCSCase, State>builder()
            .id(CASE_REFERENCE)
            .state(State.AWAITING_SUBMISSION_TO_HMCTS)
            .data(payload)
            .build();
        return session().midEvent(pageId, details, details, midEventOf(pageId));
    }

    /**
     * The response's data as Manage Case reads it.
     */
    ObjectNode dataOf(AboutToStartOrSubmitResponse<PCSCase, State> response) {
        return mapper.valueToTree(response.getData());
    }

    PCSCase toCase(JsonNode json) {
        try {
            return mapper.treeToValue(json, PCSCase.class);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    JsonNode draft() {
        try {
            return mapper.readTree(storedDraft.get());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    Map<String, TaskStatus> statuses(PCSCase storedCase) {
        TaskListSession session = session();
        JsonNode viewed = session.snapshot(session.mergeForSubmit(storedCase));
        Map<String, TaskStatus> statuses = new HashMap<>();
        for (SectionStatus<Object> status : session.sectionStatuses(viewed)) {
            statuses.put(status.section().getId(), status.status());
        }
        return statuses;
    }

    /**
     * The pages whose show condition the data fails.
     */
    Set<String> hiddenPages(JsonNode data) {
        return session().taskList().getEventPages().hiddenPages(data, Set.of());
    }

    /**
     * Every page of the event in order, with whether it has a mid-event.
     */
    List<String> pageIds() {
        return session().taskList().getSections().stream()
            .flatMap(section -> section.getPageIds().stream())
            .toList();
    }

    boolean hasMidEvent(String pageId) {
        return midEventOf(pageId) != null;
    }

    TaskListSession session() {
        return runtime.open(CASE_TYPE, EVENT, CASE_REFERENCE, State.AWAITING_SUBMISSION_TO_HMCTS.name())
            .orElseThrow();
    }

    ClaimTaskListHooks hooks() {
        return bean(ClaimTaskListHooks.class);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private TaskListRuntime runtime() {
        var factory = new DefaultListableBeanFactory();
        factory.registerSingleton("store", new MemoryDraftStore(storedDraft, mapper));
        factory.registerSingleton("hooks", bean(ClaimTaskListHooks.class));
        return new TaskListRuntime(new ResolvedConfigRegistry(List.of(config)), mapper,
            (ObjectProvider) factory.getBeanProvider(TaskListDraftStore.class),
            (ObjectProvider) factory.getBeanProvider(TaskListHooks.class));
    }

    @SuppressWarnings("rawtypes")
    private MidEvent midEventOf(String pageId) {
        Event<PCSCase, UserRole, State> event = config.getEvents().get(EVENT);
        return event.getFields().getPagesToMidEvent().get(pageId);
    }

    private ResolvedCCDConfig<PCSCase, State, UserRole> config() {
        var builder = new ConfigBuilderImpl<>(new ResolvedCCDConfig<>(
            PCSCase.class, State.class, UserRole.class, Map.of(), ImmutableSet.copyOf(State.values())));
        builder.caseType(CASE_TYPE, "Possessions", "Possessions");
        builder.jurisdiction("PCS", "Possessions", "Possessions");
        EventBuilder<PCSCase, UserRole, State> event = builder
            .decentralisedEvent(EVENT, payload -> SubmitResponse.<State>defaultResponse(),
                                payload -> payload.caseData())
            .forStates(State.AWAITING_SUBMISSION_TO_HMCTS)
            .name("Make a claim")
            .grant(Permission.CRUD, UserRole.PCS_SOLICITOR)
            .showSummary()
            .taskList(taskList -> taskList
                .tab(ClaimTaskListSections.TAB_ID)
                .submitSection(ClaimTaskListSections.CHECK_AND_SUBMIT)
                .incompleteMessage(ResumePossessionClaim.TASK_LIST_NOT_COMPLETE)
                .summaryPage("claimSummary", "Check your answers",
                    "Check your answers before you continue to the statement of truth.")
                .summaryUnavailable("<p class=\"govuk-body\">Your answers cannot be shown here.</p>"));
        bean(ResumePossessionClaimConfigurer.class).configurePages(new PageBuilder(event));
        return builder.build();
    }

    @SuppressWarnings("unchecked")
    private <T> T bean(Class<T> type) {
        Object bean = beans.get(type);
        if (bean == null) {
            bean = isReal(type) ? construct(type) : mock(type);
            beans.put(type, bean);
        }
        return (T) bean;
    }

    private static boolean isReal(Class<?> type) {
        if (type.isInterface() || Modifier.isAbstract(type.getModifiers())) {
            return false;
        }
        String name = type.getName();
        return name.startsWith("uk.gov.hmcts.reform.pcs.ccd.page.")
            || name.startsWith("uk.gov.hmcts.reform.pcs.ccd.service.routing.")
            || name.equals(ResumePossessionClaimConfigurer.class.getName())
            || REAL.contains(type);
    }

    private Object construct(Class<?> type) {
        Constructor<?> constructor = Arrays.stream(type.getDeclaredConstructors())
            .max(Comparator.comparingInt(Constructor::getParameterCount))
            .orElseThrow();
        Parameter[] parameters = constructor.getParameters();
        Object[] arguments = new Object[parameters.length];
        for (int i = 0; i < parameters.length; i++) {
            Class<?> parameterType = parameters[i].getType();
            if (parameterType == List.class) {
                Class<?> element = (Class<?>) ((ParameterizedType) parameters[i].getParameterizedType())
                    .getActualTypeArguments()[0];
                arguments[i] = implementationsOf(element).stream().map(this::bean).toList();
            } else {
                arguments[i] = bean(parameterType);
            }
        }
        try {
            constructor.setAccessible(true);
            return constructor.newInstance(arguments);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot make a " + type.getName(), e);
        }
    }

    private static List<Class<?>> implementationsOf(Class<?> type) {
        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AssignableTypeFilter(type));
        return scanner.findCandidateComponents("uk.gov.hmcts.reform.pcs").stream()
            .<Class<?>>map(candidate -> ClassUtils.resolveClassName(candidate.getBeanClassName(), null))
            .filter(candidate -> !candidate.isInterface() && !Modifier.isAbstract(candidate.getModifiers()))
            .toList();
    }

    private record MemoryDraftStore(AtomicReference<String> draft, ObjectMapper mapper)
        implements TaskListDraftStore {

        @Override
        public Optional<String> load(long caseReference, String eventId) {
            return Optional.ofNullable(draft.get());
        }

        @Override
        public void patch(long caseReference, String eventId, TaskListDraftChanges changes) {
            try {
                JsonNode current = draft.get() == null ? mapper.createObjectNode() : mapper.readTree(draft.get());
                draft.set(mapper.writeValueAsString(changes.applyTo(current)));
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public void reset(long caseReference, String eventId) {
            draft.set("{}");
        }
    }
}
