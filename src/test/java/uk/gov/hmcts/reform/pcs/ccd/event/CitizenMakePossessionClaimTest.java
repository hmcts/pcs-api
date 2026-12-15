package uk.gov.hmcts.reform.pcs.ccd.event;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimHelpWithFees;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaimFixtures;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.page.citizenmakepossessionclaim.CitizenMakePossessionClaimDraftSavePage;
import uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenClaimPaymentUnavailableException;
import uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenPossessionClaimApplicableAnswers;
import uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenPossessionClaimCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenPossessionClaimCaseService.ClaimCreatorAccess;
import uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenPossessionClaimSubmitService;
import uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenPossessionClaimSubmitService.SubmittedClaim;
import uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenPossessionClaimValidator;
import uk.gov.hmcts.reform.pcs.feesandpay.event.ClaimIssuePayment;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeDetails;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenCreatePossessionClaim.SERVICE_NOT_AVAILABLE;
import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenMakePossessionClaim.CASE_ACCESS_DENIED;
import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenMakePossessionClaim.DRAFT_CHANGED;
import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenMakePossessionClaim.DRAFT_NOT_FOUND;
import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenMakePossessionClaim.PAYMENT_SERVICE_UNAVAILABLE;
import static uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenPossessionClaimValidator.MUST_APPLY_FOR_HELP_WITH_FEES;

@ExtendWith(MockitoExtension.class)
class CitizenMakePossessionClaimTest extends BaseEventTest {

    private static final long DRAFT_VERSION = 3L;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final PcsCaseEntity pcsCaseEntity = new PcsCaseEntity();

    @Mock
    private CitizenPossessionClaimCaseService caseService;
    @Mock
    private CitizenPossessionClaimSubmitService submitService;
    @Mock
    private CitizenMakePossessionClaimDraftSavePage draftSavePage;
    @Mock
    private ClaimIssuePayment claimIssuePayment;

    @BeforeEach
    void setUp() {
        setEventUnderTest(new CitizenMakePossessionClaim(
            caseService, new CitizenPossessionClaimValidator(),
            new CitizenPossessionClaimApplicableAnswers(CitizenPossessionClaimFixtures.draftObjectMapper()),
            submitService,
            draftSavePage, claimIssuePayment, objectMapper));
    }

    @Test
    void shouldBeAHiddenCreatorEventForDraftClaims() {
        assertConfiguredAsNeverShow();
        assertConfiguredForStates(State.AWAITING_SUBMISSION_TO_HMCTS);
        assertGrants(UserRole.CREATOR, Permission.CRU);
        assertThat(configuredEvent.getName()).hasSizeLessThanOrEqualTo(30);
    }

    @Test
    void shouldRefuseToStartWhenFlagIsOff() {
        refuseAccess(SERVICE_NOT_AVAILABLE);

        AboutToStartOrSubmitResponse<PCSCase, State> response = callAboutToStart();

        assertThat(response.getErrors()).containsExactly(SERVICE_NOT_AVAILABLE);
        verify(caseService, never()).loadOrInitialiseDraft(any());
    }

    @Test
    void shouldRefuseToStartForSomeoneOtherThanTheClaimCreator() {
        refuseAccess(CASE_ACCESS_DENIED);

        AboutToStartOrSubmitResponse<PCSCase, State> response = callAboutToStart();

        assertThat(response.getErrors()).containsExactly(CASE_ACCESS_DENIED);
    }

    @Test
    void shouldStartWithTheSavedDraft() {
        whenCaseIsIn(LegislativeCountry.ENGLAND);
        CitizenPossessionClaim draft = CitizenPossessionClaimFixtures.completeClaim();
        when(caseService.loadOrInitialiseDraft(pcsCaseEntity)).thenReturn(draft);

        AboutToStartOrSubmitResponse<PCSCase, State> response = callAboutToStart();

        assertThat(response.getErrors()).isNullOrEmpty();
        assertThat(response.getData().getCitizenPossessionClaim()).isSameAs(draft);
    }

