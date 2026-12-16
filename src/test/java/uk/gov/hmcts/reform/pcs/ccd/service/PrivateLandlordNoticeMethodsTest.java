package uk.gov.hmcts.reform.pcs.ccd.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;

import java.time.LocalDate;
import java.util.EnumSet;

import static org.assertj.core.api.Assertions.assertThat;

class PrivateLandlordNoticeMethodsTest {

    private static final LocalDate DATE = LocalDate.of(2026, 8, 1);

    @ParameterizedTest
    @EnumSource(NoticeServiceMethod.class)
    void shouldSetTheDateAndDetailsOfTheMethodOnly(NoticeServiceMethod method) {
        NoticeServedDetails details = new NoticeServedDetails();

        PrivateLandlordNoticeMethods.setFor(details, method, DATE, "details");

        assertThat(PrivateLandlordNoticeMethods.dateFor(details, method)).isEqualTo(DATE);
        for (NoticeServiceMethod other : NoticeServiceMethod.values()) {
            if (other != method) {
                assertThat(PrivateLandlordNoticeMethods.dateFor(details, other)).isNull();
                assertThat(PrivateLandlordNoticeMethods.detailsFor(details, other)).isNull();
            }
        }
        boolean hasDetails = method != NoticeServiceMethod.FIRST_CLASS_POST
            && method != NoticeServiceMethod.DELIVERED_PERMITTED_PLACE;
        assertThat(PrivateLandlordNoticeMethods.detailsFor(details, method))
            .isEqualTo(hasDetails ? "details" : null);
    }

    @ParameterizedTest
    @EnumSource(NoticeServiceMethod.class)
    void shouldSetOnlyTheDetailsWhenSettingDetails(NoticeServiceMethod method) {
        NoticeServedDetails details = new NoticeServedDetails();

        PrivateLandlordNoticeMethods.setDetailsFor(details, method, "details");

        for (NoticeServiceMethod each : NoticeServiceMethod.values()) {
            assertThat(PrivateLandlordNoticeMethods.dateFor(details, each)).isNull();
        }
        boolean hasDetails = method != NoticeServiceMethod.FIRST_CLASS_POST
            && method != NoticeServiceMethod.DELIVERED_PERMITTED_PLACE;
        assertThat(PrivateLandlordNoticeMethods.detailsFor(details, method))
            .isEqualTo(hasDetails ? "details" : null);
    }

    @Test
    void shouldClearTheDatesAndDetailsOfMethodsThatAreNotTicked() {
        NoticeServedDetails details = NoticeServedDetails.builder()
            .serviceMethods(EnumSet.of(NoticeServiceMethod.EMAIL))
            .build();
        PrivateLandlordNoticeMethods.setFor(details, NoticeServiceMethod.EMAIL, DATE, "tom@example.com");
        PrivateLandlordNoticeMethods.setFor(details, NoticeServiceMethod.PERSONALLY_HANDED, DATE, "J Smith");
        PrivateLandlordNoticeMethods.setFor(details, NoticeServiceMethod.FIRST_CLASS_POST, DATE, null);

        PrivateLandlordNoticeMethods.clearUntickedMethods(details);

        assertThat(details.getEmailSentDate()).isEqualTo(DATE);
        assertThat(details.getEmailAddress()).isEqualTo("tom@example.com");
        assertThat(details.getHandedOverDate()).isNull();
        assertThat(details.getPersonName()).isNull();
        assertThat(details.getPostedDate()).isNull();
    }
}
