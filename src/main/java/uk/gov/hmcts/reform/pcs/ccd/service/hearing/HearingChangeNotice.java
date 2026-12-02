package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingChange;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * A hearing change notice to send, fixed when staff vacate or adjourn the hearing. It names the listing the parties
 * were told about, which an adjournment replaces, and who is told: the parties selected for a without-notice
 * hearing, or {@code null} for every claimant and defendant.
 */
public record HearingChangeNotice(Integer hearingId, HearingChange change, Integer noticeNumber,
                                  LocalDateTime originalHearingDate, List<UUID> recipientPartyIds) {
}
