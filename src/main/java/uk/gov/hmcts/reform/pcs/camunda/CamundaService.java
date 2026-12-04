package uk.gov.hmcts.reform.pcs.camunda;

import com.github.kagkarlsson.scheduler.SchedulerClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.pcs.camunda.CamundaRequestTaskData.Action;
import uk.gov.hmcts.reform.pcs.ccd.CaseType;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.WaTaskEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.WaTaskRepository;
import uk.gov.hmcts.reform.pcs.exception.CaseNotFoundException;
import uk.gov.hmcts.reform.pcs.location.model.CourtVenue;
import uk.gov.hmcts.reform.pcs.location.service.LocationReferenceService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

import static java.time.format.DateTimeFormatter.ISO_LOCAL_DATE_TIME;
import static uk.gov.hmcts.reform.pcs.camunda.CamundaRequestTaskComponent.CAMUNDA_REQUEST_TASK_DESCRIPTOR;

@Slf4j
@Service
public class CamundaService {

    private static final String PROCESS_CATEGORY = "__processCategory__";

    private final WorkAllocationWorkflowApi workAllocationWorkflowApi;
    private final AuthTokenGenerator authTokenGenerator;
    private final SchedulerClient schedulerClient;
    private final FeatureToggleService featureToggleService;
    private final LocationReferenceService locationReferenceService;
    private final PcsCaseRepository pcsCaseRepository;
    private final WaTaskRepository waTaskRepository;

    private static final String CREATE = "createTaskMessage";
    private static final String CANCEL = "cancelTasks";
    private static final String UNCONFIGURED = "unconfigured";
    private static final String EMPTY_WARNINGS_LIST = "[]";
    private static final String CANCELLATION_PROCESS = "CASE_EVENT_CANCELLATION";
    private static final String UNABLE_TO_FIND_LOCATION = "Unable to find location";
    private final Clock utcClock;
    private final String pcsApiEnvironment;

    public CamundaService(WorkAllocationWorkflowApi workAllocationWorkflowApi,
                          AuthTokenGenerator authTokenGenerator,
                          SchedulerClient schedulerClient,
                          FeatureToggleService featureToggleService,
                          LocationReferenceService locationReferenceService,
                          PcsCaseRepository pcsCaseRepository,
                          WaTaskRepository waTaskRepository,
                          @Qualifier("utcClock") Clock utcClock,
                          @Value("${camunda.pcs-api-env}") String pcsApiEnvironment) {
        this.workAllocationWorkflowApi = workAllocationWorkflowApi;
        this.authTokenGenerator = authTokenGenerator;
        this.schedulerClient = schedulerClient;
        this.featureToggleService = featureToggleService;
        this.locationReferenceService = locationReferenceService;
        this.pcsCaseRepository = pcsCaseRepository;
        this.waTaskRepository = waTaskRepository;
        this.utcClock = utcClock;
        this.pcsApiEnvironment = pcsApiEnvironment;
    }

    public void createTask(long caseId, TaskType taskType) {
        createTask(caseId, taskType, taskType.getDefaultDescription(), Instant.now(utcClock), Map.of(), null);
    }

    public void createTask(long caseId, TaskType taskType, Duration delay) {
        createTask(
            caseId,
            taskType,
            taskType.getDefaultDescription(),
            Instant.now(utcClock).plus(delay),
            Map.of(),
            null
        );
    }

    public void createTask(long caseId, TaskType taskType, String taskDescription) {
        createTask(caseId, taskType, taskDescription, Instant.now(utcClock), Map.of(), null);
    }

    public void createTask(long caseId, TaskType taskType, String taskDescription, Map<String, Object> taskDetails) {
        createTask(caseId, taskType, taskDescription, Instant.now(utcClock), taskDetails, null);
    }

    public void createTask(long caseId, TaskType taskType, String taskDescription, Instant scheduledTo) {
        createTask(caseId, taskType, taskDescription, scheduledTo, Map.of(), null);
    }

    /** Creates a task assigned to one user. */
    public void createTask(long caseId, TaskType taskType, String taskDescription, String assignee) {
        createTask(caseId, taskType, taskDescription, Instant.now(utcClock), Map.of(), assignee);
    }

