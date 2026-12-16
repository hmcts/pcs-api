package uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DocumentServiceDetails;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ServiceMethodRulesTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 15);

    @Test
    void shouldNeedAtLeastOneWay() {
        assertThat(ServiceMethodRules.check((NoticeServedDetails) null, TODAY))
            .containsExactly(FieldProblem.required("serviceMethods"));
        assertThat(ServiceMethodRules.check(NoticeServedDetails.builder().serviceMethods(Set.of()).build(), TODAY))
            .containsExactly(FieldProblem.required("serviceMethods"));
    }

    @Test
    void shouldNeedTheDetailsAndADateBeforeTodayForEachWayTicked() {
        NoticeServedDetails notice = NoticeServedDetails.builder()
            .serviceMethods(EnumSet.allOf(NoticeServiceMethod.class))
            .postedDate(TODAY.minusDays(1))
            .deliveredDate(TODAY)
            .personName(" ")
            .emailAddress("tenant@example.com").emailSentDate(TODAY.plusDays(1))
            .otherElectronicExplanation("Text message").otherElectronicDate(TODAY.minusDays(2))
            .otherDate(TODAY.minusDays(3))
            .build();

        assertThat(ServiceMethodRules.check(notice, TODAY)).containsExactly(
            FieldProblem.notInPast("deliveredDate"),
            FieldProblem.required("personName"), FieldProblem.required("handedOverDate"),
            FieldProblem.notInPast("emailSentDate"),
            FieldProblem.required("otherExplanation"));
    }

    @Test
    void shouldCheckTheTickedWaysWhenTheAnswerAlsoHoldsAnEmptyOne() {
        NoticeServedDetails notice = NoticeServedDetails.builder()
            .serviceMethods(new HashSet<>(Arrays.asList(null, NoticeServiceMethod.FIRST_CLASS_POST)))
            .build();

        assertThat(ServiceMethodRules.check(notice, TODAY))
            .containsExactly(FieldProblem.required("serviceMethods"), FieldProblem.required("postedDate"));
    }

    @Test
    void shouldRefuseNoticeAnswersLongerThanTheirLimits() {
        NoticeServedDetails notice = NoticeServedDetails.builder()
            .personName("x".repeat(251))
            .emailAddress("x".repeat(254))
            .otherElectronicExplanation("x".repeat(251))
            .otherExplanation("x".repeat(250))
            .unableToUploadReason("x".repeat(501))
            .build();

        assertThat(ServiceMethodRules.noticeLengths(notice)).containsExactly(
            FieldProblem.tooLong("personName"), FieldProblem.tooLong("otherElectronicExplanation"),
            FieldProblem.tooLong("unableToUploadReason"));

        notice.setEmailAddress("x".repeat(255));
        assertThat(ServiceMethodRules.noticeLengths(notice)).contains(FieldProblem.tooLong("emailAddress"));
    }

    @Test
    void shouldCheckADocumentsServiceAsANoticesAndStopWithoutAWay() {
        assertThat(ServiceMethodRules.check((DocumentServiceDetails) null, TODAY))
            .containsExactly(FieldProblem.required("methods"));
        assertThat(ServiceMethodRules.check(DocumentServiceDetails.builder()
                                                .methods(new HashSet<>(Arrays.asList((NoticeServiceMethod) null)))
                                                .build(), TODAY))
            .containsExactly(FieldProblem.required("methods"));

        DocumentServiceDetails service = DocumentServiceDetails.builder()
            .methods(EnumSet.of(NoticeServiceMethod.PERSONALLY_HANDED, NoticeServiceMethod.OTHER))
            .handedToName("x".repeat(251)).handedDate(TODAY)
            .otherMethodDetails("Courier")
            .build();
        assertThat(ServiceMethodRules.check(service, TODAY)).containsExactly(
            FieldProblem.tooLong("handedToName"), FieldProblem.notInPast("handedDate"),
            FieldProblem.required("otherMethodDate"));
    }
}
