package uk.gov.hmcts.reform.pcs.ccd.event.hearing;

import com.launchdarkly.sdk.server.integrations.TestData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport;
import uk.gov.hmcts.reform.pcs.camunda.CamundaService;
import uk.gov.hmcts.reform.pcs.camunda.TaskType;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseStateOption;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.Hearing;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingNoticeWording;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingType;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.ManageHearingOption;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.IssuedCases;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static uk.gov.hmcts.reform.pcs.ccd.domain.State.BREATHING_SPACE;
import static uk.gov.hmcts.reform.pcs.ccd.domain.State.CASE_ISSUED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.State.CASE_PROGRESSION;
import static uk.gov.hmcts.reform.pcs.ccd.domain.State.CASE_STAYED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.State.HEARING_READINESS;
import static uk.gov.hmcts.reform.pcs.ccd.domain.State.JUDICIAL_REFERRAL;

@PcsCcdEventTest
class ManageHearingReadinessIT extends AbstractPostgresContainerIT {

    @Autowired
    private CcdEventTestSupport<PCSCase, State> events;
    @Autowired
    private IssuedCases cases;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private CamundaService camundaService;
    @Autowired
    private TestData flags;

    private CcdEventTestSupport.Actor staff;

    @BeforeEach
    void registerStaff() {
        clearInvocations(camundaService);
        staff = events.registerActor("Hearing", "Administrator", "caseworker-pcs");
    }

    @AfterEach
    void restoreRelease2() {
        flags.update(flags.flag(FeatureFlag.CASE_MANAGEMENT_R2.key()).variationForAll(true));
        flags.update(flags.flag(FeatureFlag.MANAGE_HEARING_R2.key()).clearTargets().variationForAll(false));
    }

