package uk.gov.hmcts.reform.pcs.ccd.tasklist;

public record SectionStatus<T>(TaskListSection<T> section, TaskStatus status, String entryPage) {
}
