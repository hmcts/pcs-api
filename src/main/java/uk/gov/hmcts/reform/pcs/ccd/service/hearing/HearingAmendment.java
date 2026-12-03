package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import uk.gov.hmcts.reform.pcs.audit.Describer.Change;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;

import java.time.Instant;
import java.util.List;

/**
 * One edit staff made to a hearing in Manage hearing.
 *
 * @param reason why staff amended the hearing, or null when they were not asked
 * @param changes the hearing details the edit changed
 * @param recipientsAdded the names of parties the edit added to the hearing notice's recipients
 * @param recipientsRemoved the names of parties the edit removed from them
 */
public record HearingAmendment(Instant at, String amendedBy, HearingEntity hearing, String reason,
                               List<Change> changes, List<String> recipientsAdded,
                               List<String> recipientsRemoved) {
}
