package uk.gov.hmcts.reform.pcs.ccd.event.hearing;

import com.google.common.collect.ImmutableSet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.ccd.sdk.ConfigBuilderImpl;
import uk.gov.hmcts.ccd.sdk.ResolvedCCDConfig;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.api.callback.MidEvent;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.Hearing;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingNoticeWording;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingType;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.ManageHearingOption;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.page.managehearing.HearingDetailsPage;
import uk.gov.hmcts.reform.pcs.ccd.page.managehearing.ManageHearingPage;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.IssuedCases;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static uk.gov.hmcts.reform.pcs.ccd.service.hearing.HearingService.AMENDMENT_REASON_REQUIRED;

/** Staff amend an upcoming hearing with a reason from the change reasons list and see each amendment. */
@PcsCcdEventTest
class ManageHearingAmendmentIT extends AbstractPostgresContainerIT {

    @Autowired
    private IssuedCases cases;
    @Autowired
    private PcsCaseService pcsCases;
    @Autowired
    private ManageHearingPage manageHearingPage;
    @Autowired
    private HearingDetailsPage hearingDetailsPage;
    @Autowired
    private TransactionTemplate transaction;
    @Autowired
    private CcdEventTestSupport<PCSCase, State> events;

    private CcdEventTestSupport.Actor staff;
    private long reference;
    private int hearing;
    private PCSCase form;

    @BeforeEach
    void setUp() {
        reference = cases.issue();
        cases.hearing(reference, LocalDateTime.of(2030, 1, 2, 10, 0), false);
        hearing = cases.hearing(reference, LocalDateTime.of(2030, 2, 3, 14, 30), false);
        staff = events.registerActor("Hearing", "Administrator", "caseworker-pcs");
        startAmending();
    }

    @Test
    void offersTheChangeReasonsWhenStaffAmendAHearing() {
        var reasons = form.getHearing().getAmendmentReasonSelection();

        assertThat(reasons.getValue()).isNull();
        assertThat(reasons.getListItems())
            .extracting(DynamicStringListElement::getCode, DynamicStringListElement::getLabel)
            .contains(tuple("adminerr", "Admin error"), tuple("partyreq", "Party requested change"),
                tuple("judgereq", "Judge requested change"), tuple("other", "Other"));
    }

    @Test
    void cannotSaveAnAmendmentWithoutAReasonFromTheList() {
        form.getHearing().setNotes("Amended without a reason");

        for (String code : new String[] {null, "not-a-change-reason"}) {
            form.getHearing().getAmendmentReasonSelection()
                .setValue(code == null ? null : new DynamicStringListElement(code, "Admin error"));
            assertThat(continuePage(hearingDetailsPage).getErrorMessageOverride()).isEqualTo(AMENDMENT_REASON_REQUIRED);
            assertThat(events.event(reference, "manageHearing", form).as(staff).submitExpectingErrors().errors())
                .containsExactly(AMENDMENT_REASON_REQUIRED);
        }

        assertThat(stored().getNotes()).isNull();
        assertThat(stored().getChangeReasonKey()).isNull();
        assertThat(events.history(reference)).isEmpty();
    }

    @Test
    void savesEachAmendmentWithItsReasonAndShowsItInTheHearingHistory() {
        form.getHearing().setDate(LocalDateTime.of(2030, 2, 4, 11, 0));
        giveReason("partyreq", "untrusted label");
        assertThat(continuePage(hearingDetailsPage).getErrorMessageOverride()).isNull();
        assertThat(form.getHearing().getAmendmentReasonSelection().getValue().getLabel())
            .isEqualTo("Party requested change");
        var first = events.event(reference, "manageHearing", form).as(staff).submitExpectingSuccess();
        assertThat(first.changes("hearing")).singleElement().satisfies(change -> {
            assertThat(change.oldValues().get("hearing_date").asText()).isEqualTo("2030-02-03T14:30:00");
            assertThat(change.newValues().get("hearing_date").asText()).isEqualTo("2030-02-04T11:00:00");
            assertThat(change.newValues().get("change_reason_key").asText()).isEqualTo("partyreq");
        });

        // A second amendment that only gives a reason is still recorded separately.
        startAmending();
        giveReason("adminerr", "Admin error");
        var second = events.event(reference, "manageHearing", form).as(staff).submitExpectingSuccess();
        assertThat(second.changes("hearing")).singleElement().satisfies(change ->
            assertThat(change.newValues().get("change_reason_key").asText()).isEqualTo("adminerr"));
        assertThat(stored().getChangeReasonKey()).isEqualTo("adminerr");
        assertThat(stored().getHearingDate()).isEqualTo(LocalDateTime.of(2030, 2, 4, 11, 0));

        String hearingsTab = events.view(reference, staff).getHearingListMarkdown();
        assertThat(hearingsTab).containsSubsequence(
            "Hearing amendments",
            "Hearing Administrator", "Possession first hearing — 4 February 2030 at 11:00am", "Admin error",
            "No hearing details changed",
            "Hearing Administrator", "Possession first hearing — 4 February 2030 at 11:00am",
            "Party requested change",
            "Date and time", "Before: 3 February 2030 at 2:30pm", "After: 4 February 2030 at 11:00am");
    }

