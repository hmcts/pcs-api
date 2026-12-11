package uk.gov.hmcts.reform.pcs.ccd.entity;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeOfPossessionEntity;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class NoticeOfPossessionEntityTest {

    @Test
    void shouldServeOnTheNoticeDateWhenThereIsOne() {
        NoticeOfPossessionEntity notice = NoticeOfPossessionEntity.builder()
            .noticeDate(LocalDate.of(2026, 8, 1))
            .noticeDateTime(LocalDateTime.of(2026, 8, 3, 10, 30))
            .build();

        assertThat(notice.getServedDate()).isEqualTo(LocalDate.of(2026, 8, 1));
    }

    @Test
    void shouldServeOnTheDayOfTheNoticeDateTimeWhenThereIsNoNoticeDate() {
        NoticeOfPossessionEntity notice = NoticeOfPossessionEntity.builder()
            .noticeDateTime(LocalDateTime.of(2026, 8, 3, 23, 30))
            .build();

        assertThat(notice.getServedDate()).isEqualTo(LocalDate.of(2026, 8, 3));
    }

    @Test
    void shouldHaveNoServedDateWhenNeitherWasRecorded() {
        assertThat(NoticeOfPossessionEntity.builder().build().getServedDate()).isNull();
    }
}
