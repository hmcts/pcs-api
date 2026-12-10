package uk.gov.hmcts.reform.pcs.hearings.notice;

import org.apache.commons.lang3.StringUtils;
import uk.gov.hmcts.reform.pcs.document.model.hearingnotice.HmcHearingNoticeDay;
import uk.gov.hmcts.reform.pcs.document.model.hearingnotice.HmcHearingNoticePayload;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.TemplatePersonalisation;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The personalisation sent to the New Hearing Notice templates in Gov Notify. It is the notice document's content
 * ({@link HmcHearingNoticePayload}) under the same field names, so the email and the letter say the same thing,
 * with these changes for Gov Notify:
 *
 * <ul>
 *     <li>{@code recipientAddress}: the address lines in one field, one line per line</li>
 *     <li>{@code hasLitigationFriend}: "yes" or "no", for the "By way of litigation friend" line</li>
 *     <li>{@code hearingDays}: a list, one line per hearing day, worded as on the notice document</li>
 *     <li>a field the notice leaves empty is sent as an empty string, as Gov Notify needs a value for each</li>
 * </ul>
 */
public record NewHearingNoticePersonalisation(Map<String, Object> fields) implements TemplatePersonalisation {

    // The wording of a hearing day on the English and the Welsh notice templates alike.
    static final String HEARING_DAY_FORMAT = "%s at %s for %s at %s, %s";

    public NewHearingNoticePersonalisation {
        fields = Map.copyOf(fields);
    }

    public static Map<String, Object> fieldsOf(HmcHearingNoticePayload notice) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("recipientName", text(notice.getRecipientName()));
        fields.put("hasLitigationFriend", notice.isHasLitigationFriend() ? "yes" : "no");
        fields.put("litigationFriendName", text(notice.getLitigationFriendName()));
        fields.put("recipientAddress", Stream.of(notice.getRecipientAddressLine1(), notice.getRecipientAddressLine2(),
                                                 notice.getRecipientAddressLine3(), notice.getRecipientPostTown(),
                                                 notice.getRecipientCounty(), notice.getRecipientPostcode())
            .filter(StringUtils::isNotBlank)
            .collect(Collectors.joining("\n")));
        fields.put("courtHeading", text(notice.getCourtHeading()));
        fields.put("courtShortName", text(notice.getCourtShortName()));
        fields.put("caseReference", text(notice.getCaseReference()));
        fields.put("claimantName", text(notice.getClaimantName()));
        fields.put("defendantName", text(notice.getDefendantName()));
        fields.put("reference", text(notice.getReference()));
        fields.put("issueDate", text(notice.getIssueDate()));
        fields.put("salutationName", text(notice.getSalutationName()));
        fields.put("hearingType", text(notice.getHearingType()));
        fields.put("hearingChannel", text(notice.getHearingChannel()));
        fields.put("hearingDays", Stream.ofNullable(notice.getHearingDays())
            .flatMap(List::stream)
            .filter(Objects::nonNull)
            .map(NewHearingNoticePersonalisation::hearingDay)
            .toList());
        return fields;
    }

    @Override
    public Map<String, Object> toMap() {
        return fields;
    }

    private static String hearingDay(HmcHearingNoticeDay day) {
        return HEARING_DAY_FORMAT.formatted(text(day.getHearingDate()), text(day.getHearingTime()),
            text(day.getHearingDuration()), text(day.getCourtName()), text(day.getCourtAddress()));
    }

    private static String text(String value) {
        return Objects.toString(value, "");
    }
}
