package uk.gov.hmcts.reform.pcs.ccd.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimMadeFor;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantContactPreferences;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantInformation;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.UnderlesseeMortgageeDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ContactPreferencesEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.repository.PartyRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.ccd.util.PostcodeValidator;
import uk.gov.hmcts.reform.pcs.reference.dto.OrganisationDetailsResponse;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.exception.PartyNotFoundException;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.AssertionsForClassTypes.catchThrowable;
import static org.junit.jupiter.params.ParameterizedTest.ARGUMENT_SET_NAME_PLACEHOLDER;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mock.Strictness.LENIENT;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.util.ListValueUtils.wrapListItems;

@ExtendWith(MockitoExtension.class)
class PartyServiceTest {

    private static final long CASE_REFERENCE = 1234L;
    private static final String ORG_ID = "org124";

    @Mock
    private PartyRepository partyRepository;
    @Mock
    private AddressMapper addressMapper;
    @Mock
    private OrganisationService organisationService;
    @Mock
    private FeatureToggleService featureToggleService;
    @Mock
    private PostcodeValidator postcodeValidator;
    @Mock(strictness = LENIENT)
    private PCSCase pcsCase;
    @Mock
    private PcsCaseEntity pcsCaseEntity;
    @Mock
    private ClaimEntity claimEntity;
    @Captor
    private ArgumentCaptor<PartyEntity> partyEntityCaptor;
    @Captor
    private ArgumentCaptor<List<PartyEntity>> partyEntityListCaptor;

    private PartyService underTest;

