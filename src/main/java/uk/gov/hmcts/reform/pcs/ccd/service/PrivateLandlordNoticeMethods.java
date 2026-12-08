package uk.gov.hmcts.reform.pcs.ccd.service;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Reads and clears the date and details of each method a private landlord's notice was served by.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PrivateLandlordNoticeMethods {

    public static final String NOTICE_NOT_SERVED_REASON_LABEL = "Why haven’t you served notice?";

    public static List<NoticeServiceMethod> tickedMethods(NoticeServedDetails details) {
        Set<NoticeServiceMethod> methods = details != null ? details.getServiceMethods() : null;
        if (methods == null) {
            return List.of();
        }
        return Arrays.stream(NoticeServiceMethod.values())
            .filter(methods::contains)
            .toList();
    }

    /**
     * The method with the earliest date, which is the date the notice was served; the first ticked method
     * when none has a date.
     */
    public static Optional<NoticeServiceMethod> earliestMethod(NoticeServedDetails details) {
        List<NoticeServiceMethod> methods = tickedMethods(details);
        return methods.stream()
            .filter(method -> dateFor(details, method) != null)
            .min(Comparator.comparing(method -> dateFor(details, method)))
            .or(() -> methods.stream().findFirst());
    }

    public static LocalDate dateFor(NoticeServedDetails details, NoticeServiceMethod method) {
        return switch (method) {
            case FIRST_CLASS_POST -> details.getPostedDate();
            case DELIVERED_PERMITTED_PLACE -> details.getDeliveredDate();
            case PERSONALLY_HANDED -> details.getHandedOverDate();
            case EMAIL -> details.getEmailSentDate();
            case OTHER_ELECTRONIC -> details.getOtherElectronicDate();
            case OTHER -> details.getOtherDate();
        };
    }

    public static String detailsFor(NoticeServedDetails details, NoticeServiceMethod method) {
        return switch (method) {
            case FIRST_CLASS_POST, DELIVERED_PERMITTED_PLACE -> null;
            case PERSONALLY_HANDED -> details.getPersonName();
            case EMAIL -> details.getEmailAddress();
            case OTHER_ELECTRONIC -> details.getOtherElectronicExplanation();
            case OTHER -> details.getOtherExplanation();
        };
    }

    public static void setFor(NoticeServedDetails details, NoticeServiceMethod method, LocalDate date,
                              String methodDetails) {
        switch (method) {
            case FIRST_CLASS_POST -> details.setPostedDate(date);
            case DELIVERED_PERMITTED_PLACE -> details.setDeliveredDate(date);
            case PERSONALLY_HANDED -> {
                details.setHandedOverDate(date);
                details.setPersonName(methodDetails);
            }
            case EMAIL -> {
                details.setEmailSentDate(date);
                details.setEmailAddress(methodDetails);
            }
            case OTHER_ELECTRONIC -> {
                details.setOtherElectronicDate(date);
                details.setOtherElectronicExplanation(methodDetails);
            }
            case OTHER -> {
                details.setOtherDate(date);
                details.setOtherExplanation(methodDetails);
            }
        }
    }

    public static void clearUntickedMethods(NoticeServedDetails details) {
        List<NoticeServiceMethod> ticked = tickedMethods(details);
        Arrays.stream(NoticeServiceMethod.values())
            .filter(method -> !ticked.contains(method))
            .forEach(method -> setFor(details, method, null, null));
    }

    public static boolean hasTickedMethods(NoticeServedDetails details) {
        return details != null && details.getServiceMethods() != null
            && details.getServiceMethods().stream().anyMatch(Objects::nonNull);
    }
}
