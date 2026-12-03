package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingNoticeWording;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingType;

import java.time.LocalDateTime;

/** The columns of public.hearing that an amendment can change, as an audited hearing row holds them. */
record AuditedHearing(LocalDateTime hearingDate, HearingType type, String otherHearingType,
                      HearingNoticeWording noticeWording, Integer durationDays, Integer durationHours,
                      Integer durationMinutes, String notes, VerticalYesNo issueNotice,
                      VerticalYesNo isWithoutNotice, String additionalInformation, Boolean cancelled) {
}
