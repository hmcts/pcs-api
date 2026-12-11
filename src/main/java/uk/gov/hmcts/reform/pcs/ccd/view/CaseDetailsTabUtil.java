package uk.gov.hmcts.reform.pcs.ccd.view;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;

import static uk.gov.hmcts.reform.pcs.config.ClockConfiguration.UK_ZONE_ID;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class CaseDetailsTabUtil {

    public static final String NO_ANSWER = " ";
    public static final DateTimeFormatter DATE_FORMATTER =
            DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK);
    public static final DateTimeFormatter SUMMARY_DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    public static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("d MMMM yyyy, h:mm:ssa", Locale.UK);

    public static Optional<ClaimEntity> mainClaim(PcsCaseEntity pcsCaseEntity) {
        if (pcsCaseEntity == null || pcsCaseEntity.getClaims() == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(pcsCaseEntity.getMainClaim());
    }

    /**
     * Marks the case data as a private landlord claim when the main claim is one, as the case view does. A payload
     * for a defendant role does not carry the flag.
     */
    public static void markPrivateLandlordClaim(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        if (mainClaim(pcsCaseEntity).filter(ClaimEntity::isPrivateLandlordClaim).isPresent()) {
            pcsCase.setClaimantTypePrivateLandlord(YesOrNo.YES);
        }
    }

    /**
     * Whether this is a private landlord claim: the main claim when there is one, else the case data of a draft.
     */
    public static boolean isPrivateLandlord(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        return mainClaim(pcsCaseEntity)
            .map(ClaimEntity::isPrivateLandlordClaim)
            .orElseGet(pcsCase::isPrivateLandlordCase);
    }

    public static String formatSummaryDate(LocalDate date) {
        return date == null ? null : date.format(SUMMARY_DATE_FORMATTER);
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
