package uk.gov.hmcts.reform.pcs.ccd.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation.ClaimFieldLimits;
import uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation.FieldChecks;
import uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation.FieldProblem;
import uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation.ServiceMethodRules;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
public class NoticeDetailsService {

    private static final String FUTURE_DATETIME_ERROR = "The date and time cannot be today or in the future";
    private static final String FUTURE_DATE_ERROR = "The date cannot be today or in the future";
    private static final String NOTICE_OTHER_ELECTRONIC_METHOD_EXPLANATION_LABEL =
            "Give details of how the notice was served";
    private static final String NOTICE_UNABLE_TO_UPLOAD_DOCUMENT_TXT =
            "Why can you not upload a copy of the notice you served?";
    private static final String NOTICE_OTHER_EXPLANATION_LABEL = "Other";
    private static final String NAME_OF_PERSON_DOCUMENT_LEFT_WITH_LABEL = "Name of person the document was left with";
    private static final String EMAIL_ADDRESS_LABEL = "What email address was the document sent to?";
    private static final String SELECT_SERVICE_METHOD_ERROR = "Select how you served the notice";
    private static final String DETAILS_OF_SERVICE_REQUIRED_ERROR = "Enter how the notice was served";
    private static final Map<NoticeServiceMethod, String> PRIVATE_LANDLORD_DETAILS_REQUIRED_ERRORS = Map.of(
            NoticeServiceMethod.PERSONALLY_HANDED, "Enter the name of the person the document was left with",
            NoticeServiceMethod.EMAIL, "Enter the email address the document was sent to",
            NoticeServiceMethod.OTHER_ELECTRONIC, DETAILS_OF_SERVICE_REQUIRED_ERROR,
            NoticeServiceMethod.OTHER, DETAILS_OF_SERVICE_REQUIRED_ERROR
    );
    private static final Map<NoticeServiceMethod, String> PRIVATE_LANDLORD_DATE_REQUIRED_ERRORS = Map.of(
            NoticeServiceMethod.FIRST_CLASS_POST, "Enter the date the document was posted",
            NoticeServiceMethod.DELIVERED_PERMITTED_PLACE, "Enter the date the document was delivered",
            NoticeServiceMethod.PERSONALLY_HANDED, "Enter the date the document was handed over",
            NoticeServiceMethod.EMAIL, "Enter the date the document was emailed",
            NoticeServiceMethod.OTHER_ELECTRONIC, "Enter the date the message was sent",
            NoticeServiceMethod.OTHER, "Enter the date the document was served"
    );

    private static final Map<NoticeServiceMethod, String> PRIVATE_LANDLORD_DATE_FUTURE_ERRORS = Map.of(
            NoticeServiceMethod.FIRST_CLASS_POST, "The date the notice was posted cannot be today or in the future",
            NoticeServiceMethod.DELIVERED_PERMITTED_PLACE,
                "The date the notice was delivered cannot be today or in the future",
            NoticeServiceMethod.PERSONALLY_HANDED,
                "The date the notice was handed over cannot be today or in the future",
            NoticeServiceMethod.EMAIL, "The date the notice was emailed cannot be today or in the future",
            NoticeServiceMethod.OTHER_ELECTRONIC,
                "The date the notice was sent cannot be today or in the future",
            NoticeServiceMethod.OTHER, "The date the notice was served cannot be today or in the future"
    );

    private static final String SERVICE_METHODS_FIELD = "serviceMethods";
    private static final Set<String> DATE_FIELDS = Set.of("postedDate", "deliveredDate", "handedOverDate",
                                                          "emailSentDate", "otherElectronicDate", "otherDate");
    private static final Map<String, NoticeServiceMethod> METHOD_OF_FIELD = Map.ofEntries(
            Map.entry("postedDate", NoticeServiceMethod.FIRST_CLASS_POST),
            Map.entry("deliveredDate", NoticeServiceMethod.DELIVERED_PERMITTED_PLACE),
            Map.entry("handedOverDate", NoticeServiceMethod.PERSONALLY_HANDED),
            Map.entry("personName", NoticeServiceMethod.PERSONALLY_HANDED),
            Map.entry("emailSentDate", NoticeServiceMethod.EMAIL),
            Map.entry("emailAddress", NoticeServiceMethod.EMAIL),
            Map.entry("otherElectronicDate", NoticeServiceMethod.OTHER_ELECTRONIC),
            Map.entry("otherElectronicExplanation", NoticeServiceMethod.OTHER_ELECTRONIC),
            Map.entry("otherDate", NoticeServiceMethod.OTHER),
            Map.entry("otherExplanation", NoticeServiceMethod.OTHER)
    );

    private final TextAreaValidationService textAreaValidationService;
    private final Clock ukClock;

    public NoticeDetailsService(TextAreaValidationService textAreaValidationService,
                                @Qualifier("ukClock") Clock ukClock) {
        this.textAreaValidationService = textAreaValidationService;
        this.ukClock = ukClock;
    }

