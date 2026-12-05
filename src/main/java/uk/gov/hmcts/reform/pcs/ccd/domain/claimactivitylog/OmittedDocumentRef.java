package uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog;

import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;

import java.util.UUID;

/**
 * A document that was meant to go in a pack but was left out of it, and why; see
 * {@link uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.OmittedEvidence}. Not covered by the pack, so never
 * counted as posted.
 */
public record OmittedDocumentRef(UUID id, DocumentType type, String reason, String detail) {
}
