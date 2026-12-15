package uk.gov.hmcts.reform.pcs.ccd.page.citizenmakepossessionclaim;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimClaimant;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimEligibility;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimantKind;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenPossessionClaimCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenPossessionClaimCaseService.ClaimCreatorAccess;
import uk.gov.hmcts.reform.pcs.exception.DraftVersionConflictException;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.notify.service.NotificationService;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenCreatePossessionClaim.SERVICE_NOT_AVAILABLE;
import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenMakePossessionClaim.CASE_ACCESS_DENIED;
import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenMakePossessionClaim.DRAFT_CHANGED;
import static uk.gov.hmcts.reform.pcs.ccd.page.citizenmakepossessionclaim.CitizenMakePossessionClaimDraftSavePage.SAVE_FAILED;

@ExtendWith(MockitoExtension.class)
class CitizenMakePossessionClaimDraftSavePageTest extends BasePageTest {

    private static final AddressUK CASE_ADDRESS = AddressUK.builder()
        .addressLine1("1 Case Street").postTown("Bradford").postCode("BD10 0JB").build();

    private static final CitizenClaimClaimant CLAIMANT = CitizenClaimClaimant.builder()
        .individualOrOrganisation(CitizenClaimantKind.INDIVIDUAL)
        .firstName("Billy")
        .lastName("Wright")
        .build();

    @Mock
    private CitizenPossessionClaimCaseService caseService;
    @Mock
    private NotificationService notificationService;
    @Mock
    private SecurityContextService securityContextService;

    private final PcsCaseEntity pcsCaseEntity = new PcsCaseEntity();

    @BeforeEach
    void setUp() {
        setPageUnderTest(
            new CitizenMakePossessionClaimDraftSavePage(caseService, notificationService, securityContextService));
    }

    @Test
    void shouldRefuseToSaveWhenFlagIsOff() {
        when(caseService.accessAsClaimCreator(TEST_CASE_REFERENCE))
            .thenReturn(ClaimCreatorAccess.refused(SERVICE_NOT_AVAILABLE));

        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData());

