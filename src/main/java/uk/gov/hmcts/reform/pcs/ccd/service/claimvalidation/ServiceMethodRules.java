package uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation;

import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DocumentServiceDetails;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

import static uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation.FieldChecks.maxLength;
import static uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation.FieldChecks.requirePastDate;
import static uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation.FieldChecks.requirePresent;

/**
 * How a notice, or a document a Welsh landlord must give, was served: at least one way, and for each way ticked its
 * details (who it was left with, the email address, how it was sent) and a date before today.
 */
public final class ServiceMethodRules {

    /**
     * The answers that go with one way of serving: the details field ({@code null} when the way has none) and the
     * date field.
     */
    public record MethodAnswers(String detailsField, String details, String dateField, LocalDate date) {
    }

    private ServiceMethodRules() {
    }

    public static List<FieldProblem> check(Collection<NoticeServiceMethod> methods, String methodsField,
                                           Function<NoticeServiceMethod, MethodAnswers> answers,
                                           LocalDate today) {
        List<FieldProblem> problems = new ArrayList<>();
        if (methods == null || methods.isEmpty() || methods.stream().anyMatch(Objects::isNull)) {
            problems.add(FieldProblem.required(methodsField));
        }
        if (methods == null) {
            return problems;
        }
        Arrays.stream(NoticeServiceMethod.values()).filter(methods::contains).forEach(method -> {
            MethodAnswers given = answers.apply(method);
            if (given.detailsField() != null) {
                requirePresent(problems, given.detailsField(), given.details());
            }
            requirePastDate(problems, given.dateField(), given.date(), today);
        });
        return problems;
    }

    public static List<FieldProblem> check(NoticeServedDetails notice, LocalDate today) {
        return check(notice == null ? null : notice.getServiceMethods(), "serviceMethods",
                     method -> noticeAnswers(notice, method), today);
    }

    public static List<FieldProblem> check(DocumentServiceDetails service, LocalDate today) {
        if (service == null || service.getMethods() == null || service.getMethods().isEmpty()
            || service.getMethods().stream().anyMatch(Objects::isNull)) {
            return List.of(FieldProblem.required("methods"));
        }
        List<FieldProblem> problems = new ArrayList<>();
        maxLength(problems, "handedToName", service.getHandedToName(), ClaimFieldLimits.SHORT_TEXT);
        maxLength(problems, "emailedTo", service.getEmailedTo(), ClaimFieldLimits.EMAIL);
        maxLength(problems, "otherElectronicDetails", service.getOtherElectronicDetails(), ClaimFieldLimits.SHORT_TEXT);
        maxLength(problems, "otherMethodDetails", service.getOtherMethodDetails(), ClaimFieldLimits.SHORT_TEXT);
        problems.addAll(check(service.getMethods(), "methods", method -> documentAnswers(service, method), today));
        return problems;
    }

    /**
     * The notice's free-text answers longer than they may be.
     */
    public static List<FieldProblem> noticeLengths(NoticeServedDetails notice) {
        List<FieldProblem> problems = new ArrayList<>();
        maxLength(problems, "personName", notice.getPersonName(), ClaimFieldLimits.SHORT_TEXT);
        maxLength(problems, "emailAddress", notice.getEmailAddress(), ClaimFieldLimits.EMAIL);
        maxLength(problems, "otherElectronicExplanation", notice.getOtherElectronicExplanation(),
                  ClaimFieldLimits.SHORT_TEXT);
        maxLength(problems, "otherExplanation", notice.getOtherExplanation(), ClaimFieldLimits.SHORT_TEXT);
        maxLength(problems, "unableToUploadReason", notice.getUnableToUploadReason(), ClaimFieldLimits.MEDIUM_TEXT);
        return problems;
    }

    private static MethodAnswers noticeAnswers(NoticeServedDetails notice, NoticeServiceMethod method) {
        return switch (method) {
            case FIRST_CLASS_POST -> new MethodAnswers(null, null, "postedDate", notice.getPostedDate());
            case DELIVERED_PERMITTED_PLACE ->
                new MethodAnswers(null, null, "deliveredDate", notice.getDeliveredDate());
            case PERSONALLY_HANDED -> new MethodAnswers("personName", notice.getPersonName(), "handedOverDate",
                                                        notice.getHandedOverDate());
            case EMAIL -> new MethodAnswers("emailAddress", notice.getEmailAddress(), "emailSentDate",
                                            notice.getEmailSentDate());
            case OTHER_ELECTRONIC -> new MethodAnswers("otherElectronicExplanation",
                                                       notice.getOtherElectronicExplanation(),
                                                       "otherElectronicDate", notice.getOtherElectronicDate());
            case OTHER -> new MethodAnswers("otherExplanation", notice.getOtherExplanation(), "otherDate",
                                            notice.getOtherDate());
        };
    }

    private static MethodAnswers documentAnswers(DocumentServiceDetails service, NoticeServiceMethod method) {
        return switch (method) {
            case FIRST_CLASS_POST -> new MethodAnswers(null, null, "postedDate", service.getPostedDate());
            case DELIVERED_PERMITTED_PLACE ->
                new MethodAnswers(null, null, "deliveredDate", service.getDeliveredDate());
            case PERSONALLY_HANDED -> new MethodAnswers("handedToName", service.getHandedToName(), "handedDate",
                                                        service.getHandedDate());
            case EMAIL -> new MethodAnswers("emailedTo", service.getEmailedTo(), "emailedDate",
                                            service.getEmailedDate());
            case OTHER_ELECTRONIC -> new MethodAnswers("otherElectronicDetails", service.getOtherElectronicDetails(),
                                                       "otherElectronicDate", service.getOtherElectronicDate());
            case OTHER -> new MethodAnswers("otherMethodDetails", service.getOtherMethodDetails(), "otherMethodDate",
                                            service.getOtherMethodDate());
        };
    }
}
