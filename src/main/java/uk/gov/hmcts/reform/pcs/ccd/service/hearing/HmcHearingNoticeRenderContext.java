package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import uk.gov.hmcts.reform.pcs.document.model.hearingnotice.HmcHearingNoticePayload;

import java.util.UUID;

/**
 * Everything needed to generate one recipient's new hearing notice for a hearing listed through HMC, loaded inside
 * the read-only transaction so generation runs with no transaction and no lazy JPA access. The notice number is
 * the one the filename was built with, so the notice is not attached if another notice took that number meanwhile.
 * The template is the English or the Welsh notice, as the recipient's communication language needs.
 */
public record HmcHearingNoticeRenderContext(UUID partyId, HmcHearingNoticePayload payload, String templateId,
                                            String filename, int noticeNumber) {
}
