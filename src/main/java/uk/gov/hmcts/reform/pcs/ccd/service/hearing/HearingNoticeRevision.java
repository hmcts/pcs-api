package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * The details of a hearing a notice of hearing was generated from: its listing, notice number and recipients. If
 * any of them has changed by the time the notice is attached, the notice is out of date and must not be sent.
 */
public record HearingNoticeRevision(LocalDateTime hearingDate, Integer noticeNumber, List<UUID> recipientIds) {
}
