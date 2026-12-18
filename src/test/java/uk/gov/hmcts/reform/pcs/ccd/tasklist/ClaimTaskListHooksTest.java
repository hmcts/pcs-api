package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.tasklist.SummaryField;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.CompletionNextStep;
import uk.gov.hmcts.reform.pcs.ccd.domain.FeatureFlags;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.TestClaimRoutingFlags;
import uk.gov.hmcts.reform.pcs.ccd.view.FeatureFlagView;
import uk.gov.hmcts.reform.pcs.exception.SecurityContextException;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.resumePossessionClaim;

@ExtendWith(MockitoExtension.class)
class ClaimTaskListHooksTest {

    private static final long CASE_REFERENCE = 1234L;

    @Mock
    private SecurityContextService securityContextService;
    @Mock
    private FeatureFlagView featureFlagView;
    @Mock
    private DraftCaseDataService draftCaseDataService;
    @Mock
    private FeatureToggleService featureToggleService;
    @Mock
    private ClaimSummaryFormats summaryFormats;

    private ClaimTaskListHooks underTest;

    @BeforeEach
    void setUp() {
        underTest = new ClaimTaskListHooks(securityContextService, TestClaimRoutingFlags.create(), featureFlagView,
            draftCaseDataService, featureToggleService, summaryFormats);
    }

    @Test
    void shouldUseTheTaskListForLegalRepresentativesWhenTheFlagIsOn() {
        when(securityContextService.isLegalRepresentative()).thenReturn(true);
        taskListFlag(true);

        assertThat(underTest.usesTaskList(CASE_REFERENCE, "resumePossessionClaim")).isTrue();
    }

    @Test
    void shouldLeaveLegalRepresentativesOutOfTheTaskListWhenTheFlagIsOff() {
        when(securityContextService.isLegalRepresentative()).thenReturn(true);
        taskListFlag(false);

        assertThat(underTest.usesTaskList(CASE_REFERENCE, "resumePossessionClaim")).isFalse();
    }

    @Test
    void shouldLeaveEveryoneElseOutOfTheTaskListWhenTheFlagIsOn() {
        when(securityContextService.isLegalRepresentative()).thenReturn(false);
        lenient().when(featureToggleService.isEnabled(FeatureFlag.MAKE_A_CLAIM_LEGAL_REP_TASK_LIST)).thenReturn(true);

        assertThat(underTest.usesTaskList(CASE_REFERENCE, "resumePossessionClaim")).isFalse();
    }

    @Test
    void shouldLeaveAnyoneWithNoPcsUserOutOfTheTaskList() {
        when(securityContextService.isLegalRepresentative()).thenThrow(new SecurityContextException("no user"));

        assertThat(underTest.usesTaskList(CASE_REFERENCE, "resumePossessionClaim")).isFalse();
    }

    @Test
    void shouldReadTheFeatureFlagsAsTheyAreNowWhenWorkingOutTheRouting() {
        // Given: flags the draft was saved with are out of date
        liveFlags(VerticalYesNo.YES);
        PCSCase data = PCSCase.builder()
            .featureFlags(FeatureFlags.builder().lrPrivateLandlordMakeAClaimEnabled(VerticalYesNo.NO).build())
            .build();

        // When
        underTest.deriveRouting(data);

        // Then
        assertThat(data.getFeatureFlags().getLrPrivateLandlordMakeAClaimEnabled()).isEqualTo(VerticalYesNo.YES);
    }

    @Test
    void shouldWorkOutTheRentSectionFromTheAnswersWhateverTheDraftsFlagSays() {
        // Given: a saved flag that the answers no longer support, as there is no tenancy to claim rent arrears on
        liveFlags(VerticalYesNo.YES);
        PCSCase data = PCSCase.builder().showRentSectionPage(YesOrNo.YES).build();

        // When
        underTest.deriveRouting(data);

        // Then
        assertThat(data.getShowRentSectionPage()).isEqualTo(YesOrNo.NO);
    }

    @Test
    void shouldNotBringBackRoutingAndFlagsTheCaseReadsLive() {
        privateLandlordJourney(true);

        assertThat(underTest.ignoredDraftKeys(JsonNodeFactory.instance.objectNode()))
            .contains("resumeClaimKeepAnswers", "hasUnsubmittedCaseData", "featureFlags");
    }

    @Test
    void shouldKeepPrivateLandlordAnswersOutOfTheMergeWhileTheJourneyIsOff() {
        privateLandlordJourney(false);

        assertThat(underTest.ignoredDraftKeys(JsonNodeFactory.instance.objectNode()))
            .contains("claimMadeFor", "clientClaimantDetails");
    }

    @Test
    void shouldMergePrivateLandlordAnswersWhileTheJourneyIsOn() {
        privateLandlordJourney(true);

        Set<String> ignored = underTest.ignoredDraftKeys(JsonNodeFactory.instance.objectNode());

        assertThat(ignored).doesNotContain("claimMadeFor", "clientClaimantDetails");
    }

    @Test
    void shouldCompleteTheEventOnlyWhenTheClaimIsSubmittedAndPaidFor() {
        assertThat(underTest.completesEvent(
            PCSCase.builder().completionNextStep(CompletionNextStep.SUBMIT_AND_PAY_NOW).build())).isTrue();
        assertThat(underTest.completesEvent(
            PCSCase.builder().completionNextStep(CompletionNextStep.SAVE_IT_FOR_LATER).build())).isFalse();
    }

    @Test
    void shouldLetAFullPayloadSubmitWhenNoDraftRowExists() {
        when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, resumePossessionClaim)).thenReturn(false);

        assertThat(underTest.submitWithoutDraftAllowed(
            CASE_REFERENCE, "resumePossessionClaim", PCSCase.builder().build()))
            .isTrue();
    }

    @Test
    void shouldRefuseAnIncompleteSubmitWhenADraftRowExistsEvenIfStartAgainEmptiedIt() {
        when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, resumePossessionClaim)).thenReturn(true);

        assertThat(underTest.submitWithoutDraftAllowed(
            CASE_REFERENCE, "resumePossessionClaim", PCSCase.builder().build()))
            .isFalse();
    }

    @Test
    void shouldLetTheSummaryFormatsWriteTheSummaryValues() {
        JsonNode value = JsonNodeFactory.instance.textNode("12345");
        SummaryField field = new SummaryField("rentAmount", null, null, false, false);
        when(summaryFormats.format(field, value)).thenReturn(Optional.of("£123.45"));

        assertThat(underTest.formatSummaryValue(field, value)).contains("£123.45");
    }

    private void taskListFlag(boolean on) {
        when(featureToggleService.isEnabled(FeatureFlag.MAKE_A_CLAIM_LEGAL_REP_TASK_LIST)).thenReturn(on);
    }

    private void privateLandlordJourney(boolean on) {
        lenient().when(featureToggleService.isEnabled(FeatureFlag.LR_PRIVATE_LANDLORD_MAKE_A_CLAIM)).thenReturn(on);
    }

    private void liveFlags(VerticalYesNo privateLandlord) {
        lenient().doAnswer(invocation -> {
            PCSCase target = invocation.getArgument(0);
            target.setFeatureFlags(FeatureFlags.builder().lrPrivateLandlordMakeAClaimEnabled(privateLandlord).build());
            return null;
        }).when(featureFlagView).setCaseFields(org.mockito.ArgumentMatchers.any(PCSCase.class));
    }
}
