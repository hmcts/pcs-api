package uk.gov.hmcts.reform.pcs.ccd.view;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeOfPossessionEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeServiceMethodEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.PrivateLandlordNoticeMethods;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import static uk.gov.hmcts.reform.pcs.ccd.view.CaseDetailsTabUtil.mainClaim;

/**
 * The methods a private landlord's notice was served by, each with its date and details. A submitted claim holds
 * them as notice rows, because the case data carries only the primary method for the defendant pages; a draft
 * holds them in the case data.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PrivateLandlordNoticeRecords {

    public record MethodRecord(NoticeServiceMethod method, LocalDate date, String details) {
    }

    public static List<MethodRecord> methods(NoticeServedDetails details, PcsCaseEntity pcsCaseEntity) {
        List<MethodRecord> rows = mainClaim(pcsCaseEntity)
            .map(ClaimEntity::getNoticeOfPossession)
            .map(NoticeOfPossessionEntity::getServiceMethods)
            .map(methods -> methods.stream()
                .filter(row -> row.getMethod() != null)
                .map(PrivateLandlordNoticeRecords::toRecord)
                .toList())
            .orElse(List.of());
        if (!rows.isEmpty()) {
            return rows;
        }
        return PrivateLandlordNoticeMethods.tickedMethods(details).stream()
            .map(method -> new MethodRecord(method, PrivateLandlordNoticeMethods.dateFor(details, method),
                                            PrivateLandlordNoticeMethods.detailsFor(details, method)))
            .toList();
    }

    /**
     * The method with the earliest date, which is the date the notice was served; the first method when none has a
     * date.
     */
    public static Optional<MethodRecord> primary(List<MethodRecord> methods) {
        return methods.stream()
            .filter(method -> method.date() != null)
            .min(Comparator.comparing(MethodRecord::date))
            .or(() -> methods.stream().findFirst());
    }

    private static MethodRecord toRecord(NoticeServiceMethodEntity row) {
        return new MethodRecord(row.getMethod(), row.getServedDate(), row.getDetails());
    }
}
