package uk.gov.hmcts.reform.pcs.ccd.common;

import uk.gov.hmcts.ccd.sdk.tasklist.TaskListSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;

import java.util.function.Consumer;

/**
 * A task list section as the event declares it: its ID, title and rules. The pages added after it belong to it.
 */
public record TaskListSectionDeclaration(String id, String title,
                                         Consumer<TaskListSection.Builder<PCSCase>> rules) {
}
