package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimEligibility;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimHelpWithFees;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimSubmission;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenPossessionClaimCaseService.ClaimCreatorAccess;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.exception.DraftVersionConflictException;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenCreatePossessionClaim.SERVICE_NOT_AVAILABLE;
import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenMakePossessionClaim.CASE_ACCESS_DENIED;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.citizenMakePossessionClaim;
import static uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenPossessionClaimCaseService.PROPERTY_ADDRESS_REQUIRED;

@ExtendWith(MockitoExtension.class)
class CitizenPossessionClaimCaseServiceTest {

    private static final long CASE_REFERENCE = 1234L;
    private static final String POSTCODE = "SW1A 1AA";
    private static final AddressUK ADDRESS = AddressUK.builder()
        .addressLine1("1 Test Street").postTown("London").postCode(POSTCODE).build();
    private static final String USER_ID = "a7f3c1e2-0000-4000-8000-000000000001";

    @Mock
    private CitizenPropertyCheckService citizenPropertyCheckService;
    @Mock
    private PcsCaseRepository pcsCaseRepository;
    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private AddressMapper addressMapper;
    @Mock
    private DraftCaseDataService draftCaseDataService;
    @Mock
    private SecurityContextService securityContextService;
    @Mock
    private FeatureToggleService featureToggleService;
    @Captor
    private ArgumentCaptor<PcsCaseEntity> caseCaptor;
    @Captor
    private ArgumentCaptor<PCSCase> draftCaptor;

    private CitizenPossessionClaimCaseService underTest;

    @BeforeEach
    void setUp() {
        underTest = new CitizenPossessionClaimCaseService(citizenPropertyCheckService, pcsCaseRepository,
                                                          pcsCaseService, addressMapper, draftCaseDataService,
                                                          securityContextService, featureToggleService);
    }

    @Test
    void shouldCheckThePostcodeOfThePropertyAddress() {
        CitizenPropertyCheck accepted = CitizenPropertyCheck.accepted(LegislativeCountry.WALES);
        when(citizenPropertyCheckService.checkPostcode(POSTCODE, LegislativeCountry.WALES)).thenReturn(accepted);

        assertThat(underTest.checkProperty(ADDRESS, LegislativeCountry.WALES)).isEqualTo(accepted);
    }

    @Test
    void shouldRefuseAMissingAddress() {
        assertThat(underTest.checkProperty(null, null).refusal()).isEqualTo(PROPERTY_ADDRESS_REQUIRED);
        assertThat(underTest.checkProperty(AddressUK.builder().addressLine1("x").build(), null).refusal())
            .isEqualTo(PROPERTY_ADDRESS_REQUIRED);
        verifyNoInteractions(citizenPropertyCheckService);
    }

    @ParameterizedTest
    @EnumSource(value = LegislativeCountry.class, names = {"ENGLAND", "WALES"})
    void shouldCreateACaseOwnedByTheCitizenWithNoOrganisationInTheCheckedCountry(LegislativeCountry country) {
        AddressEntity addressEntity = new AddressEntity();
        when(addressMapper.toAddressEntityAndNormalise(ADDRESS)).thenReturn(addressEntity);
        when(securityContextService.getCurrentUserId()).thenReturn(USER_ID);
        CitizenClaimEligibility eligibility = CitizenClaimEligibility.builder()
            .claimantType(ClaimantType.PRIVATE_LANDLORD).build();
        CitizenClaimHelpWithFees helpWithFees = CitizenClaimHelpWithFees.builder().needHwf(VerticalYesNo.NO).build();

        underTest.createCase(CASE_REFERENCE, ADDRESS, eligibility, country, helpWithFees);

        verify(pcsCaseRepository).save(caseCaptor.capture());
        PcsCaseEntity created = caseCaptor.getValue();
        assertThat(created.getCaseReference()).isEqualTo(CASE_REFERENCE);
        assertThat(created.getLegislativeCountry()).isEqualTo(country);
        assertThat(created.getPropertyAddress()).isSameAs(addressEntity);
        assertThat(created.getParties()).singleElement().satisfies(party -> {
            assertThat(party.isClaimCreator()).isTrue();
            assertThat(party.getIdamId()).isEqualTo(USER_ID);
            assertThat(party.getOrganisationId()).isNull();
        });

        verify(draftCaseDataService).patchUnsubmittedEventData(eq(CASE_REFERENCE), draftCaptor.capture(),
                                                               eq(citizenMakePossessionClaim));
        assertThat(draftCaptor.getValue().getCitizenPossessionClaim().getEligibility())
            .isEqualTo(eligibility.toBuilder().legislativeCountry(country).build());
        assertThat(draftCaptor.getValue().getCitizenPossessionClaim().getPropertyAddress()).isEqualTo(ADDRESS);
        assertThat(draftCaptor.getValue().getCitizenPossessionClaim().getHelpWithFees()).isEqualTo(helpWithFees);
    }

