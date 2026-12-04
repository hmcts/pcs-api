package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import uk.gov.hmcts.reform.pcs.document.model.hearingnotice.HearingNoticePayload;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Everything needed to generate one recipient's notice, loaded inside the read-only transaction so the
 * generation itself runs with no transaction and no lazy JPA access. The hearing's date when the notice was
 * built is kept so a notice for a listing changed meanwhile is not attached.
 */
public record HearingNoticeRenderContext(UUID partyId, HearingNoticePayload payload, String filename,
                                         String templateId, LocalDateTime hearingDate) {
}
