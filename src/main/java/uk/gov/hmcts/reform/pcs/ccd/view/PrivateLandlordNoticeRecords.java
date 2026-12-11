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
import java.util.List;
import java.util.Optional;

import static uk.gov.hmcts.reform.pcs.ccd.view.CaseDetailsTabUtil.mainClaim;

/**
 * The methods a private landlord's notice was served by, each with its date and details, and the primary method.
 * A submitted claim stores the primary on the notice, with a row for each method, because the case data carries only
 * the primary method for the defendant pages; an early citizen claim has the primary and no rows. A draft holds the
 * methods in the case data.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PrivateLandlordNoticeRecords {

    public record MethodRecord(NoticeServiceMethod method, LocalDate date, String details) {
    }

    public record Methods(List<MethodRecord> all, Optional<MethodRecord> primary) {
    }

    public static Methods of(NoticeServedDetails details, PcsCaseEntity pcsCaseEntity) {
        Optional<NoticeOfPossessionEntity> notice = mainClaim(pcsCaseEntity)
            .map(ClaimEntity::getNoticeOfPossession);
        List<MethodRecord> rows = notice
            .map(NoticeOfPossessionEntity::getServiceMethods)
            .map(methods -> methods.stream()
                .filter(row -> row.getMethod() != null)
                .map(PrivateLandlordNoticeRecords::toRecord)
                .toList())
            .orElse(List.of());
        Optional<MethodRecord> stored = notice.flatMap(PrivateLandlordNoticeRecords::storedPrimary);
        if (!rows.isEmpty()) {
            return new Methods(rows, stored);
        }
        if (stored.isPresent()) {
            return new Methods(List.of(stored.get()), stored);
        }

        List<MethodRecord> ticked = PrivateLandlordNoticeMethods.tickedMethods(details).stream()
            .map(method -> toRecord(details, method))
            .toList();
        return new Methods(ticked, PrivateLandlordNoticeMethods.earliestMethod(details)
            .map(method -> toRecord(details, method)));
    }

    private static Optional<MethodRecord> storedPrimary(NoticeOfPossessionEntity notice) {
        return Optional.ofNullable(notice.getServingMethod())
            .map(method -> new MethodRecord(method, storedDate(notice), notice.getNoticeDetails()));
    }

    /**
     * The date the notice was served, from the notice date or, for a notice that stored only a date and time, that.
     */
    public static LocalDate storedDate(NoticeOfPossessionEntity notice) {
        if (notice.getNoticeDate() != null || notice.getNoticeDateTime() == null) {
            return notice.getNoticeDate();
        }
        return notice.getNoticeDateTime().toLocalDate();
    }

    private static MethodRecord toRecord(NoticeServedDetails details, NoticeServiceMethod method) {
        return new MethodRecord(method, PrivateLandlordNoticeMethods.dateFor(details, method),
                                PrivateLandlordNoticeMethods.detailsFor(details, method));
    }

    private static MethodRecord toRecord(NoticeServiceMethodEntity row) {
        return new MethodRecord(row.getMethod(), row.getServedDate(), row.getDetails());
    }
}
