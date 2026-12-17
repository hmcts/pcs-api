package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The task list each event declared while its pages were configured, so views can render it.
 */
@Component
public class TaskListRegistry {

    private final Map<EventId, TaskList<PCSCase>> taskLists = new ConcurrentHashMap<>();

    public void register(EventId eventId, TaskList<PCSCase> taskList) {
        taskLists.put(eventId, taskList);
    }

    public Optional<TaskList<PCSCase>> find(EventId eventId) {
        return Optional.ofNullable(taskLists.get(eventId));
    }
}
