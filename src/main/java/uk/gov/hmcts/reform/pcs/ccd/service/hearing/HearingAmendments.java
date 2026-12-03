package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import com.fasterxml.jackson.databind.JsonNode;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;
import uk.gov.hmcts.reform.pcs.audit.AuditHistory;
import uk.gov.hmcts.reform.pcs.audit.AuditedTable;
import uk.gov.hmcts.reform.pcs.audit.Describer;
import uk.gov.hmcts.reform.pcs.audit.Revision;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.Hearing;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingType;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.manageHearing;

/** Staff's edits to a case's hearings, read from the audit of the Manage hearing events that made them. */
@Component
public class HearingAmendments {

    public static final String NOT_RECORDED = "Not recorded";

    private static final String RECIPIENTS = "hearing_notice_party";
    private static final AuditedTable HEARINGS = AuditedTable.table("hearing").withChildren(RECIPIENTS)
        .fromEvents(manageHearing.name());
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("d MMMM yyyy 'at' h:mma", Locale.UK);
    private static final DurationFormatter DURATION = new DurationFormatter();

    private static final Describer<AuditedHearing> DETAILS = Describer.describe(AuditedHearing.class)
        .detail("Date and time", hearing -> hearing.hearingDate() == null ? NOT_RECORDED
            : DATE_TIME.format(hearing.hearingDate()))
        .detail("Hearing type", hearing -> hearing.type() == HearingType.OTHER
            && StringUtils.isNotBlank(hearing.otherHearingType())
            ? StringUtils.normalizeSpace(hearing.otherHearingType()) : label(hearing.type()))
        .detail("Wording for hearing notice", hearing -> label(hearing.noticeWording()))
        .detail("Duration", hearing -> StringUtils.defaultIfEmpty(DURATION.format(
            hearing.durationDays(), hearing.durationHours(), hearing.durationMinutes()), NOT_RECORDED))
        .detail(Hearing.NOTES_LABEL, hearing -> StringUtils.defaultIfBlank(hearing.notes(), NOT_RECORDED))
        .detail("Hearing notice to be issued", hearing -> label(hearing.issueNotice()))
        .detail("Without notice", hearing -> label(hearing.isWithoutNotice()))
        .detail("Additional information",
            hearing -> StringUtils.defaultIfBlank(hearing.additionalInformation(), NOT_RECORDED));

    private final AuditHistory auditHistory;

    public HearingAmendments(AuditHistory auditHistory) {
        this.auditHistory = auditHistory;
    }

    /** The edits to the case's hearings, newest first. */
    public List<HearingAmendment> forCase(PcsCaseEntity pcsCase) {
        if (pcsCase.getHearings().isEmpty() || pcsCase.getCaseReference() == null) {
            return List.of();
        }
        Map<String, HearingEntity> hearings = pcsCase.getHearings().stream()
            .collect(Collectors.toMap(hearing -> String.valueOf(hearing.getId()), Function.identity()));
        Map<String, String> parties = pcsCase.getParties().stream()
            .collect(Collectors.toMap(party -> party.getId().toString(), PartyService::partyName));
        return auditHistory.history(pcsCase.getCaseReference(), HEARINGS).stream()
            .filter(revision -> hearings.containsKey(revision.rowKey().getFirst()))
            .filter(HearingAmendments::isEdit)
            .map(revision -> new HearingAmendment(revision.at(), revision.userName(),
                hearings.get(revision.rowKey().getFirst()), revision.summary(), revision.changes(DETAILS),
                names(revision.children(RECIPIENTS).added(), parties),
                names(revision.children(RECIPIENTS).removed(), parties)))
            .toList().reversed();
    }

    /** Manage hearing also adds and cancels hearings: an edit updates one, or only who receives its notice. */
    private static boolean isEdit(Revision revision) {
        if (revision.operation() == null) {
            return true;
        }
        return revision.operation() == Revision.Operation.UPDATE
            && (!Boolean.TRUE.equals(revision.after(AuditedHearing.class).cancelled())
            || Boolean.TRUE.equals(revision.before(AuditedHearing.class).cancelled()));
    }

    private static List<String> names(List<JsonNode> recipients, Map<String, String> parties) {
        return recipients.stream()
            .map(recipient -> parties.getOrDefault(recipient.path("party_id").asText(), "Unknown party"))
            .sorted()
            .toList();
    }

    private static String label(HasLabel value) {
        return value == null ? NOT_RECORDED : value.getLabel();
    }
}