    @Test
    void shouldRefuseToSubmitWhenFlagIsOff() {
        refuseAccess(SERVICE_NOT_AVAILABLE);

        SubmitResponse<State> response = callSubmitHandler(PCSCase.builder().build());

        assertThat(response.getErrors()).containsExactly(SERVICE_NOT_AVAILABLE);
        verifyNoInteractions(submitService);
    }

    @Test
    void shouldRefuseToSubmitWithoutADraft() {
        whenCaseIsIn(LegislativeCountry.ENGLAND);
        when(caseService.loadDraft(TEST_CASE_REFERENCE)).thenReturn(Optional.empty());

        SubmitResponse<State> response = callSubmitHandler(PCSCase.builder().build());

        assertThat(response.getErrors()).containsExactly(DRAFT_NOT_FOUND);
    }

    @Test
    void shouldRefuseAnIncompleteClaimAndKeepTheDraft() {
        whenCaseIsIn(LegislativeCountry.ENGLAND);
        CitizenPossessionClaim draft = savedDraft();
        draft.setTenancyLicenceDetails(null);
        when(caseService.loadDraft(TEST_CASE_REFERENCE)).thenReturn(Optional.of(draft));

        SubmitResponse<State> response = callSubmitHandler(reviewed(DRAFT_VERSION));

        assertThat(response.getErrors())
            .containsExactly("REQUIRED:tenancyLicenceDetails.PrivateLandlordTypeOfTenancyLicence");
        verify(submitService, never()).submit(any(), any(), any());
        verify(caseService, never()).deleteDraft(anyLong());
    }

    @Test
    void shouldRefuseASubmitThatDoesNotEchoTheStoredDraftVersion() {
        whenCaseIsIn(LegislativeCountry.ENGLAND);
        when(caseService.loadDraft(TEST_CASE_REFERENCE)).thenReturn(Optional.of(savedDraft()));

        assertThat(callSubmitHandler(reviewed(DRAFT_VERSION - 1)).getErrors()).containsExactly(DRAFT_CHANGED);
        assertThat(callSubmitHandler(PCSCase.builder().build()).getErrors()).containsExactly(DRAFT_CHANGED);
        verify(submitService, never()).submit(any(), any(), any());
    }

    @Test
    void shouldSubmitTheDraftAndReturnTheServiceRequest() throws Exception {
        whenCaseIsIn(LegislativeCountry.ENGLAND);
        CitizenPossessionClaim draft = savedDraft();
        when(caseService.loadDraft(TEST_CASE_REFERENCE)).thenReturn(Optional.of(draft));
        FeeDetails fee = FeeDetails.builder().feeAmount(new BigDecimal("404.00")).build();
        when(submitService.submit(eq(pcsCaseEntity), eq(draft), any()))
            .thenReturn(new SubmittedClaim("2026-1234", fee));

        SubmitResponse<State> response = callSubmitHandler(reviewed(DRAFT_VERSION));

        assertThat(response.getErrors()).isNullOrEmpty();
        assertThat(response.getState()).isEqualTo(State.PENDING_CASE_ISSUED);
        Map<String, String> body = objectMapper.readValue(response.getConfirmationBody(), new TypeReference<>() {
        });
        assertThat(body).containsOnly(
            Map.entry("paymentRequired", "true"),
            Map.entry("serviceRequestReference", "2026-1234"),
            Map.entry("feeAmount", "40400"));
        InOrder order = inOrder(caseService, submitService);
        order.verify(caseService).deleteDraft(TEST_CASE_REFERENCE);
        order.verify(submitService).submit(eq(pcsCaseEntity), eq(draft), any());
        verifyNoInteractions(claimIssuePayment);
    }

