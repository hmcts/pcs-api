package uk.gov.hmcts.reform.pcs.ccd.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * Keeps the derived parts of {@link ClaimDraftDetails} out of the saved draft.
 */
@SuppressWarnings("unused")
public abstract class ClaimDraftDetailsDraftMixIn {

    @JsonIgnore
    private String claimSummaryMarkdown;

    @JsonIgnore
    private ClaimTaskListFields taskList;
}