    @BeforeEach
    void setUp() {
        var orgDetails = OrganisationDetailsResponse.builder()
            .organisationIdentifier(ORG_ID)
            .organisationProfileIds(List.of("SOLICITOR_PROFILE"))
            .build();
        lenient().when(organisationService.getOrganisationDetailsForCurrentUser()).thenReturn(orgDetails);
        lenient().when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)).thenReturn(true);
        underTest = new PartyService(partyRepository, addressMapper, organisationService,
                                     featureToggleService, postcodeValidator);
    }

    @Nested
    @DisplayName("Get Party")
    class GetPartyTests {

        @Test
        void shouldGetPartyEntityByEntityId() {
            // Given
            UUID entityId = UUID.randomUUID();

            PartyEntity expectedPartyEntity = mock(PartyEntity.class);
            when(partyRepository.queryPartyById(entityId, CASE_REFERENCE))
                .thenReturn(Optional.of(expectedPartyEntity));

            // When
            PartyEntity actualPartyEntity = underTest.getPartyEntityByEntityId(entityId, CASE_REFERENCE);

            // Then
            assertThat(actualPartyEntity).isEqualTo(expectedPartyEntity);
        }

        @Test
        void shouldThrowExceptionWhenNoPartyEntityByEntityId() {
            // Given
            UUID entityId = UUID.randomUUID();

            when(partyRepository.queryPartyById(entityId, CASE_REFERENCE)).thenReturn(Optional.empty());

            // When
            Throwable throwable = catchThrowable(() -> underTest.getPartyEntityByEntityId(entityId, CASE_REFERENCE));

            // Then
            assertThat(throwable)
                .isInstanceOf(PartyNotFoundException.class);
        }

        @Test
        void shouldGetPartyEntityByIdamId() {
            // Given
            String idamId = UUID.randomUUID().toString();

            PartyEntity expectedPartyEntity = mock(PartyEntity.class);
            when(partyRepository.queryPartyByIdamId(idamId, CASE_REFERENCE))
                .thenReturn(Optional.of(expectedPartyEntity));

            // When
            PartyEntity actualPartyEntity = underTest.getPartyEntityByIdamId(idamId, CASE_REFERENCE);

            // Then
            assertThat(actualPartyEntity).isEqualTo(expectedPartyEntity);
        }

        @Test
        void shouldThrowExceptionWhenNoPartyEntityByIdamId() {
            // Given
            String idamId = UUID.randomUUID().toString();

            when(partyRepository.queryPartyByIdamId(idamId, CASE_REFERENCE)).thenReturn(Optional.empty());

            // When
            Throwable throwable = catchThrowable(() -> underTest.getPartyEntityByIdamId(idamId, CASE_REFERENCE));

            // Then
            assertThat(throwable)
                .isInstanceOf(PartyNotFoundException.class)
                .hasMessage("No party found for IDAM ID: " + idamId + " and case reference: " + CASE_REFERENCE);

        }

        @Test
        void shouldGetPartyEntityById() {
            // Given
            UUID id = UUID.randomUUID();
            long caseReference = 1234L;

            PartyEntity expectedPartyEntity = mock(PartyEntity.class);
            when(partyRepository.findByIdAndPcsCaseCaseReference(id, caseReference))
                .thenReturn(Optional.of(expectedPartyEntity));

            // When
            PartyEntity actualPartyEntity = underTest.getPartyEntityById(id, caseReference);

            // Then
            assertThat(actualPartyEntity).isEqualTo(expectedPartyEntity);
        }

        @Test
        void shouldThrowExceptionWhenNoPartyEntityById() {
            // Given
            UUID id = UUID.randomUUID();
            long caseReference = 1234L;

            when(partyRepository.findByIdAndPcsCaseCaseReference(id, caseReference)).thenReturn(Optional.empty());

            // When
            Throwable throwable = catchThrowable(() -> underTest.getPartyEntityById(id, caseReference));

            // Then
            assertThat(throwable)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("No party found for party ID: " + id + " and case reference: " + caseReference);
        }

        @ParameterizedTest
        @ValueSource(booleans = {true, false})
        void shouldCheckPartyIsActive(boolean removed) {
            PartyEntity partyEntity = PartyEntity.builder()
                .removed(removed)
                .build();

            assertThat(underTest.isActive(partyEntity)).isEqualTo(!removed);
        }

        @Test
        void shouldGetPrimaryClaimantParty() {
            // Given
            PartyEntity claimant1 = mock(PartyEntity.class);
            PartyEntity claimant2 = mock(PartyEntity.class);
            PartyEntity defendant1 = mock(PartyEntity.class);
            PartyEntity defendant2 = mock(PartyEntity.class);

            when(pcsCaseEntity.getClaims()).thenReturn(List.of(claimEntity));
            when(claimEntity.getClaimParties()).thenReturn(List.of(
                ClaimPartyEntity.builder().party(claimant1).role(PartyRole.CLAIMANT).build(),
                ClaimPartyEntity.builder().party(claimant2).role(PartyRole.CLAIMANT).build(),
                ClaimPartyEntity.builder().party(defendant1).role(PartyRole.DEFENDANT).build(),
                ClaimPartyEntity.builder().party(defendant2).role(PartyRole.DEFENDANT).build()
            ));

            // When
            PartyEntity primaryClaimantPartyEntity = underTest.getPrimaryClaimantPartyEntity(pcsCaseEntity);

            // Then
            assertThat(primaryClaimantPartyEntity).isEqualTo(claimant1);
        }

        @Test
        void shouldThrowExceptionWhenNoPrimaryClaimantParty() {
            // Given
            PartyEntity defendant1 = mock(PartyEntity.class);

            when(pcsCaseEntity.getClaims()).thenReturn(List.of(claimEntity));
            when(claimEntity.getClaimParties()).thenReturn(List.of(
                ClaimPartyEntity.builder().party(defendant1).role(PartyRole.DEFENDANT).build()
            ));

            // When
            Throwable throwable = catchThrowable(() -> underTest.getPrimaryClaimantPartyEntity(pcsCaseEntity));

            // Then
            assertThat(throwable)
                .isInstanceOf(PartyNotFoundException.class);
        }

        @Test
        void shouldGetPrimaryDefendantParty() {
            // Given
            PartyEntity claimant1 = mock(PartyEntity.class);
            PartyEntity claimant2 = mock(PartyEntity.class);
            PartyEntity defendant1 = mock(PartyEntity.class);
            PartyEntity defendant2 = mock(PartyEntity.class);

            ClaimPartyEntity.builder().party(claimant1).role(PartyRole.CLAIMANT).build();

            when(pcsCaseEntity.getClaims()).thenReturn(List.of(claimEntity));
            when(claimEntity.getClaimParties()).thenReturn(List.of(
                ClaimPartyEntity.builder().party(claimant1).role(PartyRole.CLAIMANT).build(),
                ClaimPartyEntity.builder().party(claimant2).role(PartyRole.CLAIMANT).build(),
                ClaimPartyEntity.builder().party(defendant1).role(PartyRole.DEFENDANT).build(),
                ClaimPartyEntity.builder().party(defendant2).role(PartyRole.DEFENDANT).build()
            ));

            // When
            PartyEntity primaryDefendantPartyEntity = underTest.getPrimaryDefendantPartyEntity(pcsCaseEntity);

            // Then
            assertThat(primaryDefendantPartyEntity).isEqualTo(defendant1);
        }

        @Test
        void shouldThrowExceptionWhenNoPrimaryDefendantParty() {
            // Given
            PartyEntity clamaint1 = mock(PartyEntity.class);

            when(pcsCaseEntity.getClaims()).thenReturn(List.of(claimEntity));
            when(claimEntity.getClaimParties()).thenReturn(List.of(
                ClaimPartyEntity.builder().party(clamaint1).role(PartyRole.CLAIMANT).build()
            ));

            // When
            Throwable throwable = catchThrowable(() -> underTest.getPrimaryDefendantPartyEntity(pcsCaseEntity));

            // Then
            assertThat(throwable)
                .isInstanceOf(PartyNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("Get Party Role")
    class GetPartyRoleTests {

        @Test
        void shouldReturnPartyRole() {
            // Given
            PartyEntity partyEntity = PartyEntity.builder()
                .id(UUID.randomUUID())
                .pcsCase(pcsCaseEntity)
                .build();

            PartyEntity differentPartyEntity = PartyEntity.builder()
                .id(UUID.randomUUID())
                .pcsCase(pcsCaseEntity)
                .build();

            when(pcsCaseEntity.getClaims()).thenReturn(List.of(claimEntity));
            when(claimEntity.getClaimParties()).thenReturn(List.of(
                ClaimPartyEntity.builder().party(differentPartyEntity).role(PartyRole.DEFENDANT).build(),
                ClaimPartyEntity.builder().party(partyEntity).role(PartyRole.CLAIMANT).build()
            ));

            // When
            PartyRole partyRole = underTest.getPartyRole(partyEntity);

            // Then
            assertThat(partyRole).isEqualTo(PartyRole.CLAIMANT);
        }

        @Test
        void shouldThrowExceptionIfPartyNotFoundOnMainClaim() {
            // Given
            PartyEntity partyEntity = PartyEntity.builder()
                .id(UUID.randomUUID())
                .pcsCase(pcsCaseEntity)
                .build();

            PartyEntity differentPartyEntity = PartyEntity.builder()
                .id(UUID.randomUUID())
                .pcsCase(pcsCaseEntity)
                .build();

            when(pcsCaseEntity.getClaims()).thenReturn(List.of(claimEntity));
            when(claimEntity.getClaimParties()).thenReturn(List.of(
                ClaimPartyEntity.builder().party(differentPartyEntity).role(PartyRole.DEFENDANT).build()
            ));

            // When
            Throwable throwable = catchThrowable(() -> underTest.getPartyRole(partyEntity));

            // Then
            assertThat(throwable).isInstanceOf(PartyNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("Get Party Name")
    class GetPartyNameTests {

        @Test
        void shouldReturnPersonUnknownWhenNameNotKnown() {
            // Given
            PartyEntity partyEntity = PartyEntity.builder()
                .nameKnown(VerticalYesNo.NO)
                .orgName("Org name")
                .firstName("First name")
                .lastName("Last name")
                .build();

            // When
            String partyName = underTest.getPartyName(partyEntity);

            // Then
            assertThat(partyName).isEqualTo("Person unknown");
        }

        @Test
        void shouldReturnOrgNameWhenSet() {
            // Given
            PartyEntity partyEntity = PartyEntity.builder()
                .orgName("Org name")
                .firstName("First name")
                .lastName("Last name")
                .build();

            // When
            String partyName = underTest.getPartyName(partyEntity);

            // Then
            assertThat(partyName).isEqualTo("Org name");
        }

        @Test
        void shouldReturnFirstAndLastNamesWhenOrgNameNotSet() {
            // Given
            PartyEntity partyEntity = PartyEntity.builder()
                .firstName("First name")
                .lastName("Last name")
                .build();

            // When
            String partyName = underTest.getPartyName(partyEntity);

            // Then
            assertThat(partyName).isEqualTo("First name Last name");
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = { "", " "})
        void shouldReturnFirstNameOnlyWhenLastNameIsBlank(String lastName) {
            // Given
            PartyEntity partyEntity = PartyEntity.builder()
                .firstName("First name")
                .lastName(lastName)
                .build();

            // When
            String partyName = underTest.getPartyName(partyEntity);

            // Then
            assertThat(partyName).isEqualTo("First name");
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = { "", " "})
        void shouldReturnLastNameOnlyWhenFirstNameIsBlank(String firstName) {
            // Given
            PartyEntity partyEntity = PartyEntity.builder()
                .firstName(firstName)
                .lastName("Last name")
                .build();

            // When
            String partyName = underTest.getPartyName(partyEntity);

            // Then
            assertThat(partyName).isEqualTo("Last name");
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = { "", " "})
        void shouldReturnPersonUnknownWhenBothNamesBlank(String name) {
            // Given
            PartyEntity partyEntity = PartyEntity.builder()
                .firstName(name)
                .lastName(name)
                .build();

            // When
            String partyName = underTest.getPartyName(partyEntity);

            // Then
            assertThat(partyName).isEqualTo("Person unknown");
        }

        @Test
        void shouldGetPrimaryClaimantParty() {
            // Given
            PartyEntity claimant1 = mock(PartyEntity.class);
            PartyEntity claimant2 = mock(PartyEntity.class);
            PartyEntity defendant1 = mock(PartyEntity.class);
            PartyEntity defendant2 = mock(PartyEntity.class);

            when(pcsCaseEntity.getClaims()).thenReturn(List.of(claimEntity));
            when(claimEntity.getClaimParties()).thenReturn(List.of(
                ClaimPartyEntity.builder().party(claimant1).role(PartyRole.CLAIMANT).build(),
                ClaimPartyEntity.builder().party(claimant2).role(PartyRole.CLAIMANT).build(),
                ClaimPartyEntity.builder().party(defendant1).role(PartyRole.DEFENDANT).build(),
                ClaimPartyEntity.builder().party(defendant2).role(PartyRole.DEFENDANT).build()
            ));

            // When
            PartyEntity primaryClaimantPartyEntity = underTest.getPrimaryClaimantPartyEntity(pcsCaseEntity);

            // Then
            assertThat(primaryClaimantPartyEntity).isEqualTo(claimant1);
        }

        @Test
        void shouldThrowExceptionWhenNoPrimaryClaimantParty() {
            // Given
            PartyEntity defendant1 = mock(PartyEntity.class);

            when(pcsCaseEntity.getClaims()).thenReturn(List.of(claimEntity));
            when(claimEntity.getClaimParties()).thenReturn(List.of(
                ClaimPartyEntity.builder().party(defendant1).role(PartyRole.DEFENDANT).build()
            ));

            // When
            Throwable throwable = catchThrowable(() -> underTest.getPrimaryClaimantPartyEntity(pcsCaseEntity));

            // Then
            assertThat(throwable)
                .isInstanceOf(PartyNotFoundException.class);
        }

        @Test
        void shouldGetPrimaryDefendantParty() {
            // Given
            PartyEntity claimant1 = mock(PartyEntity.class);
            PartyEntity claimant2 = mock(PartyEntity.class);
            PartyEntity defendant1 = mock(PartyEntity.class);
            PartyEntity defendant2 = mock(PartyEntity.class);

            ClaimPartyEntity.builder().party(claimant1).role(PartyRole.CLAIMANT).build();

            when(pcsCaseEntity.getClaims()).thenReturn(List.of(claimEntity));
            when(claimEntity.getClaimParties()).thenReturn(List.of(
                ClaimPartyEntity.builder().party(claimant1).role(PartyRole.CLAIMANT).build(),
                ClaimPartyEntity.builder().party(claimant2).role(PartyRole.CLAIMANT).build(),
                ClaimPartyEntity.builder().party(defendant1).role(PartyRole.DEFENDANT).build(),
                ClaimPartyEntity.builder().party(defendant2).role(PartyRole.DEFENDANT).build()
            ));

            // When
            PartyEntity primaryDefendantPartyEntity = underTest.getPrimaryDefendantPartyEntity(pcsCaseEntity);

            // Then
            assertThat(primaryDefendantPartyEntity).isEqualTo(defendant1);
        }

        @Test
        void shouldThrowExceptionWhenNoPrimaryDefendantParty() {
            // Given
            PartyEntity clamaint1 = mock(PartyEntity.class);

            when(pcsCaseEntity.getClaims()).thenReturn(List.of(claimEntity));
            when(claimEntity.getClaimParties()).thenReturn(List.of(
                ClaimPartyEntity.builder().party(clamaint1).role(PartyRole.CLAIMANT).build()
            ));

            // When
            Throwable throwable = catchThrowable(() -> underTest.getPrimaryDefendantPartyEntity(pcsCaseEntity));

            // Then
            assertThat(throwable)
                .isInstanceOf(PartyNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("Get Party Label")
    class GetPartyLabelTests {
        @ParameterizedTest
        @MethodSource("partyLabelScenarios")
        void shouldGetPartyLabels(PartyRole partyRole, int rank, String expectedPartyLabel) {
            // Given
            UUID partyId = UUID.randomUUID();
            PartyEntity party = PartyEntity.builder().id(partyId).build();
            PartyEntity otherParty1 = PartyEntity.builder().id(UUID.randomUUID()).build();
            PartyEntity otherParty2 = PartyEntity.builder().id(UUID.randomUUID()).build();
            PartyEntity otherParty3 = PartyEntity.builder().id(UUID.randomUUID()).build();

            when(claimEntity.getClaimParties()).thenReturn(List.of(
                ClaimPartyEntity.builder().party(otherParty1).role(PartyRole.CLAIMANT).rank(1).build(),
                ClaimPartyEntity.builder().party(party).role(partyRole).rank(rank).build(),
                ClaimPartyEntity.builder().party(otherParty2).role(PartyRole.DEFENDANT).rank(1).build(),
                ClaimPartyEntity.builder().party(otherParty3).role(PartyRole.UNDERLESSEE_OR_MORTGAGEE).rank(1).build()
            ));

            // When
            String claimantPartyLabel = underTest.getPartyLabel(claimEntity, partyId);

            // Then
            assertThat(claimantPartyLabel).isEqualTo(expectedPartyLabel);
        }

        @Test
        void shouldThrowExceptionGettingPartyLabelForUnknownParty() {
            // Given
            UUID unknoenPartyId = UUID.randomUUID();
            PartyEntity otherParty1 = PartyEntity.builder().id(UUID.randomUUID()).build();
            PartyEntity otherParty2 = PartyEntity.builder().id(UUID.randomUUID()).build();
            PartyEntity otherParty3 = PartyEntity.builder().id(UUID.randomUUID()).build();

            when(claimEntity.getClaimParties()).thenReturn(List.of(
                ClaimPartyEntity.builder().party(otherParty1).role(PartyRole.CLAIMANT).rank(1).build(),
                ClaimPartyEntity.builder().party(otherParty2).role(PartyRole.DEFENDANT).rank(1).build(),
                ClaimPartyEntity.builder().party(otherParty3).role(PartyRole.UNDERLESSEE_OR_MORTGAGEE).rank(1).build()
            ));

            // When
            Throwable throwable = catchThrowable(() -> underTest.getPartyLabel(claimEntity, unknoenPartyId));

            // Then
            assertThat(throwable).isInstanceOf(PartyNotFoundException.class);
        }

        private static Stream<Arguments> partyLabelScenarios() {
            return Stream.of(
                // Role, rank, expected party label
                arguments(PartyRole.CLAIMANT, 3, "Claimant 3"),
                arguments(PartyRole.DEFENDANT, 8, "Defendant 8"),
                arguments(PartyRole.UNDERLESSEE_OR_MORTGAGEE, 2, null)
            );
        }
    }

    @Nested
    @DisplayName("Claimant tests")
    class ClaimantTests {

        @BeforeEach
        void setUp() {
            stubPlaceholderDefendant();
        }

        private void stubPlaceholderDefendant() {
            DefendantDetails defendantDetails = mock(DefendantDetails.class);
            when(pcsCase.getDefendant1()).thenReturn(defendantDetails);
        }

        @Test
        void shouldThrowExceptionForNullClaimant() {
            // Given
            when(pcsCase.getClaimantInformation()).thenReturn(null);

            // When
            Throwable throwable = catchThrowable(() -> underTest
                .createAllParties(pcsCase, pcsCaseEntity, claimEntity));

            // Then
            assertThat(throwable)
                .isInstanceOf(NullPointerException.class)
                .hasMessage("Claimant must be provided");
        }

        @Test
        void shouldRejectAClientClaimWithoutClientClaimantDetails() {
            when(pcsCase.getClaimMadeFor()).thenReturn(ClaimMadeFor.A_CLIENT);
            when(pcsCase.getClientClaimantDetails()).thenReturn(null);

            Throwable throwable = catchThrowable(() -> underTest
                .createAllParties(pcsCase, pcsCaseEntity, claimEntity));

            assertThat(throwable)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Client claimant details must be provided");
        }

        @Test
        void shouldKeepTheOrganisationCapturedAtCreationWhenSubmitCannotReadIt() {
            // Given
            PartyEntity initialisedClaimant = new PartyEntity();
            initialisedClaimant.setOrganisationId(ORG_ID);
            initialisedClaimant.setOrganisationProfileId("SOLICITOR_PROFILE");
            initialisedClaimant.setClaimCreator(true);
            when(pcsCaseEntity.getParties()).thenReturn(Set.of(initialisedClaimant));

            when(pcsCase.getClaimantInformation()).thenReturn(ClaimantInformation.builder()
                                                                  .claimantName("Claimant name")
                                                                  .isClaimantNameCorrect(VerticalYesNo.YES)
                                                                  .build());
            when(pcsCase.getClaimantContactPreferences()).thenReturn(ClaimantContactPreferences.builder()
                                                                         .claimantContactEmail("test@test.com")
                                                                         .claimantProvidePhoneNumber(VerticalYesNo.NO)
                                                                         .build());

            // When
            underTest.createAllParties(pcsCase, pcsCaseEntity, claimEntity);

            // Then
            assertThat(initialisedClaimant.getOrganisationId()).isEqualTo(ORG_ID);
            assertThat(initialisedClaimant.getOrganisationProfileId()).isEqualTo("SOLICITOR_PROFILE");
        }

        @Test
        void shouldCompleteTheClaimantStubRatherThanCreateASecondClaimant() {
            // Given
            PartyEntity stub = new PartyEntity();
            stub.setOrganisationId(ORG_ID);
            stub.setOrganisationProfileId("SOLICITOR_PROFILE");
            stub.setClaimCreator(true);
            when(pcsCaseEntity.getParties()).thenReturn(Set.of(stub));

            when(pcsCase.getClaimantInformation()).thenReturn(ClaimantInformation.builder()
                                                                  .claimantName("Claimant name")
                                                                  .isClaimantNameCorrect(VerticalYesNo.YES)
                                                                  .build());
            when(pcsCase.getClaimantContactPreferences()).thenReturn(ClaimantContactPreferences.builder()
                                                                         .claimantContactEmail("test@test.com")
                                                                         .claimantProvidePhoneNumber(VerticalYesNo.NO)
                                                                         .build());

            // When
            underTest.createAllParties(pcsCase, pcsCaseEntity, claimEntity);

            // Then
            verify(partyRepository).save(partyEntityCaptor.capture());
            assertThat(partyEntityCaptor.getValue()).isSameAs(stub);
        }

        @Test
        void shouldSaveCreatedClaimant() {
            // Given
            String expectedClaimantName = "Claimant name";

            ClaimantContactPreferences claimantContactPreferences = ClaimantContactPreferences.builder()
                .claimantContactEmail("test@test.com")
                .claimantProvidePhoneNumber(VerticalYesNo.NO)
                .build();

            ClaimantInformation claimantInformation = ClaimantInformation.builder()
                .claimantName(expectedClaimantName)
                .isClaimantNameCorrect(VerticalYesNo.YES)
                .build();

            when(pcsCase.getClaimantInformation()).thenReturn(claimantInformation);
            when(pcsCase.getClaimantContactPreferences()).thenReturn(claimantContactPreferences);

            // When
            underTest.createAllParties(pcsCase, pcsCaseEntity, claimEntity);

            // Then
            verify(partyRepository).save(partyEntityCaptor.capture());
            PartyEntity createdClaimant = partyEntityCaptor.getValue();

            assertThat(createdClaimant.getOrgName()).isEqualTo(expectedClaimantName);
            assertThat(createdClaimant.getOrganisationId()).isEqualTo(ORG_ID);
        }

        @ParameterizedTest
        @MethodSource("claimantNameScenarios")
        void shouldSetClaimantNameFromCorrectField(ClaimantInformation claimantInformation,
                                                   String expectedClaimantName,
                                                   YesOrNo nameOverridden) {
            // Given
            ClaimantContactPreferences claimantContactPreferences = ClaimantContactPreferences.builder()
                .claimantContactEmail("test@test.com")
                .claimantProvidePhoneNumber(VerticalYesNo.NO)
                .build();

            when(pcsCase.getClaimantInformation()).thenReturn(claimantInformation);
            when(pcsCase.getClaimantContactPreferences()).thenReturn(claimantContactPreferences);

            // When
            underTest.createAllParties(pcsCase, pcsCaseEntity, claimEntity);

            // Then
            verify(claimEntity).addParty(partyEntityCaptor.capture(), eq(PartyRole.CLAIMANT));
            PartyEntity createdClaimant = partyEntityCaptor.getValue();

            assertThat(createdClaimant.getOrgName()).isEqualTo(expectedClaimantName);
            assertThat(createdClaimant.getNameOverridden()).isEqualTo(nameOverridden);

            verify(pcsCaseEntity).addParty(createdClaimant);
        }

        private static Stream<Arguments> claimantNameScenarios() {
            return Stream.of(
                argumentSet(
                    "fallback name",
                    ClaimantInformation.builder()
                        .claimantName("org name")
                        .fallbackClaimantName("fallback name")
                        .overriddenClaimantName("overridden name")
                        .orgNameFound(YesOrNo.NO)
                        .build(),
                    "fallback name",
                    YesOrNo.YES
                ),
                argumentSet(
                    "overridden name",
                    ClaimantInformation.builder()
                        .claimantName("org name")
                        .fallbackClaimantName("fallback name")
                        .overriddenClaimantName("overridden name")
                        .orgNameFound(YesOrNo.YES)
                        .isClaimantNameCorrect(VerticalYesNo.NO)
                        .build(),
                    "overridden name",
                    YesOrNo.YES
                ),
                argumentSet(
                    "org name",
                    ClaimantInformation.builder()
                        .claimantName("org name")
                        .fallbackClaimantName("fallback name")
                        .overriddenClaimantName("overridden name")
                        .orgNameFound(YesOrNo.YES)
                        .isClaimantNameCorrect(VerticalYesNo.YES)
                        .build(),
                    "org name",
                    YesOrNo.NO
                )
            );
        }

        @ParameterizedTest
        @MethodSource("clientClaimantScenarios")
        void shouldMakeTheClientTheClaimantAndKeepTheServiceAddress(ClaimMadeFor claimMadeFor,
                                                                   ClientClaimantDetails client,
                                                                   String expectedOrgName,
                                                                   String expectedFirstName,
                                                                   String expectedLastName) {
            // Given
            AddressUK serviceAddress = mock(AddressUK.class);
            AddressEntity mappedServiceAddress = mock(AddressEntity.class);
            when(addressMapper.toCorrespondenceAddressEntity(serviceAddress)).thenReturn(mappedServiceAddress);
            AddressEntity mappedRegisteredAddress = mock(AddressEntity.class);
            when(addressMapper.toCorrespondenceAddressEntity(client.getRegisteredAddress()))
                .thenReturn(mappedRegisteredAddress);

            when(pcsCase.getClaimMadeFor()).thenReturn(claimMadeFor);
            when(pcsCase.getClientClaimantDetails()).thenReturn(client);
            when(pcsCase.getClaimantContactPreferences()).thenReturn(ClaimantContactPreferences.builder()
                                                                         .organisationAddress(serviceAddress)
                                                                         .claimantContactEmail("firm@test.com")
                                                                         .claimantProvidePhoneNumber(VerticalYesNo.NO)
                                                                         .build());

            // When
            underTest.createAllParties(pcsCase, pcsCaseEntity, claimEntity);

            // Then
            verify(claimEntity).addParty(partyEntityCaptor.capture(), eq(PartyRole.CLAIMANT));
            PartyEntity claimant = partyEntityCaptor.getValue();

            assertThat(claimant.getOrgName()).isEqualTo(expectedOrgName);
            assertThat(claimant.getFirstName()).isEqualTo(expectedFirstName);
            assertThat(claimant.getLastName()).isEqualTo(expectedLastName);
            assertThat(claimant.getNameOverridden()).isNull();
            assertThat(claimant.getRegisteredAddress()).isSameAs(mappedRegisteredAddress);
            assertThat(claimant.getAddress()).isSameAs(mappedServiceAddress);
            assertThat(claimant.getEmailAddress()).isEqualTo("firm@test.com");
            assertThat(claimant.getOrganisationId()).isEqualTo(ORG_ID);
        }

        private static Stream<Arguments> clientClaimantScenarios() {
            ClientClaimantDetails individual = ClientClaimantDetails.builder()
                .clientClaimantType(ClientClaimantType.INDIVIDUAL)
                .firstName("Jo")
                .lastName("Smith")
                .registeredAddress(AddressUK.builder().addressLine1("1 Client Street").build())
                .build();
            ClientClaimantDetails organisation = ClientClaimantDetails.builder()
                .clientClaimantType(ClientClaimantType.ORGANISATION)
                .organisationName("Acme Lettings Ltd")
                .registeredAddress(AddressUK.builder().addressLine1("2 Client Street").build())
                .build();

            ClientClaimantDetails paddedOrganisation = ClientClaimantDetails.builder()
                .clientClaimantType(ClientClaimantType.ORGANISATION)
                .organisationName("  Acme Lettings Ltd  ")
                .registeredAddress(AddressUK.builder().addressLine1("2 Client Street").build())
                .build();

            return Stream.of(
                argumentSet("client, individual", ClaimMadeFor.A_CLIENT, individual, null, "Jo", "Smith"),
                argumentSet("client, organisation name with surrounding spaces", ClaimMadeFor.A_CLIENT,
                            paddedOrganisation, "Acme Lettings Ltd", null, null),
                argumentSet("client, organisation", ClaimMadeFor.A_CLIENT, organisation,
                            "Acme Lettings Ltd", null, null),
                argumentSet("litigation friend, individual", ClaimMadeFor.LITIGATION_FRIEND, individual,
                            null, "Jo", "Smith"),
                argumentSet("litigation friend, organisation", ClaimMadeFor.LITIGATION_FRIEND, organisation,
                            "Acme Lettings Ltd", null, null)
            );
        }

        @Test
        void shouldStoreTheFirmNameOnTheClaimForALegalRepresentativeClaim() {
            // Given
            when(organisationService.getOrganisationDetailsForCurrentUser()).thenReturn(
                OrganisationDetailsResponse.builder()
                    .organisationIdentifier(ORG_ID)
                    .organisationProfileIds(List.of("SOLICITOR_PROFILE"))
                    .name("Firm LLP")
                    .build());
            stubMyOrganisationClaim("Other name");

            // When
            underTest.createAllParties(pcsCase, pcsCaseEntity, claimEntity);

            // Then
            verify(claimEntity).setLegalRepOrganisationName("Firm LLP");
        }

        @Test
        void shouldStoreTheClaimantInformationNameWhenMyHmctsHasNoOrganisationName() {
            // Given
            stubMyOrganisationClaim("Started With LLP");

            // When
            underTest.createAllParties(pcsCase, pcsCaseEntity, claimEntity);

            // Then
            verify(claimEntity).setLegalRepOrganisationName("Started With LLP");
        }

        @Test
        void shouldStoreNoFirmNameWhenNeitherSourceHasOne() {
            // Given
            stubMyOrganisationClaim(null);

            // When
            underTest.createAllParties(pcsCase, pcsCaseEntity, claimEntity);

            // Then
            verify(claimEntity).setLegalRepOrganisationName(null);
        }

        private void stubMyOrganisationClaim(String claimantInformationName) {
            when(pcsCase.getClaimMadeFor()).thenReturn(ClaimMadeFor.MY_ORGANISATION);
            when(pcsCase.getClaimantInformation()).thenReturn(ClaimantInformation.builder()
                                                                  .orgNameFound(YesOrNo.YES)
                                                                  .claimantName(claimantInformationName)
                                                                  .isClaimantNameCorrect(VerticalYesNo.YES)
                                                                  .build());
            when(pcsCase.getClaimantContactPreferences()).thenReturn(ClaimantContactPreferences.builder()
                                                                         .claimantContactEmail("firm@test.com")
                                                                         .claimantProvidePhoneNumber(VerticalYesNo.NO)
                                                                         .build());
        }

        @Test
        void shouldUseTheOrganisationNameAndNoRegisteredAddressForMyOrganisation() {
            // Given
            when(pcsCase.getClaimMadeFor()).thenReturn(ClaimMadeFor.MY_ORGANISATION);
            when(pcsCase.getClaimantInformation()).thenReturn(ClaimantInformation.builder()
                                                                  .orgNameFound(YesOrNo.YES)
                                                                  .claimantName("Firm name")
                                                                  .isClaimantNameCorrect(VerticalYesNo.YES)
                                                                  .build());
            when(pcsCase.getClaimantContactPreferences()).thenReturn(ClaimantContactPreferences.builder()
                                                                         .claimantContactEmail("firm@test.com")
                                                                         .claimantProvidePhoneNumber(VerticalYesNo.NO)
                                                                         .build());

            // When
            underTest.createAllParties(pcsCase, pcsCaseEntity, claimEntity);

            // Then
            verify(claimEntity).addParty(partyEntityCaptor.capture(), eq(PartyRole.CLAIMANT));
            PartyEntity claimant = partyEntityCaptor.getValue();

            assertThat(claimant.getOrgName()).isEqualTo("Firm name");
            assertThat(claimant.getFirstName()).isNull();
            assertThat(claimant.getNameOverridden()).isEqualTo(YesOrNo.NO);
            assertThat(claimant.getRegisteredAddress()).isNull();
        }

        @Test
        void shouldClearClientDataWhenAPartyFirstFilledForAClientIsMadeForMyOrganisation() {
            // Given
            PartyEntity stub = new PartyEntity();
            stub.setClaimCreator(true);
            stub.setFirstName("Jo");
            stub.setLastName("Smith");
            stub.setRegisteredAddress(mock(AddressEntity.class));
            when(pcsCaseEntity.getParties()).thenReturn(Set.of(stub));
            when(pcsCase.getClaimMadeFor()).thenReturn(ClaimMadeFor.MY_ORGANISATION);
            when(pcsCase.getClaimantInformation()).thenReturn(ClaimantInformation.builder()
                                                                  .orgNameFound(YesOrNo.YES)
                                                                  .claimantName("Firm name")
                                                                  .isClaimantNameCorrect(VerticalYesNo.YES)
                                                                  .build());
            when(pcsCase.getClaimantContactPreferences()).thenReturn(ClaimantContactPreferences.builder()
                                                                         .claimantContactEmail("firm@test.com")
                                                                         .claimantProvidePhoneNumber(VerticalYesNo.NO)
                                                                         .build());

            // When
            underTest.createAllParties(pcsCase, pcsCaseEntity, claimEntity);

            // Then
            assertThat(stub.getOrgName()).isEqualTo("Firm name");
            assertThat(stub.getFirstName()).isNull();
            assertThat(stub.getLastName()).isNull();
            assertThat(stub.getRegisteredAddress()).isNull();
        }

        @Test
        void shouldUseOrganisationAddressWhenNoOverriddenContactAddress() {
            // Given
            AddressUK organisationAddress = mock(AddressUK.class);
            AddressEntity mappedAddress = mock(AddressEntity.class);
            when(addressMapper.toCorrespondenceAddressEntity(organisationAddress)).thenReturn(mappedAddress);

            ClaimantContactPreferences claimantContactPreferences = ClaimantContactPreferences.builder()
                .organisationAddress(organisationAddress)
                .claimantContactEmail("test@test.com")
                .claimantProvidePhoneNumber(VerticalYesNo.NO)
                .build();

            ClaimantInformation claimantInformation = ClaimantInformation.builder()
                .isClaimantNameCorrect(VerticalYesNo.YES)
                .claimantName("Claimant name")
                .build();

            when(pcsCase.getClaimantInformation()).thenReturn(claimantInformation);
            when(pcsCase.getClaimantContactPreferences()).thenReturn(claimantContactPreferences);

            // When
            underTest.createAllParties(pcsCase, pcsCaseEntity, claimEntity);

            // Then
            verify(claimEntity).addParty(partyEntityCaptor.capture(), eq(PartyRole.CLAIMANT));
            PartyEntity createdClaimant = partyEntityCaptor.getValue();

            assertThat(createdClaimant.getAddress()).isSameAs(mappedAddress);
            verify(pcsCaseEntity).addParty(createdClaimant);
        }

        @Test
        void shouldUseOverriddenClaimantAddress() {
            // Given
            AddressUK overriddenAddress = mock(AddressUK.class);
            AddressEntity mappedAddress = mock(AddressEntity.class);
            when(addressMapper.toCorrespondenceAddressEntity(overriddenAddress)).thenReturn(mappedAddress);

            ClaimantContactPreferences claimantContactPreferences = ClaimantContactPreferences.builder()
                .overriddenClaimantContactAddress(overriddenAddress)
                .organisationAddress(mock(AddressUK.class)) // should be ignored when overridden present
                .claimantContactEmail("test@test.com")
                .claimantProvidePhoneNumber(VerticalYesNo.NO)
                .build();

            ClaimantInformation claimantInformation = ClaimantInformation.builder()
                .isClaimantNameCorrect(VerticalYesNo.NO)
                .build();

            when(pcsCase.getClaimantInformation()).thenReturn(claimantInformation);
            when(pcsCase.getClaimantContactPreferences()).thenReturn(claimantContactPreferences);

            // When
            underTest.createAllParties(pcsCase, pcsCaseEntity, claimEntity);

            // Then
            verify(claimEntity).addParty(partyEntityCaptor.capture(), eq(PartyRole.CLAIMANT));
            PartyEntity createdClaimant = partyEntityCaptor.getValue();

            assertThat(createdClaimant.getAddress()).isSameAs(mappedAddress);
            verify(pcsCaseEntity).addParty(createdClaimant);
        }

        @Test
        void shouldUseClaimantEmailAddressIfOverriddenNotProvided() {
            // Given
            String expectedEmailAddress = "test@test.com";

            ClaimantContactPreferences claimantContactPreferences = ClaimantContactPreferences.builder()
                .claimantContactEmail(expectedEmailAddress)
                .claimantProvidePhoneNumber(VerticalYesNo.NO)
                .build();

            ClaimantInformation claimantInformation = ClaimantInformation.builder().build();

            when(pcsCase.getClaimantInformation()).thenReturn(claimantInformation);
            when(pcsCase.getClaimantContactPreferences()).thenReturn(claimantContactPreferences);

            // When
            underTest.createAllParties(pcsCase, pcsCaseEntity, claimEntity);

            // Then
            verify(claimEntity).addParty(partyEntityCaptor.capture(), eq(PartyRole.CLAIMANT));
            PartyEntity createdClaimant = partyEntityCaptor.getValue();

            assertThat(createdClaimant.getEmailAddress()).isEqualTo(expectedEmailAddress);
            verify(pcsCaseEntity).addParty(createdClaimant);
        }

        @Test
        void shouldUseOverriddenClaimantEmailAddress() {
            // Given
            String expectedEmailAddress = "overridden@test.com";

            ClaimantContactPreferences claimantContactPreferences = ClaimantContactPreferences.builder()
                .claimantContactEmail("original@test.com")
                .overriddenClaimantContactEmail(expectedEmailAddress)
                .claimantProvidePhoneNumber(VerticalYesNo.NO)
                .build();

            ClaimantInformation claimantInformation = ClaimantInformation.builder().build();

            when(pcsCase.getClaimantInformation()).thenReturn(claimantInformation);
            when(pcsCase.getClaimantContactPreferences()).thenReturn(claimantContactPreferences);

            // When
            underTest.createAllParties(pcsCase, pcsCaseEntity, claimEntity);

            // Then
            verify(claimEntity).addParty(partyEntityCaptor.capture(), eq(PartyRole.CLAIMANT));
            PartyEntity createdClaimant = partyEntityCaptor.getValue();

            assertThat(createdClaimant.getEmailAddress()).isEqualTo(expectedEmailAddress);
            verify(pcsCaseEntity).addParty(createdClaimant);
        }

        @Test
        void shouldFallbackToClaimantEmailWhenOverriddenEmailIsBlank() {
            // Given
            String claimantEmail = "test@test.com";

            ClaimantContactPreferences claimantContactPreferences = ClaimantContactPreferences.builder()
                .claimantContactEmail(claimantEmail)
                .overriddenClaimantContactEmail("   ")
                .claimantProvidePhoneNumber(VerticalYesNo.NO)
                .build();

            ClaimantInformation claimantInformation = ClaimantInformation.builder().build();

            when(pcsCase.getClaimantInformation()).thenReturn(claimantInformation);
            when(pcsCase.getClaimantContactPreferences()).thenReturn(claimantContactPreferences);

            // When
            underTest.createAllParties(pcsCase, pcsCaseEntity, claimEntity);

            // Then
            verify(claimEntity).addParty(partyEntityCaptor.capture(), eq(PartyRole.CLAIMANT));
            PartyEntity createdClaimant = partyEntityCaptor.getValue();

            assertThat(createdClaimant.getEmailAddress()).isEqualTo(claimantEmail);
        }

        @Test
        void shouldUseClaimantPhoneNumerWhenProvided() {
            // Given
            String expectedPhoneNumber = "some phone number";

            ClaimantContactPreferences claimantContactPreferences = ClaimantContactPreferences.builder()
                .claimantProvidePhoneNumber(VerticalYesNo.YES)
                .claimantContactPhoneNumber(expectedPhoneNumber)
                .claimantContactEmail("test@test.com")
                .build();

            ClaimantInformation claimantInformation = ClaimantInformation.builder().build();

            when(pcsCase.getClaimantInformation()).thenReturn(claimantInformation);
            when(pcsCase.getClaimantContactPreferences()).thenReturn(claimantContactPreferences);

            // When
            underTest.createAllParties(pcsCase, pcsCaseEntity, claimEntity);

            // Then
            verify(claimEntity).addParty(partyEntityCaptor.capture(), eq(PartyRole.CLAIMANT));
            PartyEntity createdClaimant = partyEntityCaptor.getValue();

            assertThat(createdClaimant.getPhoneNumber()).isEqualTo(expectedPhoneNumber);
            assertThat(createdClaimant.getPhoneNumberProvided()).isEqualTo(VerticalYesNo.YES);
            verify(pcsCaseEntity).addParty(createdClaimant);
        }

        @Test
        void shouldNotUseClaimantPhoneNumerWhenNotProvided() {
            // Given
            ClaimantContactPreferences claimantContactPreferences = ClaimantContactPreferences.builder()
                .claimantProvidePhoneNumber(VerticalYesNo.NO)
                .claimantContactPhoneNumber("some phone number")
                .claimantContactEmail("test@test.com")
                .build();

            ClaimantInformation claimantInformation = ClaimantInformation.builder().build();

            when(pcsCase.getClaimantInformation()).thenReturn(claimantInformation);
            when(pcsCase.getClaimantContactPreferences()).thenReturn(claimantContactPreferences);

            // When
            underTest.createAllParties(pcsCase, pcsCaseEntity, claimEntity);

            // Then
            verify(claimEntity).addParty(partyEntityCaptor.capture(), eq(PartyRole.CLAIMANT));
            PartyEntity createdClaimant = partyEntityCaptor.getValue();

            assertThat(createdClaimant.getPhoneNumber()).isNull();
            assertThat(createdClaimant.getPhoneNumberProvided()).isEqualTo(VerticalYesNo.NO);
            verify(pcsCaseEntity).addParty(createdClaimant);
        }

        @Test
        void shouldUseNormalisedAddressWhenReleaseIsDisabled() {
            // Given
            when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)).thenReturn(false);

            AddressUK address = mock(AddressUK.class);
            AddressEntity mappedNormalisedAddress = mock(AddressEntity.class);
            when(addressMapper.toAddressEntityAndNormalise(address)).thenReturn(mappedNormalisedAddress);

            ClaimantContactPreferences claimantContactPreferences = ClaimantContactPreferences.builder()
                .organisationAddress(address)
                .claimantContactEmail("test@test.com")
                .claimantProvidePhoneNumber(VerticalYesNo.NO)
                .build();

            ClaimantInformation claimantInformation = ClaimantInformation.builder()
                .isClaimantNameCorrect(VerticalYesNo.YES)
                .claimantName("Claimant name")
                .build();

            when(pcsCase.getClaimantInformation()).thenReturn(claimantInformation);
            when(pcsCase.getClaimantContactPreferences()).thenReturn(claimantContactPreferences);

            // When
            underTest.createAllParties(pcsCase, pcsCaseEntity, claimEntity);

            // Then
            verify(claimEntity).addParty(partyEntityCaptor.capture(), eq(PartyRole.CLAIMANT));
            PartyEntity createdClaimant = partyEntityCaptor.getValue();

            assertThat(createdClaimant.getAddress()).isSameAs(mappedNormalisedAddress);
            verify(addressMapper).toAddressEntityAndNormalise(address);
            verify(addressMapper, never()).toCorrespondenceAddressEntity(any());
        }

        @Test
        void shouldUseNormalisedAddressForValidUkPostcodeWhenReleaseIsEnabled() {
            // Given
            when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)).thenReturn(true);

            AddressUK address = mock(AddressUK.class);
            AddressEntity mappedNormalisedAddress = mock(AddressEntity.class);
            when(address.getPostCode()).thenReturn("SW1A 1AA");
            when(postcodeValidator.isValidPostcode("SW1A 1AA")).thenReturn(true);
            when(addressMapper.toAddressEntityAndNormalise(address)).thenReturn(mappedNormalisedAddress);

            ClaimantContactPreferences claimantContactPreferences = ClaimantContactPreferences.builder()
                .organisationAddress(address)
                .claimantContactEmail("test@test.com")
                .claimantProvidePhoneNumber(VerticalYesNo.NO)
                .build();

            ClaimantInformation claimantInformation = ClaimantInformation.builder()
                .isClaimantNameCorrect(VerticalYesNo.YES)
                .claimantName("Claimant name")
                .build();

            when(pcsCase.getClaimantInformation()).thenReturn(claimantInformation);
            when(pcsCase.getClaimantContactPreferences()).thenReturn(claimantContactPreferences);

            // When
            underTest.createAllParties(pcsCase, pcsCaseEntity, claimEntity);

            // Then
            verify(claimEntity).addParty(partyEntityCaptor.capture(), eq(PartyRole.CLAIMANT));
            PartyEntity createdClaimant = partyEntityCaptor.getValue();

            assertThat(createdClaimant.getAddress()).isSameAs(mappedNormalisedAddress);
            verify(postcodeValidator).isValidPostcode("SW1A 1AA");
            verify(addressMapper).toAddressEntityAndNormalise(address);
            verify(addressMapper, never()).toCorrespondenceAddressEntity(any());
        }
    }

    @Nested
    @DisplayName("Defendant tests")
    class DefendantTests {

        @BeforeEach
        void setUp() {
            stubPlaceholderClaimant();
        }

        private void stubPlaceholderClaimant() {
            ClaimantInformation claimantInformation = mock(ClaimantInformation.class);
            when(pcsCase.getClaimantInformation()).thenReturn(claimantInformation);

            ClaimantContactPreferences claimantContactPreferences = ClaimantContactPreferences.builder()
                .claimantContactEmail("test@test.com")
                .claimantProvidePhoneNumber(VerticalYesNo.NO)
                .build();
            when(pcsCase.getClaimantContactPreferences()).thenReturn(claimantContactPreferences);
        }

        @Test
        void shouldThrowExceptionForNullDefendant1() {
            // Given
            when(pcsCase.getDefendant1()).thenReturn(null);

            // When
            Throwable throwable = catchThrowable(() -> underTest
                .createAllParties(pcsCase, pcsCaseEntity, claimEntity));

            // Then
            assertThat(throwable)
                .isInstanceOf(NullPointerException.class)
                .hasMessage("Defendant 1 must be provided");
        }

        @ParameterizedTest(name = ARGUMENT_SET_NAME_PLACEHOLDER)
        @MethodSource("singleDefendantScenarios")
        void shouldBuildListWithSingleDefendant(DefendantDetails defendant1, PartyEntity expectedPartyEntity) {
            // Given
            when(pcsCase.getDefendant1()).thenReturn(defendant1);
            when(pcsCase.getAddAnotherDefendant()).thenReturn(VerticalYesNo.NO);

            AddressUK correspondenceAddress = defendant1.getCorrespondenceAddress();
            if (correspondenceAddress != null) {
                AddressEntity mapped = mock(AddressEntity.class);
                when(addressMapper.toCorrespondenceAddressEntity(correspondenceAddress)).thenReturn(mapped);
                expectedPartyEntity.setAddress(mapped);
            }

            // When
            underTest.createAllParties(pcsCase, pcsCaseEntity, claimEntity);

            // Then
            verify(claimEntity).addParty(partyEntityCaptor.capture(), eq(PartyRole.DEFENDANT));
            PartyEntity createdDefendant = partyEntityCaptor.getValue();

            assertThat(createdDefendant)
                .usingRecursiveComparison()
                .isEqualTo(expectedPartyEntity);

            verify(pcsCaseEntity).addParty(createdDefendant);
        }

        @Test
        void shouldBuildListWithMultipleDefendants() {
            // Given
            AddressUK defendant1Address = mock(AddressUK.class);
            AddressEntity mappedDefendant1Address = mock(AddressEntity.class);
            when(addressMapper.toCorrespondenceAddressEntity(defendant1Address)).thenReturn(mappedDefendant1Address);

            DefendantDetails defendant1Details = DefendantDetails.builder()
                .nameKnown(VerticalYesNo.YES)
                .firstName("defendant 1 first name")
                .lastName(("defendant 1 last name"))
                .addressKnown(VerticalYesNo.YES)
                .addressSameAsPossession(VerticalYesNo.NO)
                .correspondenceAddress(defendant1Address)
                .build();

            DefendantDetails defendant2Details = DefendantDetails.builder()
                .nameKnown(VerticalYesNo.YES)
                .firstName("defendant 2 first name")
                .lastName(("defendant 2 last name"))
                .addressKnown(VerticalYesNo.NO)
                .build();

            DefendantDetails defendant3Details = DefendantDetails.builder()
                .nameKnown(VerticalYesNo.NO)
                .addressKnown(VerticalYesNo.YES)
                .addressSameAsPossession(VerticalYesNo.YES)
                .build();

            when(pcsCase.getDefendant1()).thenReturn(defendant1Details);

            List<DefendantDetails> additionalDefendantsDetails = List.of(defendant2Details, defendant3Details);
            when(pcsCase.getAdditionalDefendants()).thenReturn(wrapListItems(additionalDefendantsDetails));
            when(pcsCase.getAddAnotherDefendant()).thenReturn(VerticalYesNo.YES);

            PartyEntity expectedDefendant1 = PartyEntity.builder()
                .nameKnown(VerticalYesNo.YES)
                .firstName("defendant 1 first name")
                .lastName("defendant 1 last name")
                .addressKnown(VerticalYesNo.YES)
                .addressSameAsProperty(VerticalYesNo.NO)
                .address(mappedDefendant1Address)
                .build();

            PartyEntity expectedDefendant2 = PartyEntity.builder()
                .nameKnown(VerticalYesNo.YES)
                .firstName("defendant 2 first name")
                .lastName("defendant 2 last name")
                .addressKnown(VerticalYesNo.NO)
                .build();

            PartyEntity expectedDefendant3 = PartyEntity.builder()
                .nameKnown(VerticalYesNo.NO)
                .addressKnown(VerticalYesNo.YES)
                .addressSameAsProperty(VerticalYesNo.YES)
                .build();

            // When
            underTest.createAllParties(pcsCase, pcsCaseEntity, claimEntity);

            // Then
            verify(claimEntity, times(3))
                .addParty(partyEntityCaptor.capture(), eq(PartyRole.DEFENDANT));

            List<PartyEntity> createdDefendants = partyEntityCaptor.getAllValues();

            assertThat(createdDefendants)
                .usingRecursiveFieldByFieldElementComparator()
                .containsExactly(expectedDefendant1, expectedDefendant2, expectedDefendant3);

            verify(partyRepository).saveAll(partyEntityListCaptor.capture());

            assertThat(partyEntityListCaptor.getValue())
                .usingRecursiveFieldByFieldElementComparator()
                .containsExactly(expectedDefendant1, expectedDefendant2, expectedDefendant3);
        }

        @Test
        void shouldIgnoreMultipleDefendantsIfAdditionalDefendantsNotIndicated() {
            // Given
            AddressUK defendant1Address = mock(AddressUK.class);
            AddressEntity mappedDefendant1Address = mock(AddressEntity.class);
            when(addressMapper.toCorrespondenceAddressEntity(defendant1Address)).thenReturn(mappedDefendant1Address);

            DefendantDetails defendant1Details = DefendantDetails.builder()
                .nameKnown(VerticalYesNo.YES)
                .firstName("defendant 1 first name")
                .lastName(("defendant 1 last name"))
                .addressKnown(VerticalYesNo.YES)
                .addressSameAsPossession(VerticalYesNo.NO)
                .correspondenceAddress(defendant1Address)
                .build();

            DefendantDetails defendant2Details = DefendantDetails.builder()
                .nameKnown(VerticalYesNo.YES)
                .firstName("defendant 2 first name")
                .lastName(("defendant 2 last name"))
                .addressKnown(VerticalYesNo.NO)
                .build();

            when(pcsCase.getDefendant1()).thenReturn(defendant1Details);
            when(pcsCase.getAdditionalDefendants()).thenReturn(wrapListItems(List.of(defendant2Details)));
            when(pcsCase.getAddAnotherDefendant()).thenReturn(VerticalYesNo.NO);

            PartyEntity expectedDefendant1 = PartyEntity.builder()
                .nameKnown(VerticalYesNo.YES)
                .firstName("defendant 1 first name")
                .lastName("defendant 1 last name")
                .addressKnown(VerticalYesNo.YES)
                .addressSameAsProperty(VerticalYesNo.NO)
                .address(mappedDefendant1Address)
                .build();

            // When
            underTest.createAllParties(pcsCase, pcsCaseEntity, claimEntity);

            // Then
            verify(claimEntity).addParty(partyEntityCaptor.capture(), eq(PartyRole.DEFENDANT));

            assertThat(partyEntityCaptor.getValue())
                .usingRecursiveComparison()
                .isEqualTo(expectedDefendant1);
        }

        private static Stream<Arguments> singleDefendantScenarios() {
            AddressUK correspondenceAddress = mock(AddressUK.class);

            return Stream.of(
                argumentSet(
                    "Name and address not known",
                    DefendantDetails.builder()
                        .nameKnown(VerticalYesNo.NO)
                        .addressKnown(VerticalYesNo.NO)
                        .build(),
                    PartyEntity.builder()
                        .nameKnown(VerticalYesNo.NO)
                        .addressKnown(VerticalYesNo.NO)
                        .build()
                ),
                argumentSet(
                    "Name known, address not known",
                    DefendantDetails.builder()
                        .nameKnown(VerticalYesNo.YES)
                        .firstName("expected first name")
                        .lastName(("expected last name"))
                        .addressKnown(VerticalYesNo.NO)
                        .build(),
                    PartyEntity.builder()
                        .nameKnown(VerticalYesNo.YES)
                        .firstName("expected first name")
                        .lastName("expected last name")
                        .addressKnown(VerticalYesNo.NO)
                        .build()
                ),
                argumentSet(
                    "Name not known, address same as property",
                    DefendantDetails.builder()
                        .nameKnown(VerticalYesNo.NO)
                        .addressKnown(VerticalYesNo.YES)
                        .addressSameAsPossession(VerticalYesNo.YES)
                        .build(),
                    PartyEntity.builder()
                        .nameKnown(VerticalYesNo.NO)
                        .addressKnown(VerticalYesNo.YES)
                        .addressSameAsProperty(VerticalYesNo.YES)
                        .build()
                ),
                argumentSet(
                    "Name known, different correspondence address",
                    DefendantDetails.builder()
                        .nameKnown(VerticalYesNo.YES)
                        .firstName("expected first name")
                        .lastName(("expected last name"))
                        .addressKnown(VerticalYesNo.YES)
                        .addressSameAsPossession(VerticalYesNo.NO)
                        .correspondenceAddress(correspondenceAddress)
                        .build(),
                    PartyEntity.builder()
                        .nameKnown(VerticalYesNo.YES)
                        .firstName("expected first name")
                        .lastName("expected last name")
                        .addressKnown(VerticalYesNo.YES)
                        .addressSameAsProperty(VerticalYesNo.NO)
                        .build()
                )
            );
        }
    }

    @Nested
    @DisplayName("Underlessee tests")
    class UnderlesseeTests {

        @BeforeEach
        void setUp() {
            stubPlaceholderClaimant();
            stubPlaceholderDefendant();
        }

        private void stubPlaceholderClaimant() {
            ClaimantInformation claimantInformation = mock(ClaimantInformation.class);
            when(pcsCase.getClaimantInformation()).thenReturn(claimantInformation);

            ClaimantContactPreferences claimantContactPreferences = ClaimantContactPreferences.builder()
                .claimantContactEmail("test@test.com")
                .claimantProvidePhoneNumber(VerticalYesNo.NO)
                .build();
            when(pcsCase.getClaimantContactPreferences()).thenReturn(claimantContactPreferences);
        }

        private void stubPlaceholderDefendant() {
            DefendantDetails defendantDetails = mock(DefendantDetails.class);
            when(pcsCase.getDefendant1()).thenReturn(defendantDetails);
        }

        @Test
        void shouldThrowExceptionForNullUnderlessee1() {
            // Given
            when(pcsCase.getHasUnderlesseeOrMortgagee()).thenReturn(VerticalYesNo.YES);
            when(pcsCase.getUnderlesseeOrMortgagee1()).thenReturn(null);

            // When
            Throwable throwable = catchThrowable(() -> underTest.createAllParties(pcsCase, pcsCaseEntity, claimEntity));

            // Then
            assertThat(throwable)
                .isInstanceOf(NullPointerException.class)
                .hasMessage("Underlessee or mortgagee 1 must be provided");
        }

        @Test
        void shouldNotCreateUnderlesseeWhenFlagIsNo() {
            // Given
            when(pcsCase.getHasUnderlesseeOrMortgagee()).thenReturn(VerticalYesNo.NO);
            when(pcsCase.getUnderlesseeOrMortgagee1()).thenReturn(UnderlesseeMortgageeDetails.builder().build());

            // When
            underTest.createAllParties(pcsCase, pcsCaseEntity, claimEntity);

            // Then
            verify(claimEntity, never()).addParty(any(PartyEntity.class), eq(PartyRole.UNDERLESSEE_OR_MORTGAGEE));
        }

        @ParameterizedTest(name = ARGUMENT_SET_NAME_PLACEHOLDER)
        @MethodSource("singleUnderlesseeScenarios")
        void shouldBuildListWithSingleUnderlessee(UnderlesseeMortgageeDetails underlessee1,
                                                  PartyEntity expectedPartyEntity) {
            // Given
            when(pcsCase.getHasUnderlesseeOrMortgagee()).thenReturn(VerticalYesNo.YES);
            when(pcsCase.getUnderlesseeOrMortgagee1()).thenReturn(underlessee1);
            when(pcsCase.getAddAdditionalUnderlesseeOrMortgagee()).thenReturn(VerticalYesNo.NO);

            AddressUK correspondenceAddress = underlessee1.getAddress();
            if (correspondenceAddress != null) {
                AddressEntity mapped = mock(AddressEntity.class);
                when(addressMapper.toCorrespondenceAddressEntity(correspondenceAddress)).thenReturn(mapped);
                expectedPartyEntity.setAddress(mapped);
            }

            // When
            underTest.createAllParties(pcsCase, pcsCaseEntity, claimEntity);

            // Then
            verify(claimEntity).addParty(partyEntityCaptor.capture(), eq(PartyRole.UNDERLESSEE_OR_MORTGAGEE));
            PartyEntity createdUnderlessee = partyEntityCaptor.getValue();

            assertThat(createdUnderlessee)
                .usingRecursiveComparison()
                .isEqualTo(expectedPartyEntity);

            verify(pcsCaseEntity).addParty(createdUnderlessee);
        }

        @Test
        void shouldBuildListWithMultipleUnderlessees() {
            // Given
            when(pcsCase.getHasUnderlesseeOrMortgagee()).thenReturn(VerticalYesNo.YES);

            AddressUK underlessee1Address = mock(AddressUK.class);
            AddressEntity mappedUnderlessee1Address = mock(AddressEntity.class);
            when(addressMapper.toCorrespondenceAddressEntity(underlessee1Address))
                .thenReturn(mappedUnderlessee1Address);

            AddressUK underlessee3Address = mock(AddressUK.class);
            AddressEntity mappedUnderlessee3Address = mock(AddressEntity.class);
            when(addressMapper.toCorrespondenceAddressEntity(underlessee3Address))
                .thenReturn(mappedUnderlessee3Address);

            UnderlesseeMortgageeDetails underlessee1Details = UnderlesseeMortgageeDetails.builder()
                .nameKnown(VerticalYesNo.YES)
                .name("underlessee 1 name")
                .addressKnown(VerticalYesNo.YES)
                .address(underlessee1Address)
                .build();

            UnderlesseeMortgageeDetails underlessee2Details = UnderlesseeMortgageeDetails.builder()
                .nameKnown(VerticalYesNo.YES)
                .name("underlessee 2 name")
                .addressKnown(VerticalYesNo.NO)
                .build();

            UnderlesseeMortgageeDetails underlessee3Details = UnderlesseeMortgageeDetails.builder()
                .nameKnown(VerticalYesNo.NO)
                .addressKnown(VerticalYesNo.YES)
                .address(underlessee3Address)
                .build();

            when(pcsCase.getUnderlesseeOrMortgagee1()).thenReturn(underlessee1Details);
            when(pcsCase.getAdditionalUnderlesseeOrMortgagee())
                .thenReturn(wrapListItems(List.of(underlessee2Details, underlessee3Details)));
            when(pcsCase.getAddAdditionalUnderlesseeOrMortgagee()).thenReturn(VerticalYesNo.YES);

            PartyEntity expectedUnderlessee1 = PartyEntity.builder()
                .nameKnown(VerticalYesNo.YES)
                .orgName("underlessee 1 name")
                .addressKnown(VerticalYesNo.YES)
                .address(mappedUnderlessee1Address)
                .build();

            PartyEntity expectedUnderlessee2 = PartyEntity.builder()
                .nameKnown(VerticalYesNo.YES)
                .orgName("underlessee 2 name")
                .addressKnown(VerticalYesNo.NO)
                .build();

            PartyEntity expectedUnderlessee3 = PartyEntity.builder()
                .nameKnown(VerticalYesNo.NO)
                .addressKnown(VerticalYesNo.YES)
                .address(mappedUnderlessee3Address)
                .build();

            // When
            underTest.createAllParties(pcsCase, pcsCaseEntity, claimEntity);

            // Then
            verify(claimEntity, times(3))
                .addParty(partyEntityCaptor.capture(), eq(PartyRole.UNDERLESSEE_OR_MORTGAGEE));

            List<PartyEntity> createdUnderlessees = partyEntityCaptor.getAllValues();

            assertThat(createdUnderlessees)
                .usingRecursiveFieldByFieldElementComparator()
                .containsExactly(expectedUnderlessee1, expectedUnderlessee2, expectedUnderlessee3);

            verify(partyRepository, times(2)).saveAll(partyEntityListCaptor.capture());

            assertThat(partyEntityListCaptor.getAllValues().get(1))
                .usingRecursiveFieldByFieldElementComparator()
                .containsExactly(expectedUnderlessee1, expectedUnderlessee2, expectedUnderlessee3);
        }

        @Test
        void shouldIgnoreMultipleUnderlesseesIfAdditionalUnderlesseesNotIndicated() {
            // Given
            when(pcsCase.getHasUnderlesseeOrMortgagee()).thenReturn(VerticalYesNo.YES);

            AddressUK underlessee1Address = mock(AddressUK.class);
            AddressEntity mappedUnderlessee1Address = mock(AddressEntity.class);
            when(addressMapper.toCorrespondenceAddressEntity(underlessee1Address))
                .thenReturn(mappedUnderlessee1Address);

            UnderlesseeMortgageeDetails underlessee1Details = UnderlesseeMortgageeDetails.builder()
                .nameKnown(VerticalYesNo.YES)
                .name("underlessee 1 name")
                .addressKnown(VerticalYesNo.YES)
                .address(underlessee1Address)
                .build();

            UnderlesseeMortgageeDetails underlessee2Details = UnderlesseeMortgageeDetails.builder()
                .nameKnown(VerticalYesNo.YES)
                .name("underlessee 2 name")
                .addressKnown(VerticalYesNo.NO)
                .build();

            when(pcsCase.getUnderlesseeOrMortgagee1()).thenReturn(underlessee1Details);
            when(pcsCase.getAdditionalUnderlesseeOrMortgagee()).thenReturn(wrapListItems(List.of(underlessee2Details)));
            when(pcsCase.getAddAdditionalUnderlesseeOrMortgagee()).thenReturn(VerticalYesNo.NO);

            PartyEntity expectedUnderlessee1 = PartyEntity.builder()
                .nameKnown(VerticalYesNo.YES)
                .orgName("underlessee 1 name")
                .addressKnown(VerticalYesNo.YES)
                .address(mappedUnderlessee1Address)
                .build();

            // When
            underTest.createAllParties(pcsCase, pcsCaseEntity, claimEntity);

            // Then
            verify(claimEntity).addParty(partyEntityCaptor.capture(), eq(PartyRole.UNDERLESSEE_OR_MORTGAGEE));

            assertThat(partyEntityCaptor.getValue())
                .usingRecursiveComparison()
                .isEqualTo(expectedUnderlessee1);
        }

        @ParameterizedTest
        @MethodSource("partyLabelScenarios")
        void shouldGetPartyLabels(PartyRole partyRole, int rank, String expectedPartyLabel) {
            // Given
            UUID partyId = UUID.randomUUID();
            PartyEntity party = PartyEntity.builder().id(partyId).build();
            PartyEntity otherParty1 = PartyEntity.builder().id(UUID.randomUUID()).build();
            PartyEntity otherParty2 = PartyEntity.builder().id(UUID.randomUUID()).build();
            PartyEntity otherParty3 = PartyEntity.builder().id(UUID.randomUUID()).build();

            when(claimEntity.getClaimParties()).thenReturn(List.of(
                ClaimPartyEntity.builder().party(otherParty1).role(PartyRole.CLAIMANT).rank(1).build(),
                ClaimPartyEntity.builder().party(party).role(partyRole).rank(rank).build(),
                ClaimPartyEntity.builder().party(otherParty2).role(PartyRole.DEFENDANT).rank(1).build(),
                ClaimPartyEntity.builder().party(otherParty3).role(PartyRole.UNDERLESSEE_OR_MORTGAGEE).rank(1).build()
            ));

            // When
            String claimantPartyLabel = underTest.getPartyLabel(claimEntity, partyId);

            // Then
            assertThat(claimantPartyLabel).isEqualTo(expectedPartyLabel);
        }

        @Test
        void shouldThrowExceptionGettingPartyLabelForUnknownParty() {
            // Given
            UUID unknoenPartyId = UUID.randomUUID();
            PartyEntity otherParty1 = PartyEntity.builder().id(UUID.randomUUID()).build();
            PartyEntity otherParty2 = PartyEntity.builder().id(UUID.randomUUID()).build();
            PartyEntity otherParty3 = PartyEntity.builder().id(UUID.randomUUID()).build();

            when(claimEntity.getClaimParties()).thenReturn(List.of(
                ClaimPartyEntity.builder().party(otherParty1).role(PartyRole.CLAIMANT).rank(1).build(),
                ClaimPartyEntity.builder().party(otherParty2).role(PartyRole.DEFENDANT).rank(1).build(),
                ClaimPartyEntity.builder().party(otherParty3).role(PartyRole.UNDERLESSEE_OR_MORTGAGEE).rank(1).build()
            ));

            // When
            Throwable throwable = catchThrowable(() -> underTest.getPartyLabel(claimEntity, unknoenPartyId));

            // Then
            assertThat(throwable).isInstanceOf(PartyNotFoundException.class);
        }

        private static Stream<Arguments> partyLabelScenarios() {
            return Stream.of(
                // Role, rank, expected party label
                arguments(PartyRole.CLAIMANT, 3, "Claimant 3"),
                arguments(PartyRole.DEFENDANT, 8, "Defendant 8"),
                arguments(PartyRole.UNDERLESSEE_OR_MORTGAGEE, 2, null)
            );
        }

        private static Stream<Arguments> singleUnderlesseeScenarios() {
            AddressUK correspondenceAddress = mock(AddressUK.class);

            return Stream.of(
                argumentSet(
                    "Name and address not known",
                    UnderlesseeMortgageeDetails.builder()
                        .nameKnown(VerticalYesNo.NO)
                        .addressKnown(VerticalYesNo.NO)
                        .build(),
                    PartyEntity.builder()
                        .nameKnown(VerticalYesNo.NO)
                        .addressKnown(VerticalYesNo.NO)
                        .build()
                ),
                argumentSet(
                    "Name known, address not known",
                    UnderlesseeMortgageeDetails.builder()
                        .nameKnown(VerticalYesNo.YES)
                        .name("expected underlessee name")
                        .addressKnown(VerticalYesNo.NO)
                        .build(),
                    PartyEntity.builder()
                        .nameKnown(VerticalYesNo.YES)
                        .orgName("expected underlessee name")
                        .addressKnown(VerticalYesNo.NO)
                        .build()
                ),
                argumentSet(
                    "Name known, address known",
                    UnderlesseeMortgageeDetails.builder()
                        .nameKnown(VerticalYesNo.YES)
                        .name("expected underlessee name")
                        .addressKnown(VerticalYesNo.YES)
                        .address(correspondenceAddress)
                        .build(),
                    PartyEntity.builder()
                        .nameKnown(VerticalYesNo.YES)
                        .orgName("expected underlessee name")
                        .addressKnown(VerticalYesNo.YES)
                        .build()
                )
            );
        }
    }

    @Nested
    class CanSendEmailNotificationTests {

        @Test
        void shouldReturnTrueWhenAllConditionsMet() {
            PartyEntity party = PartyEntity.builder()
                .emailAddress("test@example.com")
                .contactPreferences(ContactPreferencesEntity.builder()
                                        .contactByEmail(VerticalYesNo.YES)
                                        .build())
                .build();

            boolean result = underTest.canSendEmailNotification(party, PartyRole.DEFENDANT);

            assertThat(result).isTrue();
        }

        @Test
        void shouldReturnTrueForClaimantWhenEmailIsPresent() {
            PartyEntity party = PartyEntity.builder()
                .emailAddress("test@example.com")
                .contactPreferences(ContactPreferencesEntity.builder()
                                        .contactByEmail(VerticalYesNo.NO)
                                        .build())
                .build();

            boolean result = underTest.canSendEmailNotification(party, PartyRole.CLAIMANT);

            assertThat(result).isTrue();
        }

        @Test
        void shouldReturnFalseWhenEmailIsNull() {
            PartyEntity party = PartyEntity.builder()
                .emailAddress(null)
                .contactPreferences(ContactPreferencesEntity.builder()
                                        .contactByEmail(VerticalYesNo.YES)
                                        .build())
                .build();

            boolean result = underTest.canSendEmailNotification(party, PartyRole.DEFENDANT);

            assertThat(result).isFalse();
        }

        @Test
        void shouldReturnFalseWhenContactPreferencesIsNull() {
            PartyEntity party = PartyEntity.builder()
                .emailAddress("test@example.com")
                .contactPreferences(null)
                .build();

            boolean result = underTest.canSendEmailNotification(party, PartyRole.DEFENDANT);

            assertThat(result).isFalse();
        }

        @Test
        void shouldReturnFalseWhenContactByEmailIsNull() {
            PartyEntity party = PartyEntity.builder()
                .emailAddress("test@example.com")
                .contactPreferences(ContactPreferencesEntity.builder()
                                        .contactByEmail(null)
                                        .build())
                .build();

            boolean result = underTest.canSendEmailNotification(party, PartyRole.DEFENDANT);

            assertThat(result).isFalse();
        }

        @Test
        void shouldReturnFalseWhenContactByEmailIsNo() {
            PartyEntity party = PartyEntity.builder()
                .emailAddress("test@example.com")
                .contactPreferences(ContactPreferencesEntity.builder()
                                        .contactByEmail(VerticalYesNo.NO)
                                        .build())
                .build();

            boolean result = underTest.canSendEmailNotification(party, PartyRole.DEFENDANT);

            assertThat(result).isFalse();
        }

        @Test
        void shouldReturnFalseForClaimantWhenEmailIsNull() {
            PartyEntity party = PartyEntity.builder()
                .emailAddress(null)
                .build();

            boolean result = underTest.canSendEmailNotification(party, PartyRole.CLAIMANT);

            assertThat(result).isFalse();
        }
    }

    @Nested
    class CreateClaimantStub {

        @Test
        void shouldAddClaimantCarryingOnlyTheOrganisation() {
            PcsCaseEntity caseEntity = new PcsCaseEntity();

            underTest.createClaimantStub(caseEntity);

            assertThat(caseEntity.getParties()).singleElement().satisfies(party -> {
                assertThat(party.getOrganisationId()).isEqualTo(ORG_ID);
                assertThat(party.getOrganisationProfileId()).isEqualTo("SOLICITOR_PROFILE");
                assertThat(party.getFirstName()).isNull();
                assertThat(party.getClaimParties()).isEmpty();
            });
        }

        @Test
        void shouldRejectCaseCreationWithoutAnOrganisation() {
            PcsCaseEntity caseEntity = new PcsCaseEntity();
            when(organisationService.getOrganisationDetailsForCurrentUser()).thenReturn(null);

            assertThatThrownBy(() -> underTest.createClaimantStub(caseEntity))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("Organisation must be provided");

            assertThat(caseEntity.getParties()).isEmpty();
        }

        @Test
        void shouldRejectCaseCreationWithoutOrganisationProfileId() {
            PcsCaseEntity caseEntity = new PcsCaseEntity();
            var orgDetails = OrganisationDetailsResponse.builder()
                .organisationIdentifier(ORG_ID)
                .organisationProfileIds(List.of())
                .build();
            when(organisationService.getOrganisationDetailsForCurrentUser()).thenReturn(orgDetails);

            assertThatThrownBy(() -> underTest.createClaimantStub(caseEntity))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("No organisation profile id found for organisation");

            assertThat(caseEntity.getParties()).isEmpty();
        }
    }
}
