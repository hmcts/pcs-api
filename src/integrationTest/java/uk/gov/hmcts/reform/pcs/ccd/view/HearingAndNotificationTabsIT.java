package uk.gov.hmcts.reform.pcs.ccd.view;

import com.launchdarkly.sdk.server.integrations.TestData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.IssuedCases;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/** Who is given the Case hearings and Notifications tabs before and after case management release 2. */
@PcsCcdEventTest
class HearingAndNotificationTabsIT extends AbstractPostgresContainerIT {

    @Autowired
    private IssuedCases cases;
    @Autowired
    private CcdEventTestSupport<PCSCase, State> events;
    @Autowired
    private TestData flags;

    private CcdEventTestSupport.Actor selected;
    private CcdEventTestSupport.Actor other;
    private long reference;

    @BeforeEach
    void selectOneMemberOfStaff() {
        selected = events.registerActor("Selected", "Admin", "caseworker-pcs", "hearing-centre-admin");
        other = events.registerActor("Other", "Admin", "caseworker-pcs", "hearing-centre-admin");
        reference = cases.issue();
        cases.hearing(reference, LocalDateTime.of(2030, 1, 2, 10, 0), false);
        release2(false);
        flags.update(flags.flag(FeatureFlag.HEARING_AND_NOTIFICATION_TABS.key()).clearTargets().variationForAll(false)
            .variationForUser(selected.uid(), true));
    }

    @AfterEach
    void restoreFlags() {
        release2(true);
        flags.update(flags.flag(FeatureFlag.HEARING_AND_NOTIFICATION_TABS.key()).clearTargets()
            .variationForAll(false));
    }

    @Test
    void beforeRelease2OnlyTheSelectedUserIsGivenTheTabs() {
        assertTabs(selected, true);
        assertTabs(other, false);
    }

    @Test
    void seeingTheTabsDoesNotGiveTheSelectedUserRelease2() {
        assertThat(events.view(reference, selected).caseManagementR2Enabled()).isFalse();

        // Release 2's Manage hearing asks which hearing; today's takes the next one.
        assertThat(events.start(reference, "manageHearing").as(selected).startExpectingSuccess().caseData()
            .getHearingSelection()).isNull();
    }

    @Test
    void release2GivesTheTabsToStaffWhoWereNotSelected() {
        release2(true);

        assertTabs(other, true);
    }

    private void assertTabs(CcdEventTestSupport.Actor actor, boolean shown) {
        PCSCase view = events.view(reference, actor);
        assertThat(view.getFeatureFlags().getHearingAndNotificationTabsEnabled())
            .isEqualTo(VerticalYesNo.from(shown));
        if (shown) {
            assertThat(view.getHearingListMarkdown()).contains("Date recorded", "Scheduled");
            assertThat(view.getNotificationsMarkdown()).contains("No notifications recorded.");
        } else {
            assertThat(view.getHearingListMarkdown()).isNull();
            assertThat(view.getNotificationsMarkdown()).isNull();
        }
    }

    private void release2(boolean on) {
        flags.update(flags.flag(FeatureFlag.CASE_MANAGEMENT_R2.key()).variationForAll(on));
    }
}
