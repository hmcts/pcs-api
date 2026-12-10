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
 * A submitted claim holds them as notice rows with the primary stored on the notice, because the case data carries
 * only the primary method for the defendant pages; a draft holds them in the case data.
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
        if (!rows.isEmpty()) {
            return new Methods(rows, notice.map(PrivateLandlordNoticeRecords::storedPrimary));
        }

        List<MethodRecord> ticked = PrivateLandlordNoticeMethods.tickedMethods(details).stream()
            .map(method -> toRecord(details, method))
            .toList();
        return new Methods(ticked, PrivateLandlordNoticeMethods.earliestMethod(details)
            .map(method -> toRecord(details, method)));
    }

    private static MethodRecord storedPrimary(NoticeOfPossessionEntity notice) {
        return notice.getServingMethod() == null ? null
            : new MethodRecord(notice.getServingMethod(), notice.getNoticeDate(), notice.getNoticeDetails());
    }

    private static MethodRecord toRecord(NoticeServedDetails details, NoticeServiceMethod method) {
        return new MethodRecord(method, PrivateLandlordNoticeMethods.dateFor(details, method),
                                PrivateLandlordNoticeMethods.detailsFor(details, method));
    }

    private static MethodRecord toRecord(NoticeServiceMethodEntity row) {
        return new MethodRecord(row.getMethod(), row.getServedDate(), row.getDetails());
    }
}