    /**
     * Creates a task for a role's pool about a message, urgent or not, which the configuration DMN prioritises and
     * names the message on.
     */
    public void createTask(long caseId, TaskType taskType, String taskDescription, boolean urgent, UUID messageId) {
        createTask(caseId, taskType, taskDescription, Instant.now(utcClock), Map.of(), null, urgent,
            messageId == null ? null : messageId.toString());
    }

    public void createTask(
        long caseId,
        TaskType taskType,
        String taskDescription,
        Instant scheduledTo,
        Map<String, Object> taskDetails,
        String assignee
    ) {
        createTask(caseId, taskType, taskDescription, scheduledTo, taskDetails, assignee, null, null);
    }

    private void createTask(long caseId, TaskType taskType, String taskDescription, Instant scheduledTo,
                            Map<String, Object> taskDetails, String assignee, Boolean urgent, String messageId) {
        CamundaRequestTaskData taskData = CamundaRequestTaskData.builder()
            .action(Action.CREATE)
            .caseReference(caseId)
            .taskType(taskType)
            .taskDescription(taskDescription)
            .idempotencyKey(UUID.randomUUID())
            .taskDetails(taskDetails)
            .assignee(assignee)
            .urgent(urgent)
            .messageId(messageId)
            .build();

        scheduleCamundaRequest(taskData, scheduledTo);
    }

    /**
     * Creates a task in a process category of its own as well as its type's, so {@link #cancelTaskInCategory(long,
     * TaskType, String)} can cancel it without its type's other tasks on the case.
     */
    public void createTaskInCategory(long caseId, TaskType taskType, String taskDescription, String processCategory) {
        CamundaRequestTaskData taskData = CamundaRequestTaskData.builder()
            .action(Action.CREATE)
            .caseReference(caseId)
            .taskType(taskType)
            .taskDescription(taskDescription)
            .idempotencyKey(UUID.randomUUID())
            .taskDetails(Map.of())
            .processCategory(processCategory)
            .build();
        scheduleCamundaRequest(taskData, Instant.now(utcClock));
    }

    /** Cancels the case's tasks of the type created in the process category, leaving its type's others alone. */
    public void cancelTaskInCategory(long caseId, TaskType taskType, String processCategory) {
        CamundaRequestTaskData taskData = CamundaRequestTaskData.builder()
            .action(Action.CANCEL)
            .caseReference(caseId)
            .taskType(taskType)
            .processCategory(processCategory)
            .build();
        scheduleCamundaRequest(taskData, Instant.now(utcClock));
    }

    /**
     * Cancels one side's task about the message, once the message is answered without it. The other side's task about
     * the same message, such as the one the answer creates, is left alone.
     */
    public void cancelMessageTask(long caseId, UUID messageId, TaskType side) {
        CamundaRequestTaskData taskData = CamundaRequestTaskData.builder()
            .action(Action.CANCEL)
            .caseReference(caseId)
            .messageId(messageId.toString())
            .taskType(side)
            .build();
        scheduleCamundaRequest(taskData, Instant.now(utcClock));
    }

    private static String messageCategory(String messageId) {
        return "message_" + messageId;
    }

    public void cancelTask(long caseId, TaskType taskType) {
        CamundaRequestTaskData taskData = CamundaRequestTaskData.builder()
            .action(Action.CANCEL)
            .caseReference(caseId)
            .taskType(taskType)
            .build();
        scheduleCamundaRequest(taskData, Instant.now(utcClock));
    }

    void handleRequest(CamundaRequestTaskData taskData) {
        if (taskData.getAction() == Action.CREATE) {
            requestTaskCreation(
                taskData.getCaseReference(),
                taskData.getTaskType(),
                taskData.getTaskDescription(),
                taskData.getIdempotencyKey(),
                taskData.getTaskDetails(),
                taskData.getAssignee(),
                taskData.getUrgent(),
                taskData.getMessageId(),
                taskData.getProcessCategory()
            );
        } else if (taskData.getAction() == Action.CANCEL) {
            requestTaskCancellation(
                taskData.getCaseReference(),
                taskData.getTaskType(),
                Stream.of(taskData.getTaskType() == null ? null : taskData.getTaskType().getId(),
                        taskData.getMessageId() == null ? null : messageCategory(taskData.getMessageId()),
                        taskData.getProcessCategory())
                    .filter(Objects::nonNull).toList()
            );
        }
    }