    @Test
    void showsWhoWasAddedToAndRemovedFromAHearingsNoticeRecipients() {
        serveOn(IssuedCases.DEFENDANT);
        giveReason("partyreq", "Party requested change");
        events.event(reference, "manageHearing", form).as(staff).submitExpectingSuccess();

        // The same reason again, changing nothing but who the notice goes to.
        startAmending();
        serveOn(IssuedCases.CLAIMANT);
        giveReason("partyreq", "Party requested change");
        events.event(reference, "manageHearing", form).as(staff).submitExpectingSuccess();

        String hearingsTab = events.view(reference, staff).getHearingListMarkdown();
        assertThat(hearingsTab).containsSubsequence(
            "Hearing amendments",
            "Party requested change", "Hearing notice recipients",
            "Added: " + IssuedCases.CLAIMANT, "Removed: " + IssuedCases.DEFENDANT,
            "Party requested change", "Without notice", "Before: Not recorded", "After: Yes",
            "Hearing notice recipients", "Added: " + IssuedCases.DEFENDANT);
        assertThat(hearingsTab.split("Hearing Administrator", -1)).hasSize(3);
    }

    @Test
    void showsEveryHearingDetailAnAmendmentChanges() {
        Hearing details = form.getHearing();
        details.setDate(LocalDateTime.of(2030, 3, 4, 9, 15));
        details.setType(HearingType.OTHER);
        details.setOtherHearingType("Costs  hearing");
        details.setNoticeWording(HearingNoticeWording.RES);
        details.setDurationDays(1);
        details.setDurationHours(2f);
        details.setDurationMinutes(30f);
        details.setNotes("Bring the tenancy agreement");
        details.setAdditionalInformation("Interpreter booked");
        serveOn(IssuedCases.DEFENDANT);
        giveReason("judgereq", "Judge requested change");
        events.event(reference, "manageHearing", form).as(staff).submitExpectingSuccess();

        assertThat(events.view(reference, staff).getHearingListMarkdown()).containsSubsequence(
            "Hearing amendments", "Hearing Administrator", "Judge requested change",
            "Date and time", "Before: 3 February 2030 at 2:30pm", "After: 4 March 2030 at 9:15am",
            "Hearing type", "Before: Possession first hearing", "After: Costs hearing",
            "Wording for hearing notice", "Before: TPL - will take place on", "After: RES - has been restored to",
            "Duration", "Before: 1 hour", "After: 1 day 2 hours 30 minutes",
            "Hearing notes", "Before: Not recorded", "After: Bring the tenancy agreement",
            "Hearing notice to be issued", "Before: No", "After: Yes",
            "Without notice", "Before: Not recorded", "After: Yes",
            "Additional information", "Before: Not recorded", "After: Interpreter booked",
            "Hearing notice recipients", "Added: " + IssuedCases.DEFENDANT);
    }

    @Test
    void showsAmendedTextAsTextNotMarkup() {
        form.getHearing().setNotes("<b>Bring ID</b>");
        giveReason("other", "Other");
        events.event(reference, "manageHearing", form).as(staff).submitExpectingSuccess();

        assertThat(events.view(reference, staff).getHearingListMarkdown())
            .contains("After: &lt;b&gt;Bring ID&lt;/b&gt;").doesNotContain("<b>Bring ID");
    }