    @Test
    void shouldRecogniseOnlyTheCitizenWhoCreatedTheCase() {
        PartyEntity creator = new PartyEntity();
        creator.setClaimCreator(true);
        creator.setIdamId(USER_ID);
        PcsCaseEntity caseEntity = new PcsCaseEntity();
        caseEntity.addParty(creator);

        when(securityContextService.getCurrentUserId()).thenReturn(USER_ID);
        assertThat(underTest.isCurrentUserClaimCreator(caseEntity)).isTrue();

        when(securityContextService.getCurrentUserId()).thenReturn("someone-else");
        assertThat(underTest.isCurrentUserClaimCreator(caseEntity)).isFalse();
        verifyNoInteractions(pcsCaseService);
    }

    @Test
    void shouldRefuseAccessWhenTheFeatureIsOffWithoutLoadingTheCase() {
        when(featureToggleService.isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM)).thenReturn(false);

        ClaimCreatorAccess access = underTest.accessAsClaimCreator(CASE_REFERENCE);

        assertThat(access.isRefused()).isTrue();
        assertThat(access.error()).isEqualTo(SERVICE_NOT_AVAILABLE);
        verifyNoInteractions(pcsCaseService);
    }

    @Test
    void shouldRefuseAccessToSomeoneOtherThanTheClaimCreator() {
        PartyEntity creator = new PartyEntity();
        creator.setClaimCreator(true);
        creator.setIdamId(USER_ID);
        PcsCaseEntity caseEntity = new PcsCaseEntity();
        caseEntity.addParty(creator);
        when(featureToggleService.isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM)).thenReturn(true);
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(caseEntity);
        when(securityContextService.getCurrentUserId()).thenReturn("someone-else");

        ClaimCreatorAccess access = underTest.accessAsClaimCreator(CASE_REFERENCE);

        assertThat(access.isRefused()).isTrue();
        assertThat(access.error()).isEqualTo(CASE_ACCESS_DENIED);
    }

    @Test
    void shouldGiveTheCaseToTheClaimCreator() {
        PartyEntity creator = new PartyEntity();
        creator.setClaimCreator(true);
        creator.setIdamId(USER_ID);
        PcsCaseEntity caseEntity = new PcsCaseEntity();
        caseEntity.addParty(creator);
        when(featureToggleService.isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM)).thenReturn(true);
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(caseEntity);
        when(securityContextService.getCurrentUserId()).thenReturn(USER_ID);

        ClaimCreatorAccess access = underTest.accessAsClaimCreator(CASE_REFERENCE);

        assertThat(access.isRefused()).isFalse();
        assertThat(access.pcsCase()).isSameAs(caseEntity);
    }

    @Test
    void shouldInitialiseAnEmptyDraftWhenThereIsNoneAndGiveItTheCaseAddress() {
        PcsCaseEntity caseEntity = caseWithAddress();
        CitizenPossessionClaim created = CitizenPossessionClaim.builder().draftVersion(0L).build();
        when(draftCaseDataService.getUnsubmittedCaseData(CASE_REFERENCE, citizenMakePossessionClaim))
            .thenReturn(Optional.empty())
            .thenReturn(Optional.of(PCSCase.builder().citizenPossessionClaim(created).build()));

        CitizenPossessionClaim claim = underTest.loadOrInitialiseDraft(caseEntity);

        assertThat(claim.getDraftVersion()).isZero();
        assertThat(claim.getPropertyAddress()).isEqualTo(ADDRESS);
        verify(draftCaseDataService).patchUnsubmittedEventData(eq(CASE_REFERENCE), any(PCSCase.class),
                                                               eq(citizenMakePossessionClaim));
    }

    @Test
    void shouldGiveASavedDraftTheCaseAddressNotTheOneItWasSavedWith() {
        PcsCaseEntity caseEntity = caseWithAddress();
        CitizenPossessionClaim saved = CitizenPossessionClaim.builder()
            .propertyAddress(AddressUK.builder().addressLine1("9 Moved Street").build())
            .build();
        when(draftCaseDataService.getUnsubmittedCaseData(CASE_REFERENCE, citizenMakePossessionClaim))
            .thenReturn(Optional.of(PCSCase.builder().citizenPossessionClaim(saved).build()));

        assertThat(underTest.loadOrInitialiseDraft(caseEntity).getPropertyAddress()).isEqualTo(ADDRESS);
    }

    @Test
    void shouldGiveASavedDraftTheCaseCountryNotTheOneItWasSavedWith() {
        PcsCaseEntity caseEntity = caseWithAddress();
        caseEntity.setLegislativeCountry(LegislativeCountry.WALES);
        CitizenPossessionClaim saved = CitizenPossessionClaim.builder()
            .eligibility(CitizenClaimEligibility.builder()
                             .claimantType(ClaimantType.PRIVATE_LANDLORD)
                             .legislativeCountry(LegislativeCountry.ENGLAND)
                             .build())
            .build();
        when(draftCaseDataService.getUnsubmittedCaseData(CASE_REFERENCE, citizenMakePossessionClaim))
            .thenReturn(Optional.of(PCSCase.builder().citizenPossessionClaim(saved).build()));

        CitizenClaimEligibility eligibility = underTest.loadOrInitialiseDraft(caseEntity).getEligibility();

        assertThat(eligibility.getLegislativeCountry()).isEqualTo(LegislativeCountry.WALES);
        assertThat(eligibility.getClaimantType()).isEqualTo(ClaimantType.PRIVATE_LANDLORD);
    }

    @Test
    void shouldReplaceAnExistingDraftCheckingTheVersionAndDroppingServerOwnedFields() {
        CitizenPossessionClaim claim = CitizenPossessionClaim.builder()
            .propertyAddress(ADDRESS)
            .draftVersion(3L)
            .submission(CitizenClaimSubmission.builder()
                            .statementOfTruthAgreed(VerticalYesNo.YES)
                            .serviceRequestReference("forged")
                            .feeAmount(BigDecimal.TEN)
                            .paymentStatus("PAID")
                            .helpWithFeesReference("HWF-FOR-GED")
                            .build())
            .build();
        when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, citizenMakePossessionClaim))
            .thenReturn(true);
        when(draftCaseDataService.saveUnsubmittedEventData(eq(CASE_REFERENCE), any(PCSCase.class),
                                                           eq(citizenMakePossessionClaim), eq(3L)))
            .thenReturn(4L);

        Long savedVersion = underTest.saveDraft(CASE_REFERENCE, claim);

        assertThat(savedVersion).isEqualTo(4L);
        verify(draftCaseDataService).saveUnsubmittedEventData(eq(CASE_REFERENCE), draftCaptor.capture(),
                                                              eq(citizenMakePossessionClaim), eq(3L));
        CitizenPossessionClaim stored = draftCaptor.getValue().getCitizenPossessionClaim();
        assertThat(stored.getPropertyAddress()).isNull();
        assertThat(stored.getDraftVersion()).isNull();
        assertThat(stored.getSubmission().getStatementOfTruthAgreed()).isEqualTo(VerticalYesNo.YES);
        assertThat(stored.getSubmission().getServiceRequestReference()).isNull();
        assertThat(stored.getSubmission().getFeeAmount()).isNull();
        assertThat(stored.getSubmission().getPaymentStatus()).isNull();
        assertThat(stored.getSubmission().getHelpWithFeesReference()).isNull();
        verify(draftCaseDataService, never()).patchUnsubmittedEventData(any(Long.class), any(), any());
    }

    @Test
    void shouldKeepTheConfirmedSectionsTheFrontendSent() {
        CitizenPossessionClaim claim = CitizenPossessionClaim.builder()
            .draftVersion(3L)
            .confirmedSections(Set.of(CitizenClaimSection.CLAIMANT, CitizenClaimSection.TENANCY))
            .build();

        assertThat(CitizenPossessionClaimCaseService.withoutServerOwnedFields(claim).getConfirmedSections())
            .containsExactlyInAnyOrder(CitizenClaimSection.CLAIMANT, CitizenClaimSection.TENANCY);
    }

    @Test
    void shouldSaveAnEmptiedConfirmedSectionsAsEmptyRatherThanLeavingItUnchanged() {
        CitizenPossessionClaim claim = CitizenPossessionClaim.builder()
            .draftVersion(3L)
            .confirmedSections(Set.of())
            .build();
        when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, citizenMakePossessionClaim))
            .thenReturn(true);

        underTest.saveDraft(CASE_REFERENCE, claim);

        verify(draftCaseDataService).saveUnsubmittedEventData(eq(CASE_REFERENCE), draftCaptor.capture(),
                                                              eq(citizenMakePossessionClaim), eq(3L));
        assertThat(draftCaptor.getValue().getCitizenPossessionClaim().getConfirmedSections())
            .isNotNull()
            .isEmpty();
    }

    @Test
    void shouldPassAStaleVersionConflictBackToTheCaller() {
        when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, citizenMakePossessionClaim))
            .thenReturn(true);
        when(draftCaseDataService.saveUnsubmittedEventData(eq(CASE_REFERENCE), any(PCSCase.class),
                                                           eq(citizenMakePossessionClaim), eq(2L)))
            .thenThrow(new DraftVersionConflictException(CASE_REFERENCE, 2L, 3L));

        CitizenPossessionClaim stale = CitizenPossessionClaim.builder().draftVersion(2L).build();
        assertThatThrownBy(() -> underTest.saveDraft(CASE_REFERENCE, stale))
            .isInstanceOf(DraftVersionConflictException.class);
    }

    private PcsCaseEntity caseWithAddress() {
        AddressEntity addressEntity = new AddressEntity();
        PcsCaseEntity caseEntity = new PcsCaseEntity();
        caseEntity.setCaseReference(CASE_REFERENCE);
        caseEntity.setPropertyAddress(addressEntity);
        when(addressMapper.toAddressUK(addressEntity)).thenReturn(ADDRESS);
        return caseEntity;
    }

}
