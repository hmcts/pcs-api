package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.exception.CaseAccessException;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;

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

    @Mock
    private CitizenPossessionClaimCaseService citizenPossessionClaimCaseService;
    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private FeatureToggleService featureToggleService;
    @Mock
    private SecurityContextService securityContextService;
    @Mock
    private OrganisationService organisationService;

    private CitizenClaimantEventAccess underTest;

    @BeforeEach
    void setUp() {
        underTest = new CitizenClaimantEventAccess(citizenPossessionClaimCaseService, pcsCaseService,
                                                   featureToggleService, securityContextService,
                                                   organisationService);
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
    void shouldLeaveADefendantToTheEventGrants() {
        PcsCaseEntity citizenClaim = citizenClaim();
        when(securityContextService.getCurrentUserId()).thenReturn("a-defendant");
        when(citizenPossessionClaimCaseService.isCurrentUserClaimCreator(citizenClaim)).thenReturn(false);

        assertThat(underTest.refusal(citizenClaim)).isEmpty();
        verifyNoInteractions(featureToggleService);
    }


    @Test
    void shouldRefuseTheLegalRepresentativeWhoMadeTheirClientsClaim() {
        PcsCaseEntity legalRepClaim = legalRepClaim();
        when(securityContextService.getCurrentUserId()).thenReturn("solicitor");
        when(organisationService.getOrganisationIdForCurrentUser()).thenReturn("CLAIMANT_FIRM");

        assertThat(underTest.refusal(legalRepClaim)).contains(CASE_ACCESS_DENIED);
        verifyNoInteractions(featureToggleService);
    }

    @Test
    void shouldRefuseAClaimantSolicitorOnTheMainClaim() {
        PcsCaseEntity legalRepClaim = legalRepClaim();
        PartyEntity claimant = new PartyEntity();
        claimant.setOrganisationId("NEW_FIRM");
        ClaimEntity mainClaim = ClaimEntity.builder().build();
        mainClaim.addParty(claimant, PartyRole.CLAIMANT);
        legalRepClaim.addClaim(mainClaim);
        when(securityContextService.getCurrentUserId()).thenReturn("new-solicitor");
        when(organisationService.getOrganisationIdForCurrentUser()).thenReturn("NEW_FIRM");

        assertThat(underTest.refusal(legalRepClaim)).contains(CASE_ACCESS_DENIED);
    }

    @Test
    void shouldLeaveADefendantSolicitorOnALegalRepresentativeClaimToTheEventGrants() {
        PcsCaseEntity legalRepClaim = legalRepClaim();
        when(securityContextService.getCurrentUserId()).thenReturn("defendant-solicitor");
        when(organisationService.getOrganisationIdForCurrentUser()).thenReturn("DEFENDANT_FIRM");

        assertThat(underTest.refusal(legalRepClaim)).isEmpty();
    }

    @Test
    void shouldRefuseAUserWhoseIdamIdIsOnTheClaimantPartyOfAClaimWithAnOrganisation() {
        PcsCaseEntity legalRepClaim = legalRepClaim();
        legalRepClaim.getParties().iterator().next().setIdamId("solicitor");
        when(securityContextService.getCurrentUserId()).thenReturn("solicitor");

        assertThat(underTest.refusal(legalRepClaim)).contains(CASE_ACCESS_DENIED);
        verifyNoInteractions(featureToggleService);
    }

    @Test
    void shouldLeaveACitizenDefendantOnALegalRepresentativeClaimToTheEventGrants() {
        PcsCaseEntity legalRepClaim = legalRepClaimWithDefendant("citizen-defendant");
        when(securityContextService.getCurrentUserId()).thenReturn("citizen-defendant");

        assertThat(underTest.refusal(legalRepClaim)).isEmpty();
        verifyNoInteractions(featureToggleService, organisationService);
    }

    @Test
    void shouldNotMatchTheClaimantOrganisationForACitizenWhoseOrganisationLooksUpAsTheClaimants() {
        PcsCaseEntity legalRepClaim = legalRepClaimWithDefendant("someone-else");
        when(securityContextService.getCurrentUserId()).thenReturn("citizen-user");
        when(securityContextService.getCurrentUserDetails())
            .thenReturn(UserInfo.builder().uid("citizen-user").roles(List.of("citizen")).build());

        assertThat(underTest.refusal(legalRepClaim)).isEmpty();
        verifyNoInteractions(organisationService);
    }

    @Test
    void shouldTreatAMissingOrganisationAsNoMatch() {
        PcsCaseEntity legalRepClaim = legalRepClaim();
        when(securityContextService.getCurrentUserId()).thenReturn("someone");
        when(organisationService.getOrganisationIdForCurrentUser()).thenReturn(null);

        assertThat(underTest.refusal(legalRepClaim)).isEmpty();
    }

    @Test
    void shouldTreatAPartyWithNoOrganisationAsNoMatch() {
        PcsCaseEntity citizenClaimWithNoOrganisation = citizenClaim();
        when(securityContextService.getCurrentUserId()).thenReturn("someone");
        when(citizenPossessionClaimCaseService.isCurrentUserClaimCreator(citizenClaimWithNoOrganisation))
            .thenReturn(false);

        assertThat(underTest.refusal(citizenClaimWithNoOrganisation)).isEmpty();
        verifyNoInteractions(organisationService);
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

    private static PcsCaseEntity legalRepClaim() {
        PartyEntity creator = new PartyEntity();
        creator.setClaimCreator(true);
        creator.setOrganisationId("CLAIMANT_FIRM");
        PcsCaseEntity pcsCaseEntity = new PcsCaseEntity();
        pcsCaseEntity.setCaseReference(CASE_REFERENCE);
        pcsCaseEntity.addParty(creator);
        return pcsCaseEntity;
    }

    private static PcsCaseEntity legalRepClaimWithDefendant(String defendantIdamId) {
        PcsCaseEntity pcsCaseEntity = legalRepClaim();
        PartyEntity defendant = new PartyEntity();
        defendant.setIdamId(defendantIdamId);
        ClaimEntity mainClaim = ClaimEntity.builder().build();
        mainClaim.addParty(defendant, PartyRole.DEFENDANT);
        pcsCaseEntity.addClaim(mainClaim);
        return pcsCaseEntity;
    }
}