        assertThat(response.getErrors()).containsExactly(SERVICE_NOT_AVAILABLE);
        verify(caseService, never()).saveDraft(anyLong(), any());
    }

    @Test
    void shouldRefuseToSaveForSomeoneOtherThanTheClaimCreator() {
        givenTheCase(false);

        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData());

        assertThat(response.getErrors()).containsExactly(CASE_ACCESS_DENIED);
        verify(caseService, never()).saveDraft(anyLong(), any());
    }

    @Test
    void shouldSaveTheWholeClaimAndEchoItWithTheNewVersion() {
        givenTheCase(true);
        PCSCase caseData = caseData();
        when(caseService.saveDraft(TEST_CASE_REFERENCE, caseData.getCitizenPossessionClaim())).thenReturn(4L);

        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        assertThat(response.getErrors()).isNullOrEmpty();
        CitizenPossessionClaim echoed = response.getData().getCitizenPossessionClaim();
        assertThat(echoed.getDraftVersion()).isEqualTo(4L);
        assertThat(echoed.getClaimant()).isEqualTo(CLAIMANT);
    }

    @Test
    void shouldSaveAnEmptyClaimWhenNoneIsSent() {
        givenTheCase(true);

        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(PCSCase.builder().build());

        assertThat(response.getErrors()).isNullOrEmpty();
        verify(caseService).saveDraft(eq(TEST_CASE_REFERENCE), any(CitizenPossessionClaim.class));
    }

    @Test
    void shouldIgnoreAPropertyAddressSentWithADraft() {
        givenTheCase(true);
        PCSCase caseData = caseData();
        caseData.getCitizenPossessionClaim().setPropertyAddress(
            AddressUK.builder().addressLine1("9 Moved Street").postCode("CF11 6QX").build());

        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        assertThat(response.getData().getCitizenPossessionClaim().getPropertyAddress()).isEqualTo(CASE_ADDRESS);
    }

    @Test
    void shouldSaveTheCountryTheCaseWasCreatedWithNotTheOneSent() {
        givenTheCase(true);
        pcsCaseEntity.setLegislativeCountry(LegislativeCountry.ENGLAND);
        PCSCase caseData = caseData();
        caseData.getCitizenPossessionClaim().getEligibility().setLegislativeCountry(LegislativeCountry.WALES);

        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        assertThat(response.getData().getCitizenPossessionClaim().getEligibility().getLegislativeCountry())
            .isEqualTo(LegislativeCountry.ENGLAND);
    }

    @Test
    void shouldSaveAndEchoTheConfirmedSections() {
        givenTheCase(true);
        PCSCase caseData = caseData();
        caseData.getCitizenPossessionClaim().setConfirmedSections(
            Set.of(CitizenClaimSection.CLAIMANT, CitizenClaimSection.TENANCY));

        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        verify(caseService).saveDraft(TEST_CASE_REFERENCE, caseData.getCitizenPossessionClaim());
        assertThat(response.getData().getCitizenPossessionClaim().getConfirmedSections())
            .containsExactlyInAnyOrder(CitizenClaimSection.CLAIMANT, CitizenClaimSection.TENANCY);
    }

    @Test
    void shouldRefuseAStaleDraftVersion() {
        givenTheCase(true);
        when(caseService.saveDraft(eq(TEST_CASE_REFERENCE), any()))
            .thenThrow(new DraftVersionConflictException(TEST_CASE_REFERENCE, 2L, 3L));

        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData());

        assertThat(response.getErrors()).containsExactly(DRAFT_CHANGED);
    }

    @Test
    void shouldReturnAnErrorWhenTheSaveFails() {
        givenTheCase(true);
        when(caseService.saveDraft(eq(TEST_CASE_REFERENCE), any())).thenThrow(new IllegalStateException("db down"));

        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData());

        assertThat(response.getErrors()).containsExactly(SAVE_FAILED);
    }

    @Test
    void shouldEmailTheClaimantWhenTheyChoseSaveForLater() {
        givenTheCase(true);
        UserInfo user = UserInfo.builder().sub("billy@example.com").build();
        when(securityContextService.getCurrentUserDetails()).thenReturn(user);
        PCSCase caseData = caseData();
        CitizenClaimClaimant claimant = caseData.getCitizenPossessionClaim().getClaimant();
        caseData.getCitizenPossessionClaim().setSaveForLater(VerticalYesNo.YES);

        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        assertThat(response.getErrors()).isNullOrEmpty();
        verify(notificationService).sendCitizenClaimSavedForLaterEmailNotification(
            eq(pcsCaseEntity), argThat(claim -> claimant.equals(claim.getClaimant())), eq(user));
        assertThat(response.getData().getCitizenPossessionClaim().getSaveForLater()).isNull();
    }

    @Test
    void shouldNotEmailTheClaimantOnSaveAndContinue() {
        givenTheCase(true);

        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData());

        assertThat(response.getErrors()).isNullOrEmpty();
        verify(notificationService, never()).sendCitizenClaimSavedForLaterEmailNotification(any(), any(), any());
    }

    @Test
    void shouldNotEmailTheClaimantWhenTheSaveIsRefused() {
        givenTheCase(true);
        when(caseService.saveDraft(eq(TEST_CASE_REFERENCE), any()))
            .thenThrow(new DraftVersionConflictException(TEST_CASE_REFERENCE, 2L, 3L));
        PCSCase caseData = caseData();
        caseData.getCitizenPossessionClaim().setSaveForLater(VerticalYesNo.YES);

        callMidEventHandler(caseData);

        verify(notificationService, never()).sendCitizenClaimSavedForLaterEmailNotification(any(), any(), any());
    }

    @Test
    void shouldStillSaveWhenTheEmailFails() {
        givenTheCase(true);
        PCSCase caseData = caseData();
        caseData.getCitizenPossessionClaim().setSaveForLater(VerticalYesNo.YES);
        when(caseService.saveDraft(eq(TEST_CASE_REFERENCE), any())).thenReturn(4L);
        doThrow(new IllegalStateException("notify down")).when(notificationService)
            .sendCitizenClaimSavedForLaterEmailNotification(any(), any(), any());

        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        assertThat(response.getErrors()).isNullOrEmpty();
        assertThat(response.getData().getCitizenPossessionClaim().getDraftVersion()).isEqualTo(4L);
    }

    private void givenTheCase(boolean currentUserIsCreator) {
        when(caseService.accessAsClaimCreator(TEST_CASE_REFERENCE)).thenReturn(
            currentUserIsCreator
                ? new ClaimCreatorAccess(pcsCaseEntity, null)
                : ClaimCreatorAccess.refused(CASE_ACCESS_DENIED));
        if (currentUserIsCreator) {
            lenient().when(caseService.caseAddress(pcsCaseEntity)).thenReturn(CASE_ADDRESS);
        }
    }

    private static PCSCase caseData() {
        return PCSCase.builder()
            .citizenPossessionClaim(CitizenPossessionClaim.builder()
                                        .eligibility(CitizenClaimEligibility.builder()
                                                         .claimantType(ClaimantType.PRIVATE_LANDLORD)
                                                         .build())
                                        .claimant(CLAIMANT.toBuilder().build())
                                        .draftVersion(3L)
                                        .build())
            .build();
    }

}
