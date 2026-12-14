package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.exception.CaseAccessException;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenCreatePossessionClaim.SERVICE_NOT_AVAILABLE;

@ExtendWith(MockitoExtension.class)
class CitizenClaimantEventAccessTest {

    private static final long CASE_REFERENCE = 1234L;

    @Mock
    private CitizenPossessionClaimCaseService citizenPossessionClaimCaseService;
    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private FeatureToggleService featureToggleService;

    private CitizenClaimantEventAccess underTest;

    @BeforeEach
    void setUp() {
        underTest = new CitizenClaimantEventAccess(citizenPossessionClaimCaseService, pcsCaseService,
                                                   featureToggleService);
    }

    @Test
    void shouldAllowTheCitizenWhoMadeTheClaimWhileThePrivateLandlordJourneyIsOn() {
        PcsCaseEntity citizenClaim = citizenClaim();
        when(citizenPossessionClaimCaseService.isCurrentUserClaimCreator(citizenClaim)).thenReturn(true);
        when(featureToggleService.isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM)).thenReturn(true);

        assertThat(underTest.refusal(citizenClaim)).isEmpty();
    }

    @Test
    void shouldRefuseTheCitizenWhoMadeTheClaimWhileThePrivateLandlordJourneyIsOff() {
        PcsCaseEntity citizenClaim = citizenClaim();
        when(citizenPossessionClaimCaseService.isCurrentUserClaimCreator(citizenClaim)).thenReturn(true);
        when(featureToggleService.isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM)).thenReturn(false);

        assertThat(underTest.refusal(citizenClaim)).contains(SERVICE_NOT_AVAILABLE);
    }

    @Test
    void shouldLeaveAnyoneElseToTheEventGrants() {
        PcsCaseEntity citizenClaim = citizenClaim();
        when(citizenPossessionClaimCaseService.isCurrentUserClaimCreator(citizenClaim)).thenReturn(false);

        assertThat(underTest.refusal(citizenClaim)).isEmpty();
        verifyNoInteractions(featureToggleService);
    }

    @Test
    void shouldThrowWhenRequiringAccessThatIsRefused() {
        PcsCaseEntity citizenClaim = citizenClaim();
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(citizenClaim);
        when(citizenPossessionClaimCaseService.isCurrentUserClaimCreator(citizenClaim)).thenReturn(true);
        when(featureToggleService.isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM)).thenReturn(false);

        assertThatThrownBy(() -> underTest.requireAllowed(CASE_REFERENCE))
            .isInstanceOf(CaseAccessException.class)
            .hasMessage(SERVICE_NOT_AVAILABLE);
    }

    @Test
    void shouldNotThrowWhenRequiringAccessThatIsAllowed() {
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(citizenClaim());

        assertThatNoException().isThrownBy(() -> underTest.requireAllowed(CASE_REFERENCE));
    }

    private static PcsCaseEntity citizenClaim() {
        PartyEntity creator = new PartyEntity();
        creator.setClaimCreator(true);
        creator.setIdamId("citizen-claimant");
        PcsCaseEntity pcsCaseEntity = new PcsCaseEntity();
        pcsCaseEntity.setCaseReference(CASE_REFERENCE);
        pcsCaseEntity.addParty(creator);
        return pcsCaseEntity;
    }
}
