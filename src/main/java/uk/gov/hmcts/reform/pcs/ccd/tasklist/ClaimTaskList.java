package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.ResolvedConfigRegistry;
import uk.gov.hmcts.ccd.sdk.api.Event;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskList;
import uk.gov.hmcts.reform.pcs.ccd.CaseType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;

import java.util.Map;
import java.util.Optional;

import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.resumePossessionClaim;

/**
 * The make a claim event's task list as the SDK resolved it from the definition, found when it is needed because
 * the registry is only complete once every event has been configured.
 */
@Component
public class ClaimTaskList {

    private final ObjectProvider<ResolvedConfigRegistry> registry;

    public ClaimTaskList(ObjectProvider<ResolvedConfigRegistry> registry) {
        this.registry = registry;
    }

    @SuppressWarnings("unchecked")
    public Optional<TaskList<PCSCase>> find() {
        return event().map(event -> (TaskList<PCSCase>) event.getTaskList());
    }

    /** The label of each page of the event, which names a question that has none of its own. */
    public Map<String, String> pageLabels() {
        return event().map(event -> event.getFields().getPageLabels()).orElse(Map.of());
    }

    private Optional<Event<?, ?, ?>> event() {
        return Optional.ofNullable(registry.getIfAvailable())
            .flatMap(found -> found.find(CaseType.getCaseType()))
            .<Event<?, ?, ?>>map(config -> config.getEvents().get(resumePossessionClaim.name()))
            .filter(event -> event.getTaskList() != null);
    }
}