    private void scheduleCamundaRequest(CamundaRequestTaskData taskData, Instant scheduledTo) {
        if (!featureToggleService.isEnabled(FeatureFlag.CASEWORKER_WA)) {
            log.info("Skipped scheduling Camunda request for {}", taskData.getCaseReference());
            return;
        }

        schedulerClient.scheduleIfNotExists(
            CAMUNDA_REQUEST_TASK_DESCRIPTOR
                .instance(UUID.randomUUID().toString())
                .data(taskData)
                .scheduledTo(scheduledTo));
    }

    private void requestTaskCreation(
        long caseId, TaskType taskType,
        String taskDescription,
        UUID idempotencyKey,
        Map<String, Object> taskDetails,
        String assignee,
        Boolean urgent,
        String messageId,
        String processCategory
    ) {
        if (!featureToggleService.isEnabled(FeatureFlag.CASEWORKER_WA)) {
            log.info("Skipped creating task for {}", caseId);
            return;
        }

        log.info("Creating task for {}", caseId);
        Map<String, DmnValue<?>> processVariables = new ConcurrentHashMap<>();

        LocalDateTime delayUntil = LocalDateTime.now(utcClock);

        // Note: A few fields are stripped out by wa-task-monitor before the task attributes are passed
        // to the configuration DMN, so should be not used as a custom field if that field is going to be
        // referenced in the configuration DMN
        // The fields that are removed are: dueDate, assignee, priorityDate, description, name, location, locationName,
        // region

        processVariables.put("taskState", dmnStringValue(UNCONFIGURED));
        processVariables.put("caseTypeId", dmnStringValue(CaseType.getCaseType()));
        processVariables.put("jurisdiction", dmnStringValue(CaseType.getJurisdictionId()));
        processVariables.put("name", dmnStringValue(taskType.getName()));
        processVariables.put("taskDescription", dmnStringValue(taskDescription));
        processVariables.put("taskId", dmnStringValue(taskType.getId()));
        processVariables.put("caseId", dmnStringValue(Long.toString(caseId)));
        processVariables.put("delayUntil", dmnStringValue(delayUntil.format(ISO_LOCAL_DATE_TIME)));
        processVariables.put("hasWarnings", dmnBooleanValue(false));
        processVariables.put("warningList", dmnStringValue(EMPTY_WARNINGS_LIST));
        processVariables.put(PROCESS_CATEGORY + taskType.getId(), dmnBooleanValue(true));
        processVariables.put("pcsApiEnv", dmnStringValue(pcsApiEnvironment));
        if (idempotencyKey != null) {
            processVariables.put("idempotencyKey", dmnStringValue(idempotencyKey.toString()));
        } else {
            log.warn("No idempotency key provided for task of type {}", taskType);
        }
        // Not "assignee", which wa-task-monitor drops: the configuration DMN makes it the task's assignee.
        if (assignee != null) {
            processVariables.put("assigneeId", dmnStringValue(assignee));
        }
        if (urgent != null) {
            processVariables.put("urgent", dmnStringValue(urgent ? "Yes" : "No"));
        }
        if (messageId != null) {
            processVariables.put("messageId", dmnStringValue(messageId));
            // So the task can be cancelled on its own when its message is closed without it.
            processVariables.put(PROCESS_CATEGORY + messageCategory(messageId), dmnBooleanValue(true));
        }

        if (processCategory != null) {
            processVariables.put(PROCESS_CATEGORY + processCategory, dmnBooleanValue(true));
        }

        // Default values - WA task due date is configured in configuration dmn
        LocalDateTime dueDate = LocalDateTime.of(2050, 1, 1, 17, 0, 0);
        processVariables.put("dueDate", dmnStringValue(dueDate.format(ISO_LOCAL_DATE_TIME)));
        processVariables.put("workingDaysAllowed", dmnIntegerValue(99));

        PcsCaseEntity pcsCaseEntity = loadCase(caseId);

        addLocationDataToTask(pcsCaseEntity, processVariables);

        WaTaskEntity waTaskEntity = saveWaTaskRequest(pcsCaseEntity, taskType, Action.CREATE, taskDetails);
        processVariables.put("pcsTaskId", dmnIntegerValue(waTaskEntity.getId()));

        SendMessageRequest request = SendMessageRequest.builder()
            .messageName(CREATE)
            .processVariables(processVariables)
            .all(false)
            .build();

        sendCamundaRequest(request, caseId);
    }