    @Test
    void cancellingAnAmendedHearingDoesNotAddAnAmendment() {
        form.getHearing().setNotes("Bring the tenancy agreement");
        giveReason("judgereq", "Judge requested change");
        events.event(reference, "manageHearing", form).as(staff).submitExpectingSuccess();

        form = events.start(reference, "manageHearing").as(staff).startExpectingSuccess().caseData();
        select(ManageHearingOption.CANCEL);
        form.getHearing().setCancellationReasonSelection(DynamicStringList.builder()
            .value(new DynamicStringListElement("settled", "Settled")).build());
        events.event(reference, "manageHearing", form).as(staff).submitExpectingSuccess();

        String hearingsTab = events.view(reference, staff).getHearingListMarkdown();
        assertThat(hearingsTab).containsOnlyOnce("Judge requested change")
            .contains("Hearing notes", "Before: Not recorded", "After: Bring the tenancy agreement");
        assertThat(hearingsTab.split("Hearing Administrator", -1)).hasSize(2);
    }

    @Test
    void keepsTheChosenReasonWhenStaffComeBackToTheHearing() {
        form.getHearing().setNotes("Draft amendment");
        giveReason("judgereq", "Judge requested change");
        assertThat(continuePage(hearingDetailsPage).getErrorMessageOverride()).isNull();

        select(ManageHearingOption.EDIT);

        assertThat(form.getHearing().getNotes()).isEqualTo("Draft amendment");
        assertThat(form.getHearing().getAmendmentReasonSelection().getValueCode()).isEqualTo("judgereq");
        assertThat(form.getHearing().getAmendmentReasonSelection().getListItems()).isNotEmpty();
    }

    @Test
    void addingAHearingNeedsNoAmendmentReason() {
        form.setManageHearingOption(ManageHearingOption.ADD);
        assertThat(continuePage(manageHearingPage).getErrors()).isNullOrEmpty();
        form.getHearing().setType(stored().getType());
        form.getHearing().setNoticeWording(stored().getNoticeWording());
        form.getHearing().setDate(LocalDateTime.of(2030, 6, 1, 10, 0));
        form.getHearing().setDurationDays(0);
        form.getHearing().setDurationHours(1f);
        form.getHearing().setDurationMinutes(0f);
        form.getHearing().setIssueNotice(stored().getIssueNotice());
        assertThat(continuePage(hearingDetailsPage).getErrorMessageOverride()).isNull();

        events.event(reference, "manageHearing", form).as(staff).submitExpectingSuccess();

        assertThat(events.view(reference, staff).getHearingListMarkdown())
            .contains("1 June 2030").doesNotContain("Hearing amendments");
    }

    private void startAmending() {
        form = events.start(reference, "manageHearing").as(staff).startExpectingSuccess().caseData();
        select(ManageHearingOption.EDIT);
    }

    private void select(ManageHearingOption option) {
        form.setManageHearingOption(option);
        form.getHearingSelection().setValue(DynamicStringListElement.builder().code(String.valueOf(hearing)).build());
        assertThat(continuePage(manageHearingPage).getErrors()).isNullOrEmpty();
    }

    private void giveReason(String code, String label) {
        form.getHearing().getAmendmentReasonSelection().setValue(new DynamicStringListElement(code, label));
    }

    private HearingEntity stored() {
        return transaction.execute(status -> pcsCases.loadCase(reference).getHearings().stream()
            .filter(candidate -> candidate.getId() == hearing).findFirst().orElseThrow());
    }

    private void serveOn(String... names) {
        form.getHearing().setIssueNotice(VerticalYesNo.YES);
        form.getHearing().setIsWithoutNotice(VerticalYesNo.YES);
        var parties = form.getPartyMultiSelectionList();
        parties.setValue(parties.getListItems().stream()
            .filter(item -> List.of(names).stream().anyMatch(name -> item.getLabel().startsWith(name)))
            .toList());
        assertThat(parties.getValue()).hasSameSizeAs(names);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private AboutToStartOrSubmitResponse<PCSCase, State> continuePage(CcdPageConfiguration pageConfiguration) {
        var config = new ConfigBuilderImpl<>(new ResolvedCCDConfig<>(
            PCSCase.class, State.class, UserRole.class, Map.of(), ImmutableSet.of()));
        var event = config.decentralisedEvent("manageHearing", null).forAllStates();
        pageConfiguration.addTo(new PageBuilder(event));
        String pageKey = ((uk.gov.hmcts.reform.pcs.ccd.page.CcdPage) pageConfiguration).getPageKey();
        MidEvent<PCSCase, State> callback = config.build().getEvents().get("manageHearing")
            .getFields().getPagesToMidEvent().get(pageKey);
        return transaction.execute(status -> callback.handle(
            CaseDetails.<PCSCase, State>builder().id(reference).data(form).build(), null));
    }
}
