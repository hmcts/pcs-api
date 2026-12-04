package uk.gov.hmcts.reform.pcs.camunda;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

import java.util.Map;
import java.util.UUID;

@Data
@Builder
@AllArgsConstructor
public class CamundaRequestTaskData {

    public enum Action {
        CREATE,
        CANCEL
    }

    private final Action action;

    private final long caseReference;

    private final TaskType taskType;

    private final String taskDescription;

    private final UUID idempotencyKey;

    private Map<String, Object> taskDetails;

    /** Whom the task is for, which the configuration DMN makes its assignee. */
    private final String assignee;

    /** Whether the task is urgent, which the configuration DMN gives a higher priority; null if it does not say. */
    private final Boolean urgent;

    /** The message the task is about, which the configuration DMN gives the task, so its event acts on that one. */
    private final String messageId;

    /**
     * A process category of its own, such as the document the task is about, so the task can be cancelled alone; null
     * if it has none.
     */
    private final String processCategory;

}