    @Test
    void shouldIssueTheClaimWithoutAServiceRequestWhenHelpWithFeesCoversTheFee() throws Exception {
        whenCaseIsIn(LegislativeCountry.ENGLAND);
        CitizenPossessionClaim draft = savedDraft();
        draft.setHelpWithFees(CitizenClaimHelpWithFees.builder()
                                  .needHwf(VerticalYesNo.YES)
                                  .appliedForHwf(VerticalYesNo.YES)
                                  .hwfReference("HWF-A1B-23C")
                                  .build());
        when(caseService.loadDraft(TEST_CASE_REFERENCE)).thenReturn(Optional.of(draft));
        when(submitService.submit(eq(pcsCaseEntity), eq(draft), any()))
            .thenReturn(SubmittedClaim.withHelpWithFees());

        SubmitResponse<State> response = callSubmitHandler(reviewed(DRAFT_VERSION));

        assertThat(response.getErrors()).isNullOrEmpty();
        assertThat(response.getState()).isEqualTo(State.CASE_ISSUED);
        JsonNode body = objectMapper.readTree(response.getConfirmationBody());
        assertThat(body.get("paymentRequired").asBoolean()).isFalse();
        assertThat(body.get("serviceRequestReference").isNull()).isTrue();
        verify(claimIssuePayment).issueClaim(TEST_CASE_REFERENCE);
        verify(caseService).deleteDraft(TEST_CASE_REFERENCE);
    }

    @Test
    void shouldRefuseAClaimNeedingHelpWithFeesThatIsNotAppliedFor() {
        whenCaseIsIn(LegislativeCountry.ENGLAND);
        CitizenPossessionClaim draft = savedDraft();
        draft.setHelpWithFees(CitizenClaimHelpWithFees.builder()
                                  .needHwf(VerticalYesNo.YES)
                                  .appliedForHwf(VerticalYesNo.NO)
                                  .build());
        when(caseService.loadDraft(TEST_CASE_REFERENCE)).thenReturn(Optional.of(draft));

        SubmitResponse<State> response = callSubmitHandler(reviewed(DRAFT_VERSION));

        assertThat(response.getErrors()).containsExactly(MUST_APPLY_FOR_HELP_WITH_FEES);
        verify(submitService, never()).submit(any(), any(), any());
        verifyNoInteractions(claimIssuePayment);
    }

    @Test
    void shouldRefuseWithoutIssuingWhenPaymentsIsUnavailable() {
        whenCaseIsIn(LegislativeCountry.ENGLAND);
        CitizenPossessionClaim draft = savedDraft();
        when(caseService.loadDraft(TEST_CASE_REFERENCE)).thenReturn(Optional.of(draft));
        when(submitService.submit(eq(pcsCaseEntity), eq(draft), any())).thenThrow(
            new CitizenClaimPaymentUnavailableException(TEST_CASE_REFERENCE, new IllegalStateException("503")));

        SubmitResponse<State> response = callSubmitHandler(reviewed(DRAFT_VERSION));

        assertThat(response.getErrors()).containsExactly(PAYMENT_SERVICE_UNAVAILABLE);
        assertThat(response.getState()).isNull();
        verifyNoInteractions(claimIssuePayment);
    }

    private static CitizenPossessionClaim savedDraft() {
        CitizenPossessionClaim draft = CitizenPossessionClaimFixtures.completeClaim();
        draft.setDraftVersion(DRAFT_VERSION);
        return draft;
    }

    private static PCSCase reviewed(long draftVersion) {
        return PCSCase.builder()
            .citizenPossessionClaim(CitizenPossessionClaim.builder().draftVersion(draftVersion).build())
            .build();
    }

    private void whenCaseIsIn(LegislativeCountry country) {
        pcsCaseEntity.setLegislativeCountry(country);
        when(caseService.accessAsClaimCreator(TEST_CASE_REFERENCE))
            .thenReturn(new ClaimCreatorAccess(pcsCaseEntity, null));
    }

    private void refuseAccess(String error) {
        when(caseService.accessAsClaimCreator(TEST_CASE_REFERENCE)).thenReturn(ClaimCreatorAccess.refused(error));
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> callAboutToStart() {
        return configuredEvent.getAboutToStartCallback().handle(
            CaseDetails.<PCSCase, State>builder().id(TEST_CASE_REFERENCE).data(PCSCase.builder().build()).build());
    }

}
