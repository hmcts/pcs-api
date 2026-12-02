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
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimEligibility;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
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
    private AddressMapper addressMapper;
    @Mock
    private DraftCaseDataService draftCaseDataService;
    @Mock
    private SecurityContextService securityContextService;
    @Captor
    private ArgumentCaptor<PcsCaseEntity> caseCaptor;
    @Captor
    private ArgumentCaptor<PCSCase> draftCaptor;

    private CitizenPossessionClaimCaseService underTest;

    @BeforeEach
    void setUp() {
        underTest = new CitizenPossessionClaimCaseService(citizenPropertyCheckService, pcsCaseRepository,
                                                          addressMapper, draftCaseDataService,
                                                          securityContextService);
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

        underTest.createCase(CASE_REFERENCE, ADDRESS, eligibility, country);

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
    }

}