    /** Cancels the case's tasks in every one of the process categories. */
    private void requestTaskCancellation(Long caseId, TaskType taskType, List<String> processCategories) {
        if (!featureToggleService.isEnabled(FeatureFlag.CASEWORKER_WA)) {
            log.info("Skipped cancelling task for {}", caseId);
            return;
        }

        Map<String, DmnValue<?>> correlationKeys = new ConcurrentHashMap<>();
        correlationKeys.put("caseId", dmnStringValue(caseId.toString()));
        processCategories.forEach(category -> correlationKeys.put(PROCESS_CATEGORY + category, dmnBooleanValue(true)));

        Map<String, DmnValue<?>> processVariables = new ConcurrentHashMap<>();
        processVariables.put("cancellationProcess", dmnStringValue(CANCELLATION_PROCESS));

        SendMessageRequest request = SendMessageRequest.builder()
            .messageName(CANCEL)
            .processVariables(processVariables)
            .correlationKeys(correlationKeys)
            .all(true)
            .build();

        PcsCaseEntity pcsCaseEntity = loadCase(caseId);
        WaTaskEntity waTaskEntity = saveWaTaskRequest(pcsCaseEntity, taskType, Action.CANCEL, null);
        processVariables.put("pcsTaskId", dmnIntegerValue(waTaskEntity.getId()));
        sendCamundaRequest(request, caseId);
    }

    private void sendCamundaRequest(SendMessageRequest request, long caseId) {
        String s2sToken = authTokenGenerator.generate();

        try {
            log.info("Camunda request for case id {}: {}", caseId, request);
            workAllocationWorkflowApi.sendMessage(s2sToken, request);
        } catch (Exception e) {
            log.error("Failed to send Camunda request for caseId {}", caseId, e);
            throw e;
        }
    }

    private DmnValue<String> dmnStringValue(String value) {
        return DmnValue.<String>builder().value(value).type("String").build();
    }

    private DmnValue<Integer> dmnIntegerValue(Integer value) {
        return DmnValue.<Integer>builder().value(value).type("Integer").build();
    }

    private DmnValue<Boolean> dmnBooleanValue(Boolean value) {
        return DmnValue.<Boolean>builder().value(value).type("Boolean").build();
    }

    private PcsCaseEntity loadCase(long caseReference) {
        return pcsCaseRepository.findByCaseReference(caseReference)
            .orElseThrow(() -> new CaseNotFoundException(caseReference));
    }

    private void addLocationDataToTask(PcsCaseEntity pcsCaseEntity, Map<String, DmnValue<?>> processVariables) {
        try {
            Integer locationId = pcsCaseEntity.getBaseLocation();
            List<CourtVenue> courtVenues = locationReferenceService.getCourtVenues(List.of(locationId));
            String locationName = CollectionUtils.isEmpty(courtVenues) ? UNABLE_TO_FIND_LOCATION :
                courtVenues.getFirst().courtName();

            processVariables.put("taskLocationId", dmnIntegerValue(locationId));
            processVariables.put("taskLocationName", dmnStringValue(locationName));
            processVariables.put("taskRegion", dmnIntegerValue(pcsCaseEntity.getRegionId()));
        } catch (Exception e) {
            log.error("Failed to get location and region data", e);
            processVariables.put("taskLocationId", dmnIntegerValue(1));
            processVariables.put("taskLocationName", dmnStringValue(UNABLE_TO_FIND_LOCATION));
            processVariables.put("taskRegion", dmnIntegerValue(1));
        }
    }

    private WaTaskEntity saveWaTaskRequest(
        PcsCaseEntity pcsCaseEntity,
        TaskType taskType,
        Action action,
        Map<String, Object> taskDetails
    ) {
        WaTaskEntity waTaskEntity = WaTaskEntity.builder()
            .action(action)
            .taskType(taskType)
            .taskDetails(taskDetails)
            .requestedAt(Instant.now(utcClock))
            .pcsCase(pcsCaseEntity)
            .build();

        return waTaskRepository.save(waTaskEntity);
    }

}
