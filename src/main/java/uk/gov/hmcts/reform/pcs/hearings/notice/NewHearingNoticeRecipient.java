package uk.gov.hmcts.reform.pcs.hearings.notice;

import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;

/**
 * A party to be emailed their New Hearing Notice.
 *
 * @param party the claimant or defendant the notice is for
 * @param role the party's role on the claim
 * @param email the legal representative's, litigation friend's or party's own email address
 */
public record NewHearingNoticeRecipient(PartyEntity party, PartyRole role, String email) {
}
