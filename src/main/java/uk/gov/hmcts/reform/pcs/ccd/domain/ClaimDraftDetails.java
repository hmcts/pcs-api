package uk.gov.hmcts.reform.pcs.ccd.domain;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;

/**
 * What a legal representative sees and decides about the draft of their claim. They are grouped so the case data
 * class stays compact; each is still its own case field.
 */
@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ClaimDraftDetails {

    /** The answers given so far, which the claim summary page shows. */
    @CCD(searchable = false)
    private String claimSummaryMarkdown;

    @JsonUnwrapped
    private ClaimTaskListFields taskList;

    @CCD(label = "Do you want to delete your answers and start again?", searchable = false)
    private YesOrNo startClaimAgain;
}
