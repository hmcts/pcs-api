package uk.gov.hmcts.reform.pcs.ccd.view;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeOfPossessionEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeServiceMethodEntity;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static uk.gov.hmcts.reform.pcs.config.ClockConfiguration.UK_ZONE_ID;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class CaseDetailsTabUtil {

    public static final String NO_ANSWER = " ";
    public static final DateTimeFormatter DATE_FORMATTER =
            DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK);
    public static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("d MMMM yyyy, h:mm:ssa", Locale.UK);

    public static Optional<ClaimEntity> mainClaim(PcsCaseEntity pcsCaseEntity) {
        if (pcsCaseEntity == null || pcsCaseEntity.getClaims() == null) {
            return Optional.empty();
        }
        return pcsCaseEntity.getClaims().stream().findFirst();
    }

    public static List<NoticeServiceMethodEntity> serviceMethods(NoticeOfPossessionEntity notice) {
        if (notice.getServiceMethods() == null) {
            return List.of();
        }
        return notice.getServiceMethods().stream()
            .filter(method -> method.getMethod() != null)
            .toList();
    }

    public static String formatSubmittedDate(LocalDateTime dateSubmitted) {
        if (dateSubmitted == null) {
            return null;
        }

        LocalDateTime ukDateSubmitted = dateSubmitted
                .atZone(ZoneId.systemDefault())
                .withZoneSameInstant(UK_ZONE_ID)
                .toLocalDateTime();

        return formatDateTime(ukDateSubmitted);
    }

    public static String formatDateTime(LocalDateTime localDateTime) {
        return localDateTime.format(DATE_TIME_FORMATTER).replace("am", "AM").replace("pm", "PM");
    }
}
