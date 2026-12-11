package uk.gov.hmcts.reform.pcs.document.model.hearingnotice;

import lombok.Builder;
import lombok.Data;
import uk.gov.hmcts.reform.docassembly.domain.FormPayload;

import java.util.List;

/**
 * Docmosis merge-field payload for the new hearing notice issued when List Assist lists a hearing requested
 * through HMC, one per recipient. Field names match {@code CV-PCS-HNO-ENG-New-Hearing-Notice.docx}; those it shares
 * with the notice of hearing ({@link HearingNoticePayload}) have the same names, so both templates use the same
 * tags for the recipient's name and address and the parties.
 */
@Data
@Builder
public class HmcHearingNoticePayload implements FormPayload {

    private String recipientName;
    private boolean hasLitigationFriend;
    private String litigationFriendName;
    private String recipientAddressLine1;
    private String recipientAddressLine2;
    private String recipientAddressLine3;
    private String recipientPostTown;
    private String recipientCounty;
    private String recipientPostcode;
    private boolean hasAddressLine2;
    private boolean hasAddressLine3;
    private boolean hasCounty;
    private String courtHeading;
    private String courtShortName;
    private String caseReference;
    private String claimantName;
    private String defendantName;
    private String reference;
    private String issueDate;
    private String salutationName;
    private String hearingType;
    private String hearingChannel;
    private List<HmcHearingNoticeDay> hearingDays;
}
