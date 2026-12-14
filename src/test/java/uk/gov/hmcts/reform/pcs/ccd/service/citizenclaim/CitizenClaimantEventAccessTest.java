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
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenCreatePossessionClaim.SERVICE_NOT_AVAILABLE;
import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenMakePossessionClaim.CASE_ACCESS_DENIED;

@ExtendWith(MockitoExtension.class)
class CitizenClaimantEventAccessTest {

    private static final long CASE_REFERENCE = 1234L;
    private static final String CLAIMANT_FIRM = "CLAIMANT_FIRM";

    @Mock
    private CitizenPossessionClaimCaseService citizenPossessionClaimCaseService;
    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private OrganisationService organisationService;
    @Mock
    private FeatureToggleService featureToggleService;

    private CitizenClaimantEventAccess underTest;

    @BeforeEach
    void setUp() {
        underTest = new CitizenClaimantEventAccess(citizenPossessionClaimCaseService, pcsCaseService,
                                                   organisationService, featureToggleService);
    }

    @Test
    void shouldAllowTheCitizenWhoMadeTheClaimWhileThePrivateLandlordJourneyIsOn() {
        PcsCaseEntity citizenClaim = caseCreatedBy(creatorWithIdamId());
        when(citizenPossessionClaimCaseService.isCurrentUserClaimCreator(citizenClaim)).thenReturn(true);
        when(featureToggleService.isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM)).thenReturn(true);

        assertThat(underTest.refusal(citizenClaim, null)).isEmpty();
    }

    @Test
    void shouldRefuseTheCitizenWhoMadeTheClaimWhileThePrivateLandlordJourneyIsOff() {
        PcsCaseEntity citizenClaim = caseCreatedBy(creatorWithIdamId());
        when(citizenPossessionClaimCaseService.isCurrentUserClaimCreator(citizenClaim)).thenReturn(true);
        when(featureToggleService.isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM)).thenReturn(false);

        assertThat(underTest.refusal(citizenClaim, null)).contains(SERVICE_NOT_AVAILABLE);
    }

    @Test
    void shouldRefuseAUserOfTheOrganisationThatStartedTheClaimInManageCase() {
        PcsCaseEntity legalRepClaim = caseCreatedBy(creatorWithOrganisation(CLAIMANT_FIRM));

        assertThat(underTest.refusal(legalRepClaim, CLAIMANT_FIRM)).contains(CASE_ACCESS_DENIED);
        verifyNoInteractions(featureToggleService);
    }

    @Test
    void shouldLeaveACitizenDefendantToTheEventGrants() {
        PcsCaseEntity citizenClaim = caseCreatedBy(creatorWithIdamId());

        assertThat(underTest.refusal(citizenClaim, null)).isEmpty();
        verifyNoInteractions(featureToggleService);
    }

    @Test
    void shouldLeaveADefendantRepresentativeOfAnotherOrganisationToTheEventGrants() {
        PcsCaseEntity legalRepClaim = caseCreatedBy(creatorWithOrganisation(CLAIMANT_FIRM));

        assertThat(underTest.refusal(legalRepClaim, "DEFENDANT_FIRM")).isEmpty();
    }

    @Test
    void shouldReadTheCaseAndTheCurrentUsersOrganisationForACaseReference() {
        PcsCaseEntity legalRepClaim = caseCreatedBy(creatorWithOrganisation(CLAIMANT_FIRM));
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(legalRepClaim);
        when(organisationService.getOrganisationIdForCurrentUser()).thenReturn(CLAIMANT_FIRM);

        assertThat(underTest.refusal(CASE_REFERENCE)).contains(CASE_ACCESS_DENIED);
    }

    @Test
    void shouldThrowWhenRequiringAccessThatIsRefused() {
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(caseCreatedBy(creatorWithOrganisation(CLAIMANT_FIRM)));
        when(organisationService.getOrganisationIdForCurrentUser()).thenReturn(CLAIMANT_FIRM);

        assertThatThrownBy(() -> underTest.requireAllowed(CASE_REFERENCE))
            .isInstanceOf(CaseAccessException.class)
            .hasMessage(CASE_ACCESS_DENIED);
    }

    @Test
    void shouldNotThrowWhenRequiringAccessThatIsAllowed() {
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(caseCreatedBy(creatorWithIdamId()));

        assertThatNoException().isThrownBy(() -> underTest.requireAllowed(CASE_REFERENCE));
    }

    private static PartyEntity creatorWithIdamId() {
        PartyEntity creator = new PartyEntity();
        creator.setClaimCreator(true);
        creator.setIdamId("citizen-claimant");
        return creator;
    }

    private static PartyEntity creatorWithOrganisation(String organisationId) {
        PartyEntity creator = new PartyEntity();
        creator.setClaimCreator(true);
        creator.setOrganisationId(organisationId);
        return creator;
    }

    private static PcsCaseEntity caseCreatedBy(PartyEntity creator) {
        PcsCaseEntity pcsCaseEntity = new PcsCaseEntity();
        pcsCaseEntity.setCaseReference(CASE_REFERENCE);
        pcsCaseEntity.addParty(creator);
        return pcsCaseEntity;
    }
}