    public List<String> validateNoticeDetails(PCSCase caseData) {
        List<String> errors = new ArrayList<>();

        NoticeServedDetails noticeServedDetails = caseData.getNoticeServedDetails();
        NoticeServiceMethod noticeServiceMethod = caseData.getNoticeServedDetails().getServiceMethod();

        switch (noticeServiceMethod) {
            case FIRST_CLASS_POST:
                validateDateField(noticeServedDetails.getPostedDate(), errors);
                break;
            case DELIVERED_PERMITTED_PLACE:
                validateDateField(noticeServedDetails.getDeliveredDate(), errors);
                break;
            case PERSONALLY_HANDED:
                validateDateTimeField(noticeServedDetails.getHandedOverDateTime(), errors);
                break;
            case EMAIL:
                validateEmail(noticeServedDetails, errors);
                break;
            case OTHER_ELECTRONIC:
                validateDateTimeField(noticeServedDetails.getOtherElectronicDateTime(), errors);
                break;
            case OTHER:
                validateOther(noticeServedDetails, errors);
                break;
        }

        errors.addAll(textAreaValidationService.validateMultipleTextAreas(
                TextAreaValidationService.FieldValidation.of(
                        noticeServedDetails.getOtherExplanation(),
                        NOTICE_OTHER_EXPLANATION_LABEL,
                        TextAreaValidationService.SHORT_TEXT_LIMIT
                ),
                TextAreaValidationService.FieldValidation.of(
                        noticeServedDetails.getPersonName(),
                        NAME_OF_PERSON_DOCUMENT_LEFT_WITH_LABEL,
                        TextAreaValidationService.EXTRA_SHORT_TEXT_LIMIT
                ),
                TextAreaValidationService.FieldValidation.of(
                        noticeServedDetails.getEmailAddress(),
                        EMAIL_ADDRESS_LABEL,
                        TextAreaValidationService.EXTRA_SHORT_TEXT_LIMIT
                ),
                TextAreaValidationService.FieldValidation.of(
                        noticeServedDetails.getOtherElectronicExplanation(),
                        NOTICE_OTHER_ELECTRONIC_METHOD_EXPLANATION_LABEL,
                        TextAreaValidationService.SHORT_TEXT_LIMIT
                ),
                TextAreaValidationService.FieldValidation.of(
                        noticeServedDetails.getUnableToUploadReason(),
                        NOTICE_UNABLE_TO_UPLOAD_DOCUMENT_TXT,
                        TextAreaValidationService.MEDIUM_TEXT_LIMIT
                )
        ));

        return errors;
    }

    /**
     * A private landlord ticks every method the notice was served by, and gives a date for each.
     */
    public List<String> validatePrivateLandlordNoticeDetails(NoticeServedDetails noticeServedDetails) {
        List<String> errors = new ArrayList<>();

        if (noticeServedDetails == null) {
            errors.add(SELECT_SERVICE_METHOD_ERROR);
            return errors;
        }

        for (FieldProblem problem : ServiceMethodRules.check(noticeServedDetails, LocalDate.now(ukClock))) {
            if (problem.field().equals(SERVICE_METHODS_FIELD)) {
                errors.add(SELECT_SERVICE_METHOD_ERROR);
                continue;
            }
            NoticeServiceMethod method = METHOD_OF_FIELD.get(problem.field());
            if (DATE_FIELDS.contains(problem.field())) {
                errors.add(problem.kind() == FieldProblem.Kind.NOT_IN_PAST
                               ? PRIVATE_LANDLORD_DATE_FUTURE_ERRORS.get(method)
                               : PRIVATE_LANDLORD_DATE_REQUIRED_ERRORS.get(method));
            } else {
                errors.add(PRIVATE_LANDLORD_DETAILS_REQUIRED_ERRORS.get(method));
            }
        }

        errors.addAll(textAreaValidationService.validateMultipleTextAreas(
                TextAreaValidationService.FieldValidation.of(
                        noticeServedDetails.getPersonName(),
                        NAME_OF_PERSON_DOCUMENT_LEFT_WITH_LABEL,
                        TextAreaValidationService.SHORT_TEXT_LIMIT
                ),
                TextAreaValidationService.FieldValidation.of(
                        noticeServedDetails.getEmailAddress(),
                        EMAIL_ADDRESS_LABEL,
                        ClaimFieldLimits.LEGAL_REP_NOTICE_EMAIL
                ),
                TextAreaValidationService.FieldValidation.of(
                        noticeServedDetails.getOtherElectronicExplanation(),
                        NOTICE_OTHER_ELECTRONIC_METHOD_EXPLANATION_LABEL,
                        TextAreaValidationService.SHORT_TEXT_LIMIT
                ),
                TextAreaValidationService.FieldValidation.of(
                        noticeServedDetails.getOtherExplanation(),
                        NOTICE_OTHER_EXPLANATION_LABEL,
                        TextAreaValidationService.SHORT_TEXT_LIMIT
                ),
                TextAreaValidationService.FieldValidation.of(
                        noticeServedDetails.getUnableToUploadReason(),
                        NOTICE_UNABLE_TO_UPLOAD_DOCUMENT_TXT,
                        TextAreaValidationService.MEDIUM_TEXT_LIMIT
                )
        ));

        return errors;
    }

    private void validateDateField(LocalDate dateValue, List<String> errors) {
        if (dateValue != null && isTodayOrFutureDate(dateValue)) {
            errors.add(FUTURE_DATE_ERROR);
        }
    }

    private void validateDateTimeField(LocalDateTime dateTimeValue, List<String> errors) {
        if (dateTimeValue != null && isTodayOrFutureDateTime(dateTimeValue)) {
            errors.add(FUTURE_DATETIME_ERROR);
        }
    }

    private void validateEmail(NoticeServedDetails noticeServed, List<String> errors) {
        validateDateTimeField(noticeServed.getEmailSentDateTime(), errors);
    }

    private void validateOther(NoticeServedDetails noticeServed, List<String> errors) {
        validateDateTimeField(noticeServed.getOtherDateTime(), errors);
    }

    private boolean isTodayOrFutureDate(LocalDate date) {
        return FieldChecks.isTodayOrLater(date, LocalDate.now(ukClock));
    }

    private boolean isTodayOrFutureDateTime(LocalDateTime dateTime) {
        LocalDateTime now = LocalDateTime.now(ukClock);
        return dateTime.toLocalDate().isEqual(now.toLocalDate()) || dateTime.isAfter(now);
    }
}
