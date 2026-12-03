package uk.gov.hmcts.reform.pcs.document.model.hearingnotice;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

/**
 * Docmosis merge-field payload for the hearing change notice, one per recipient. Field names must match
 * {@code CV-PCS-HNO-ENG-Hearing-Change-Notice.docx}. The hearing date and time are the original listing's;
 * {@code hearingChange} completes the sentence about it, e.g. "has been adjourned", and {@code nextSteps} is a
 * complete sentence.
 */
@Data
@SuperBuilder
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class HearingChangeNoticePayload extends HearingNoticePayload {

    private String hearingChange;
    private String nextSteps;

}