    @Test
    void withRelease2OffOnlyStaffChosenForTheUpdatedManageHearingGetIt() {
        flags.update(flags.flag(FeatureFlag.CASE_MANAGEMENT_R2.key()).variationForAll(false));
        flags.update(flags.flag(FeatureFlag.MANAGE_HEARING_R2.key()).clearTargets().variationForAll(false)
            .variationForUser(staff.uid(), true));
        var other = events.registerActor("Other", "Administrator", "caseworker-pcs");
        long reference = cases.issue();
        cases.hearing(reference, LocalDateTime.of(2030, 1, 2, 10, 0), false);

        // The updated Manage hearing asks which hearing; today's takes the next one.
        assertThat(events.start(reference, "manageHearing").as(staff).startExpectingSuccess().caseData()
            .getHearingSelection().getListItems()).hasSize(1);
        assertThat(events.start(reference, "manageHearing").as(other).startExpectingSuccess().caseData()
            .getHearingSelection()).isNull();
        assertThat(events.view(reference, staff).caseManagementR2Enabled()).isFalse();

        assertThat(addHearing(reference, HearingType.POSSESSION).state()).isEqualTo(CASE_ISSUED);
        verify(camundaService, never()).cancelTask(reference, TaskType.NEW_CLAIM_CREATE_NEW_HEARING);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void withRelease2OffListingAHearingLeavesTheStateAndTheTaskAlone(boolean manageHearingEnabled) {
        flags.update(flags.flag(FeatureFlag.CASE_MANAGEMENT_R2.key()).variationForAll(false));
        flags.update(flags.flag(FeatureFlag.MANAGE_HEARING_R2.key()).clearTargets().variationForAll(false)
            .variationForUser(staff.uid(), manageHearingEnabled));
        long reference = cases.issue();

        var added = addHearing(reference, HearingType.POSSESSION);

        assertThat(added.state()).isEqualTo(CASE_ISSUED);
        assertThat(stateOf(reference)).isEqualTo(CASE_ISSUED);
        assertThat(historyStates(reference)).containsExactly("manageHearing=" + CASE_ISSUED);
        verify(camundaService, never()).cancelTask(reference, TaskType.NEW_CLAIM_CREATE_NEW_HEARING);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void withRelease2OffCancellingTheOnlyHearingLeavesTheCaseAtHearingReadiness(boolean manageHearingEnabled) {
        long reference = cases.issue();
        final int hearingId = cases.hearing(reference, LocalDateTime.of(2030, 1, 2, 10, 0), false);
        changeState(reference, HEARING_READINESS);
        flags.update(flags.flag(FeatureFlag.CASE_MANAGEMENT_R2.key()).variationForAll(false));
        flags.update(flags.flag(FeatureFlag.MANAGE_HEARING_R2.key()).clearTargets().variationForAll(false)
            .variationForUser(staff.uid(), manageHearingEnabled));

        var cancelled = cancelHearing(reference, hearingId);

        assertThat(cancelled.state()).isEqualTo(HEARING_READINESS);
        assertThat(stateOf(reference)).isEqualTo(HEARING_READINESS);
        assertThat(historyStates(reference)).containsExactly(
            "changeCaseState=" + HEARING_READINESS, "manageHearing=" + HEARING_READINESS);
    }

    @Test
    void listingAPossessionHearingOnAnIssuedCaseMovesItToHearingReadiness() {
        long reference = cases.issue();

        var added = addHearing(reference, HearingType.POSSESSION);

        assertThat(added.state()).isEqualTo(HEARING_READINESS);
        assertThat(stateOf(reference)).isEqualTo(HEARING_READINESS);
    }

    @Test
    void caseHistoryRecordsTheMoveAgainstTheHearingEventAndKeepsThePreviousState() {
        long reference = cases.issue();
        changeState(reference, JUDICIAL_REFERRAL);

        addHearing(reference, HearingType.POSSESSION);

        assertThat(historyStates(reference)).containsExactly(
            "changeCaseState=" + JUDICIAL_REFERRAL, "manageHearing=" + HEARING_READINESS);
    }

    @Test
    void listingAnAdjournedHearingOnACaseReferredToAJudgeMovesItToHearingReadiness() {
        long reference = cases.issue();
        changeState(reference, JUDICIAL_REFERRAL);

        var added = addHearing(reference, HearingType.ADJOURNED);

        assertThat(added.state()).isEqualTo(HEARING_READINESS);
    }

    @Test
    void movingToHearingReadinessClosesTheRequestToListAHearingOnce() {
        long reference = cases.issue();

        addHearing(reference, HearingType.POSSESSION);
        addHearing(reference, HearingType.ADJOURNED);

        verify(camundaService, times(1)).cancelTask(reference, TaskType.NEW_CLAIM_CREATE_NEW_HEARING);
    }

    @Test
    void hearingThatDoesNotMoveTheCaseLeavesTheRequestToListAHearingOpen() {
        long reference = cases.issue();

        addHearing(reference, HearingType.APPLICATION);

        verify(camundaService, never()).cancelTask(reference, TaskType.NEW_CLAIM_CREATE_NEW_HEARING);
    }

    @ParameterizedTest
    @EnumSource(value = HearingType.class, names = {"APPLICATION", "OTHER"})
    void hearingsThatAreNotForTheMainClaimLeaveTheCaseWhereItIs(HearingType type) {
        long reference = cases.issue();

        var added = addHearing(reference, type);

        assertThat(added.state()).isEqualTo(CASE_ISSUED);
    }

    @Test
    void listingAFurtherHearingKeepsACaseAtHearingReadiness() {
        long reference = cases.issue();
        addHearing(reference, HearingType.POSSESSION);

        var second = addHearing(reference, HearingType.ADJOURNED);

        assertThat(second.state()).isEqualTo(HEARING_READINESS);
        assertThat(historyStates(reference)).containsExactly(
            "manageHearing=" + HEARING_READINESS, "manageHearing=" + HEARING_READINESS);
    }

    @ParameterizedTest
    @EnumSource(value = State.class, names = {
        "CASE_PROGRESSION", "PREPARE_FOR_HEARING_CONDUCT_HEARING", "DECISION_OUTCOME", "ALL_FINAL_ORDERS_ISSUED"})
    void listingAMainClaimHearingMovesACaseOnFromALaterState(State state) {
        long reference = cases.issue();
        changeState(reference, state);

        var added = addHearing(reference, HearingType.POSSESSION);

        assertThat(added.state()).isEqualTo(HEARING_READINESS);
    }

    @Test
    void listingAHearingDuringBreathingSpaceLeavesTheCaseInBreathingSpace() {
        long reference = cases.issue();
        changeState(reference, BREATHING_SPACE);

        var added = addHearing(reference, HearingType.POSSESSION);

        assertThat(added.state()).isEqualTo(BREATHING_SPACE);
    }

    @Test
    void listingAHearingOnAStayedCaseLeavesItStayed() {
        long reference = cases.issue();
        int hearingId = cases.hearing(reference, LocalDateTime.of(2030, 1, 2, 10, 0), false);
        var form = cancelForm(reference, hearingId);
        changeState(reference, CASE_STAYED);
        form.setManageHearingOption(ManageHearingOption.ADD);
        form.setSelectedHearingId(null);

        assertThatThrownBy(() -> events.event(reference, "manageHearing", form).as(staff).submit())
            .hasMessageContaining("unavailable in state CASE_STAYED");

        assertThat(stateOf(reference)).isEqualTo(CASE_STAYED);
    }

    @Test
    void cancellingTheOnlyHearingMovesACaseAtHearingReadinessToCaseProgression() {
        long reference = cases.issue();
        int hearingId = cases.hearing(reference, LocalDateTime.of(2030, 1, 2, 10, 0), false);
        changeState(reference, HEARING_READINESS);

        var cancelled = cancelHearing(reference, hearingId);

        assertThat(cancelled.state()).isEqualTo(CASE_PROGRESSION);
        assertThat(historyStates(reference)).containsExactly(
            "changeCaseState=" + HEARING_READINESS, "manageHearing=" + CASE_PROGRESSION);
    }

    @Test
    void cancellingOneOfTwoMainClaimHearingsKeepsTheCaseAtHearingReadiness() {
        long reference = cases.issue();
        int first = cases.hearing(reference, LocalDateTime.of(2030, 1, 2, 10, 0), false);
        cases.hearing(reference, LocalDateTime.of(2030, 2, 2, 10, 0), false);
        changeState(reference, HEARING_READINESS);

        var cancelled = cancelHearing(reference, first);

        assertThat(cancelled.state()).isEqualTo(HEARING_READINESS);
    }

    @Test
    void anApplicationHearingLeftOnTheCaseDoesNotKeepItAtHearingReadiness() {
        long reference = cases.issue();
        int possession = cases.hearing(reference, LocalDateTime.of(2030, 1, 2, 10, 0), false);
        changeState(reference, HEARING_READINESS);
        addHearing(reference, HearingType.APPLICATION);

        var cancelled = cancelHearing(reference, possession);

        assertThat(cancelled.state()).isEqualTo(CASE_PROGRESSION);
    }

    @Test
    void cancellingAnApplicationHearingKeepsTheCaseAtHearingReadiness() {
        long reference = cases.issue();
        addHearing(reference, HearingType.POSSESSION);
        addHearing(reference, HearingType.APPLICATION);

        var cancelled = cancelHearing(reference, latestHearingId());

        assertThat(cancelled.state()).isEqualTo(HEARING_READINESS);
    }

    @ParameterizedTest
    @EnumSource(value = State.class, names = {"DECISION_OUTCOME", "JUDICIAL_REFERRAL", "CASE_ISSUED"})
    void cancellingTheOnlyHearingOutsideHearingReadinessLeavesTheStateAlone(State state) {
        long reference = cases.issue();
        int hearingId = cases.hearing(reference, LocalDateTime.of(2030, 1, 2, 10, 0), false);
        if (state != CASE_ISSUED) {
            changeState(reference, state);
        }

        var cancelled = cancelHearing(reference, hearingId);

        assertThat(cancelled.state()).isEqualTo(state);
    }

    @Test
    void editingAHearingLeavesTheStateAlone() {
        long reference = cases.issue();
        int hearingId = cases.hearing(reference, LocalDateTime.of(2030, 1, 2, 10, 0), false);

        var form = hearingForm(reference, HearingType.POSSESSION);
        form.setManageHearingOption(ManageHearingOption.EDIT);
        form.setSelectedHearingId(String.valueOf(hearingId));
        form.getHearing().setAmendmentReasonSelection(DynamicStringList.builder()
            .value(new DynamicStringListElement("adminerr", "Admin error")).build());
        var edited = events.event(reference, "manageHearing", form).as(staff).submitExpectingSuccess();

        assertThat(edited.state()).isEqualTo(CASE_ISSUED);
    }

    @Test
    void rejectedHearingSubmissionLeavesTheStateAndHistoryUnchanged() {
        long reference = cases.issue();
        var form = hearingForm(reference, HearingType.POSSESSION);
        form.setManageHearingOption(ManageHearingOption.EDIT);
        form.setSelectedHearingId("999999");

        var rejected = events.event(reference, "manageHearing", form).as(staff).submitExpectingErrors();

        assertThat(rejected.state()).isEqualTo(CASE_ISSUED);
        assertThat(stateOf(reference)).isEqualTo(CASE_ISSUED);
        assertThat(events.history(reference)).isEmpty();
    }

    private CcdEventTestSupport<PCSCase, State>.Accepted addHearing(long reference, HearingType type) {
        return events.event(reference, "manageHearing", hearingForm(reference, type)).as(staff)
            .submitExpectingSuccess();
    }

    private CcdEventTestSupport<PCSCase, State>.Accepted cancelHearing(long reference, int hearingId) {
        return events.event(reference, "manageHearing", cancelForm(reference, hearingId)).as(staff)
            .submitExpectingSuccess();
    }

    private PCSCase cancelForm(long reference, int hearingId) {
        var form = hearingForm(reference, HearingType.POSSESSION);
        form.setManageHearingOption(ManageHearingOption.CANCEL);
        form.setSelectedHearingId(String.valueOf(hearingId));
        form.getHearing().setCancellationReasonSelection(DynamicStringList.builder()
            .value(new DynamicStringListElement("jodir", "Judicial direction")).build());
        form.getHearing().setCancellationReason("Judicial direction");
        return form;
    }

    private int latestHearingId() {
        return jdbc.queryForObject("SELECT max(id) FROM hearing", Integer.class);
    }

    private PCSCase hearingForm(long reference, HearingType type) {
        return PCSCase.builder()
            .caseNameHmctsInternal("Test case name")
            .propertyAddress(cases.claim(LegislativeCountry.ENGLAND).getPropertyAddress())
            .featureFlags(events.start(reference, "manageHearing").as(staff).startExpectingSuccess()
                .caseData().getFeatureFlags())
            .showManageHearingPage(VerticalYesNo.YES)
            .manageHearingOption(ManageHearingOption.ADD)
            .hearing(Hearing.builder().type(type)
                .otherHearingType(type == HearingType.OTHER ? "Case management" : null)
                .noticeWording(HearingNoticeWording.TPL)
                .date(LocalDateTime.of(2030, 1, 2, 10, 0)).durationDays(0).durationHours(1f)
                .durationMinutes(0f).issueNotice(VerticalYesNo.NO).build())
            .build();
    }

    /** Moves the case as a caseworker would, with Change case state. */
    private void changeState(long reference, State state) {
        var form = PCSCase.builder()
            .caseNameHmctsInternal("Test case name")
            .propertyAddress(cases.claim(LegislativeCountry.ENGLAND).getPropertyAddress())
            .targetState(CaseStateOption.valueOf(state.name()))
            .build();
        events.event(reference, "changeCaseState", form).as(staff).submitExpectingSuccess();
    }

    private State stateOf(long reference) {
        return State.valueOf(jdbc.queryForObject(
            "SELECT state FROM ccd.case_data WHERE reference = ?", String.class, reference));
    }

    private List<String> historyStates(long reference) {
        return jdbc.queryForList(
            "SELECT ce.event_id || '=' || ce.state_id FROM ccd.case_event ce"
                + " JOIN ccd.case_data cd ON cd.id = ce.case_data_id WHERE cd.reference = ? ORDER BY ce.id",
            String.class, reference);
    }
}
