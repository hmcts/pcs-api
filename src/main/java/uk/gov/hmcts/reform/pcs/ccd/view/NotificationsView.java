package uk.gov.hmcts.reform.pcs.ccd.view;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.pebbletemplates.pebble.PebbleEngine;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.bankholidays.BankHolidays;
import uk.gov.hmcts.ccd.sdk.bankholidays.Division;
import uk.gov.hmcts.ccd.sdk.bankholidays.UnknownBankHolidaysException;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.PackDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.PackDocumentRef;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimActivityLogEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.LetterEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimActivityLogRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.LetterRepository;
import uk.gov.hmcts.reform.pcs.exception.TemplateRenderingException;
import uk.gov.hmcts.reform.pcs.notify.entities.CaseNotification;
import uk.gov.hmcts.reform.pcs.notify.repository.NotificationRepository;

import java.io.IOException;
import java.io.StringWriter;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static uk.gov.hmcts.reform.pcs.config.ClockConfiguration.UK_ZONE_ID;

/**
 * The Notifications tab: the emails and letters sent on the case, newest first. Letters are those Send Letter
 * accepted for bulk print; a send that failed before that is not shown.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationsView {

    private static final Pattern BETWEEN_TAGS = Pattern.compile(">\\s*\\n\\s*<");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy");
    private static final int POSTAL_RECEIPT_DAYS = 4;
    private static final String SYSTEM = "System";

    private final PebbleEngine pebbleEngine;
    private final NotificationRepository notificationRepository;
    private final ClaimActivityLogRepository claimActivityLogRepository;
    private final LetterRepository letterRepository;
    private final BankHolidays bankHolidays;
    private final ObjectMapper objectMapper;

    /**
     * One notification as the tab shows it: a summary row, then the details behind it.
     */
    public record Notification(LocalDateTime when, String whenLabel, String to, String channel, String subject,
                               String status, String statusColour, List<Row> details) {
    }

    public record Row(String label, String value) {

        static Row of(String label, Object value) {
            String text = switch (value) {
                case null -> "Not recorded";
                case LocalDateTime dateTime -> DATE_TIME.format(dateTime);
                case LocalDate date -> DATE.format(date);
                default -> value.toString();
            };
            return new Row(label, text);
        }
    }

    public void setCaseFields(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        Map<UUID, DocumentEntity> documents = pcsCaseEntity.getDocuments().stream()
            .collect(Collectors.toMap(DocumentEntity::getId, Function.identity(), (a, b) -> a));
        // Each letter's PACK_SENT row says what it carried; loading them up front saves a query per letter.
        Map<Integer, ClaimActivityLogEntity> activities = claimActivityLogRepository
            .findAllByPcsCase_Id(pcsCaseEntity.getId()).stream()
            .collect(Collectors.toMap(ClaimActivityLogEntity::getId, Function.identity()));

        List<Notification> notifications = Stream.concat(
                notificationRepository.findAllByPcsCase_Id(pcsCaseEntity.getId()).stream().map(this::email),
                letterRepository.findAllByClaimActivity_PcsCase_Id(pcsCaseEntity.getId()).stream()
                    .map(letter -> letter(letter, activities.get(letter.getClaimActivity().getId()), documents)))
            .sorted(Comparator.comparing(Notification::when, Comparator.nullsLast(Comparator.reverseOrder())))
            .toList();

        StringWriter writer = new StringWriter();
        try {
            pebbleEngine.getTemplate("tabs/notifications").evaluate(writer, Map.of("notifications", notifications));
        } catch (IOException e) {
            throw new TemplateRenderingException("Failed to render template", e);
        }
        // XUI shows the label with white-space: pre-wrap, so the template's indentation would render as blank space.
        pcsCase.setNotificationsMarkdown(BETWEEN_TAGS.matcher(writer.toString().strip()).replaceAll("><"));
    }

    private Notification email(CaseNotification notification) {
        boolean submitted = notification.getSubmittedAt() != null;
        LocalDateTime when = ukTime(submitted ? notification.getSubmittedAt() : notification.getScheduledAt());
        String whenLabel = submitted ? "Sent on" : "Scheduled for";
        String status = emailStatus(notification);
        String party = partyName(notification.getPartyId());

        List<Row> details = new ArrayList<>();
        details.add(Row.of(whenLabel, when));
        details.add(Row.of("To", party));
        details.add(Row.of("Email address", notification.getRecipient()));
        details.add(Row.of("Channel", "Email"));
        details.add(Row.of("Subject", notification.getSubject()));
        details.add(Row.of("Notification", notification.getBody()));
        details.add(Row.of("Generated by", SYSTEM));
        details.add(Row.of("Status", status));
        details.add(Row.of("Status updated", ukTime(notification.getLastUpdatedAt())));
        details.add(Row.of("GOV.UK Notify reference", notification.getProviderNotificationId()));

        return new Notification(when, whenLabel, party != null ? party : notification.getRecipient(), "Email",
            notification.getSubject(), status, emailColour(notification), details);
    }

    private Notification letter(LetterEntity letter, ClaimActivityLogEntity sent,
                                Map<UUID, DocumentEntity> documents) {
        PackDetails pack = packDetails(sent);
        LocalDateTime when = fromUtc(sent.getCreatedAt());
        String party = partyName(sent.getParty());
        String packType = pack == null || pack.packType() == null ? null : humanise(pack.packType().name());
        String status = letterStatus(letter);
        LocalDateTime printedAt = fromUtc(letter.getPrintedAt());

        List<Row> details = new ArrayList<>();
        details.add(Row.of("Submitted to Bulk Print", when));
        details.add(Row.of("To", party));
        details.add(Row.of("Addressed to", letter.getRecipientName()));
        details.add(Row.of("Address used", letter.getRecipientAddress() == null ? null
            : String.join("\n", letter.getRecipientAddress())));
        details.add(Row.of("Channel", "Post"));
        details.add(Row.of("Pack", packType));
        details.add(Row.of("Documents", documentList(pack, documents)));
        details.add(Row.of("Generated by", SYSTEM));
        details.add(Row.of("Status", status));
        details.add(Row.of("Letter ID", letter.getLetterId()));
        details.add(Row.of("Sent to print", fromUtc(letter.getSentToPrintAt())));
        details.add(Row.of("Printed on", printedAt));
        details.add(Row.of("Treated as received on", treatedAsReceived(letter, printedAt)));
        details.add(Row.of("Status checked", fromUtc(letter.getLastCheckedAt())));

        return new Notification(when, "Sent on", party, "Post", packType, status, letterColour(letter), details);
    }

    private static String letterStatus(LetterEntity letter) {
        return switch (letter.getStatus()) {
            case CREATED, UPLOADED -> "Awaiting print confirmation";
            case FAILED_TO_UPLOAD -> "Retrying";
            case POSTED -> "Posted";
            case POSTED_LOCALLY -> "Posted locally";
            case ABORTED, NOT_SENT, SKIPPED -> "Failed";
            case NO_REPORT_ABORTED -> "Print unconfirmed: needs attention";
        };
    }

    private static String letterColour(LetterEntity letter) {
        return switch (letter.getStatus()) {
            case POSTED, POSTED_LOCALLY -> "green";
            case NO_REPORT_ABORTED -> "orange";
            case ABORTED, NOT_SENT, SKIPPED -> "red";
            default -> "blue";
        };
    }

    /**
     * Rule 29: the fourth day after the UK date of printing, not counting that date, weekends or England and Wales
     * bank holidays (which include Christmas Day and Good Friday). Only a letter reported printed has one.
     */
    private Object treatedAsReceived(LetterEntity letter, LocalDateTime printedAt) {
        if (printedAt == null || letter.getStatus().isFailed()) {
            return null;
        }
        LocalDate day = printedAt.toLocalDate();
        try {
            for (int counted = 0; counted < POSTAL_RECEIPT_DAYS; ) {
                day = day.plusDays(1);
                if (day.getDayOfWeek() != DayOfWeek.SATURDAY && day.getDayOfWeek() != DayOfWeek.SUNDAY
                    && !bankHolidays.isBankHoliday(Division.ENGLAND_AND_WALES, day)) {
                    counted++;
                }
            }
        } catch (UnknownBankHolidaysException e) {
            return "Not known yet: bank holidays for " + day.getYear() + " are not published";
        }
        return day;
    }

    private PackDetails packDetails(ClaimActivityLogEntity activity) {
        if (activity.getDetails() == null) {
            return null;
        }
        try {
            return objectMapper.readValue(activity.getDetails(), PackDetails.class);
        } catch (Exception e) {
            log.warn("Unreadable pack details on claim_activity_log {}", activity.getId(), e);
            return null;
        }
    }

    private static String documentList(PackDetails pack, Map<UUID, DocumentEntity> documents) {
        if (pack == null || pack.documents() == null || pack.documents().isEmpty()) {
            return null;
        }
        return pack.documents().stream()
            .map(ref -> describe(ref, documents.get(ref.id())))
            .collect(Collectors.joining("\n"));
    }

    private static String describe(PackDocumentRef ref, DocumentEntity document) {
        String type = ref.type() == null ? "Document" : ref.type().getLabel();
        return document == null ? type : type + " (" + document.getFileName() + ")";
    }

    private static String emailStatus(CaseNotification notification) {
        if (notification.getStatus() == null) {
            return null;
        }
        return switch (notification.getStatus()) {
            case CREATED, PENDING_SCHEDULE, SCHEDULED -> "Waiting to send";
            case SUBMITTED -> "Submitted to GOV.UK Notify";
            case SENDING -> "Sending";
            case DELIVERED -> "Delivered";
            case PERMANENT_FAILURE, TEMPORARY_FAILURE, TECHNICAL_FAILURE -> "Failed";
        };
    }

    private static String emailColour(CaseNotification notification) {
        if (notification.getStatus() == null) {
            return "grey";
        }
        return switch (notification.getStatus()) {
            case DELIVERED -> "green";
            case PERMANENT_FAILURE, TEMPORARY_FAILURE, TECHNICAL_FAILURE -> "red";
            default -> "blue";
        };
    }

    private static String partyName(PartyEntity party) {
        if (party == null) {
            return null;
        }
        if (party.getOrgName() != null && !party.getOrgName().isBlank()) {
            return party.getOrgName();
        }
        String name = Stream.of(party.getFirstName(), party.getLastName())
            .filter(Objects::nonNull).filter(part -> !part.isBlank())
            .collect(Collectors.joining(" "));
        return name.isEmpty() ? null : name;
    }

    private static String humanise(String enumName) {
        String words = enumName.replace('_', ' ').toLowerCase();
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    /**
     * {@code letter} timestamps are UTC, and so is {@code claim_activity_log.created_at} where the JVM runs in UTC,
     * as it does when deployed.
     */
    private static LocalDateTime fromUtc(LocalDateTime utc) {
        return utc == null ? null : ukTime(utc.toInstant(ZoneOffset.UTC));
    }

    private static LocalDateTime ukTime(Instant instant) {
        return instant == null ? null : LocalDateTime.ofInstant(instant, UK_ZONE_ID);
    }
}
