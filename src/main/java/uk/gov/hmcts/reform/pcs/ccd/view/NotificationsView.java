package uk.gov.hmcts.reform.pcs.ccd.view;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.pebbletemplates.pebble.PebbleEngine;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.bankholidays.BankHolidays;
import uk.gov.hmcts.ccd.sdk.bankholidays.Division;
import uk.gov.hmcts.ccd.sdk.bankholidays.UnknownBankHolidaysException;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.NotificationsTabAccess;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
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
import uk.gov.hmcts.reform.pcs.ccd.service.UserRoleService;
import uk.gov.hmcts.reform.pcs.ccd.service.accesscode.AccessCodeLetterLanguage;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.LetterType;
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
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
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
    private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("d MMM yyyy");
    private static final int POSTAL_RECEIPT_DAYS = 4;
    private static final Pattern PARTY_SUFFIX = Pattern.compile(" - (Claimant|Defendant) \\d+(?=\\.[^.]*$|$)");
    // Documents PCS generates: their file names are internal, so the tab shows only what they are.
    private static final Set<DocumentType> GENERATED = EnumSet.of(DocumentType.CLAIM,
        DocumentType.DEFENDANT_ACCESS_CODE, DocumentType.DEFENDANT_RESPONSE, DocumentType.COUNTERCLAIM,
        DocumentType.GENERAL_APPLICATION, DocumentType.NOTICE_OF_HEARING, DocumentType.HEARING_CHANGE_NOTICE,
        DocumentType.NOTICE_OF_ALLOCATION_TO_TRACK, DocumentType.ORDER, DocumentType.WITH_NOTICE_ORDER,
        DocumentType.WITHOUT_NOTICE_ORDER, DocumentType.WRIT_OF_POSSESSION, DocumentType.WARRANT_OF_POSSESSION,
        DocumentType.POSTED_EVIDENCE);

    private final PebbleEngine pebbleEngine;
    private final NotificationRepository notificationRepository;
    private final ClaimActivityLogRepository claimActivityLogRepository;
    private final LetterRepository letterRepository;
    private final BankHolidays bankHolidays;
    private final ObjectMapper objectMapper;
    private final UserRoleService userRoleService;

    /**
     * One notification as a row of the tab. Each {@code ...Detail} is a second, smaller line under its cell, and
     * {@code body} is an email's text, shown on request.
     */
    public record Notification(LocalDateTime when, String to, String toDetail, String channel, String subject,
                               String subjectDetail, String body, String status, String statusDetail,
                               String statusColour) {
    }

    public void setCaseFields(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        // Only court staff and judges see the tab, so nobody else pays for building it.
        if (!pcsCase.hearingAndNotificationTabsEnabled()
            || !NotificationsTabAccess.canRead(userRoleService.getCurrentUserOrganisationalRoles().roles())) {
            return;
        }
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
        String party = partyName(notification.getPartyId());
        return new Notification(when, party != null ? party : notification.getRecipient(),
            party != null ? notification.getRecipient() : null, "Email", notification.getSubject(), null,
            notification.getBody(), emailStatus(notification), submitted ? null : "Scheduled",
            emailColour(notification));
    }

    private Notification letter(LetterEntity letter, ClaimActivityLogEntity sent,
                                Map<UUID, DocumentEntity> documents) {
        PackDetails pack = packDetails(sent);
        // The name the letter was addressed to; letters sent before that was recorded fall back to the party's name
        // as it is now, which a later correction may have changed.
        String party = partyName(sent.getParty());
        String to = letter.getRecipientName() != null ? letter.getRecipientName()
            : party == null ? null : party + " (current name)";
        String address = letter.getRecipientAddress() == null ? null : String.join(", ", letter.getRecipientAddress());
        String packType = pack == null || pack.packType() == null ? null : packLabel(pack.packType());
        return new Notification(fromUtc(sent.getCreatedAt()), to, address, "Post", packType,
            documentList(pack, documents), null, letterStatus(letter), printing(letter), letterColour(letter));
    }

    // When the letter was printed and, from that, when it is treated as received; until then, when Send Letter
    // sent it to print.
    private String printing(LetterEntity letter) {
        LocalDateTime printedAt = fromUtc(letter.getPrintedAt());
        if (printedAt == null) {
            LocalDateTime sentToPrintAt = fromUtc(letter.getSentToPrintAt());
            return sentToPrintAt == null ? null : "Sent to print " + SHORT_DATE.format(sentToPrintAt);
        }
        String printed = "Printed " + SHORT_DATE.format(printedAt);
        LocalDate received = treatedAsReceived(letter, printedAt);
        return received == null ? printed : printed + " · Treated as received " + SHORT_DATE.format(received);
    }

    private static String letterStatus(LetterEntity letter) {
        return switch (letter.getStatus()) {
            case CREATED, UPLOADED -> "Awaiting print confirmation";
            case FAILED_TO_UPLOAD -> "Retrying";
            case POSTED -> "Posted";
            case POSTED_LOCALLY -> "Posted locally";
            case ABORTED, NOT_SENT, SKIPPED -> "Failed";
            case NO_REPORT_ABORTED -> "Print unconfirmed";
        };
    }

    private static String letterColour(LetterEntity letter) {
        return switch (letter.getStatus()) {
            case POSTED, POSTED_LOCALLY -> "green";
            // Send Letter gives up on the printer's report a week after sending to print: confirmation is overdue.
            case NO_REPORT_ABORTED, ABORTED, NOT_SENT, SKIPPED -> "red";
            default -> "blue";
        };
    }

    /**
     * Rule 29: the fourth day after the UK date of printing, not counting that date, weekends or England and Wales
     * bank holidays (which include Christmas Day and Good Friday). Only a letter reported printed has one.
     */
    private LocalDate treatedAsReceived(LetterEntity letter, LocalDateTime printedAt) {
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
            // Bank holidays for that year are not published yet.
            return null;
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

    /**
     * A pack document by what it is rather than its stored file name, which for documents PCS generates carries
     * internal ids (the access code letter is named after the party's id). Only uploads, whose name is the one
     * the uploader gave, keep it alongside.
     */
    private static String describe(PackDocumentRef ref, DocumentEntity document) {
        DocumentType type = document != null && document.getType() != null ? document.getType() : ref.type();
        StringBuilder text = new StringBuilder(type == null ? "Document" : label(type));
        if (document != null && document.getLanguage() == AccessCodeLetterLanguage.WELSH) {
            text.append(" (Welsh)");
        }
        if (ref.defendantNumber() != null) {
            text.append(" – defendant ").append(ref.defendantNumber());
        }
        String uploadedName = document == null || GENERATED.contains(type) ? null : uploadedName(document);
        if (uploadedName != null) {
            text.append(type == null ? ": " : " · ").append(uploadedName);
        }
        return text.toString();
    }

    private static String label(DocumentType type) {
        return switch (type) {
            case CLAIM -> "Claim form";
            case DEFENDANT_ACCESS_CODE -> "Access code letter";
            case DEFENDANT_RESPONSE -> "Defence";
            default -> type.getLabel();
        };
    }

    // The name as uploaded, without the " - Claimant 1" PCS adds to it.
    private static String uploadedName(DocumentEntity document) {
        String fileName = document.getFileName();
        if (fileName == null || fileName.isBlank()) {
            return null;
        }
        return PARTY_SUFFIX.matcher(fileName).replaceFirst("");
    }

    private static String packLabel(LetterType packType) {
        return switch (packType) {
            case CLAIMANT_CLAIM_PACK -> "Claim pack (claimant)";
            case DEFENDANT_CLAIM_PACK -> "Claim pack (defendant)";
            case DEFENDANT_CLAIM_PACK_WELSH -> "Claim pack (defendant, Welsh)";
            case DEFENCE_PACK -> "Defence pack";
            case DEFENCE_PACK_LEGAL_REP -> "Defence pack (legal representative)";
            case GEN_APP_PACK -> "General application pack";
            case HEARING_NOTICE_PACK -> "Hearing notice";
            case ORDER_PACK -> "Order";
        };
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
