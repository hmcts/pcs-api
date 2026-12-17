package uk.gov.hmcts.reform.pcs.notify.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import org.springframework.test.util.ReflectionTestUtils;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimMadeFor;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantInformation;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.OrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.DefendantResponseEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseNameFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.BasePersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.ClaimantBasePersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.CounterclaimPaymentRequiredPersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.CounterclaimPaymentSuccessPersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.CounterclaimPaymentSuccessPersonalisationLegalRep;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.NoticeOfChangeCompletedPersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.OrganisationBasePersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.ClaimBasePersonalisation;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mock.Strictness.LENIENT;
import static org.mockito.Mockito.when;

@DisplayName("NotificationPersonalisationFactory Tests")
@ExtendWith(MockitoExtension.class)
class NotificationPersonalisationFactoryTest {

    private static final long CASE_REFERENCE = 1234567890L;

    @Mock(strictness = LENIENT)
    private PartyService partyService;
    @Mock(strictness = LENIENT)
    private PcsCaseEntity pcsCaseEntity;
    @Mock(strictness = LENIENT)
    private AddressMapper addressMapper;
    @Mock(strictness = LENIENT)
    private FeatureToggleService featureToggleService;

    private NotificationPersonalisationFactory factory;

    @BeforeEach
    void setUp() {
        when(pcsCaseEntity.getCaseReference()).thenReturn(CASE_REFERENCE);
        ClaimEntity claim = new ClaimEntity();
        claim.addParty(createParty("Jane", "Smith"), PartyRole.CLAIMANT);
        claim.addParty(createParty("John", "Doe"), PartyRole.DEFENDANT);
        when(pcsCaseEntity.getClaims()).thenReturn(List.of(claim));

        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)).thenReturn(true);
        factory = new NotificationPersonalisationFactory(
            partyService, new AddressFormatter(), addressMapper, new CaseNameFormatter(), featureToggleService);
        ReflectionTestUtils.setField(factory, "frontendUrl", "frontEndUrl");
        ReflectionTestUtils.setField(factory, "manageCaseUrl", "manageCaseUrl");
    }

    @Nested
    @DisplayName("forDefendant")
    class ForDefendantTests {
        @Test
        @DisplayName("Should build correct base personalisation for defendant")
        void shouldBuildCorrectBasePersonalisation() {
            PartyEntity claimantParty = stubClaimantParty();
            PartyEntity defendantParty = stubDefendantParty();
            DefendantResponseEntity response = createDefendantResponse(claimantParty, defendantParty);

            ClaimBasePersonalisation result = factory.forDefendant(response);

            Map<String, Object> map = result.toMap();
            assertThat(map)
                .containsEntry("firstName", "John")
                .containsEntry("lastName", "Doe")
                .containsEntry("caseNumber", "1234-5678-90")
                .containsEntry("caseName", "Jane Smith vs John Doe")
                .containsEntry("claimantName", "JANE SMITH")
                .containsEntry("primaryDefendantName", "JOHN DOE")
                .containsEntry("nextStepUrl", "frontEndUrl/claims");
        }

        @Test
        @DisplayName("Should use organisation name for claimant if present")
        void shouldBuildBasePersonalisationWithOrgName() {
            PartyEntity claimantParty = stubClaimantParty();
            PartyEntity defendantParty = stubDefendantParty();
            DefendantResponseEntity response = createDefendantResponse(claimantParty, defendantParty);

            claimantParty.setFirstName(null);
            claimantParty.setLastName(null);
            claimantParty.setOrgName("Claimant Corp");

            ClaimBasePersonalisation result = factory.forDefendant(response);

            assertThat(result.toMap()).containsEntry("claimantName", "CLAIMANT CORP");
        }

        @Test
        @DisplayName("Should use organisation name as firstName when firstName is null for defendant")
        void shouldBuildBasePersonalisationWithDefendantOrgName() {
            PartyEntity claimantParty = stubClaimantParty();
            PartyEntity defendantParty = stubDefendantParty();
            defendantParty.setFirstName(null);
            defendantParty.setLastName(null);
            defendantParty.setOrgName("Defendant Corp");
            DefendantResponseEntity response = createDefendantResponse(claimantParty, defendantParty);

            ClaimBasePersonalisation result = factory.forDefendant(response);

            Map<String, Object> map = result.toMap();
            assertThat(map)
                .containsEntry("firstName", "Defendant Corp")
                .containsEntry("lastName", "");
        }

        @Test
        @DisplayName("Should greet a client claimant by display name as an organisation")
        void shouldGreetAClientClaimantAsAnOrganisation() {
            PartyEntity claimantParty = stubClaimantParty();
            ClaimEntity claim = createClaim(claimantParty);
            claim.setClaimMadeFor(ClaimMadeFor.A_CLIENT);

            Map<String, Object> map = factory.forClaimant(claim).toMap();

            assertThat(map)
                .containsEntry("firstName", "Jane Smith")
                .containsEntry("lastName", "")
                .containsEntry("claimantName", "JANE SMITH");
        }

        @Test
        @DisplayName("Should greet a client claimant by the firm name stored on the claim")
        void shouldGreetAClientClaimantByTheFirmName() {
            PartyEntity claimantParty = stubClaimantParty();
            ClaimEntity claim = createClaim(claimantParty);
            claim.setClaimMadeFor(ClaimMadeFor.A_CLIENT);
            claim.setLegalRepOrganisationName("Firm LLP");

            assertThat(factory.forClaimant(claim).toMap())
                .containsEntry("firstName", "Firm LLP")
                .containsEntry("claimantName", "JANE SMITH");
        }

        @Test
        @DisplayName("Should use PERSONS UNKNOWN when defendant name is not known")
        void shouldUsePersonsUnknownWhenDefendantNameNotKnown() {
            PartyEntity claimantParty = stubClaimantParty();
            PartyEntity defendantParty = stubDefendantParty(VerticalYesNo.NO);
            DefendantResponseEntity response = createDefendantResponse(claimantParty, defendantParty);

            ClaimBasePersonalisation result = factory.forDefendant(response);

            assertThat(result.toMap()).containsEntry("primaryDefendantName", "PERSONS UNKNOWN");
        }

        @Test
        @DisplayName("Should use PERSONS UNKNOWN when defendant name is missing")
        void shouldUsePersonsUnknownWhenDefendantNameMissing() {
            PartyEntity claimantParty = stubClaimantParty();
            PartyEntity defendantParty = stubDefendantParty(VerticalYesNo.NO);
            defendantParty.setNameKnown(null);
            DefendantResponseEntity response = createDefendantResponse(claimantParty, defendantParty);

            ClaimBasePersonalisation result = factory.forDefendant(response);

            assertThat(result.toMap()).containsEntry("primaryDefendantName", "PERSONS UNKNOWN");
        }
    }

    @Nested
    @DisplayName("forCitizenClaimant (ClaimEntity)")
    class ForCitizenClaimantTests {
        @Test
        @DisplayName("Should link a citizen claimant to their claim's dashboard in the citizen service")
        void shouldLinkToClaimantDashboard() {
            ClaimEntity claim = createClaim(stubClaimantParty());

            Map<String, Object> map = factory.forCitizenClaimant(claim).toMap();

            assertThat(map)
                .containsEntry("firstName", "Jane")
                .containsEntry("lastName", "Smith")
                .containsEntry("caseNumber", "1234-5678-90")
                .containsEntry("caseName", "Jane Smith vs John Doe")
                .containsEntry("nextStepUrl", "frontEndUrl/case/1234567890/claimant-dashboard");
        }
    }

    @Nested
    @DisplayName("enforcementDraftReminder")
    class EnforcementDraftReminderTests {

        @Test
        void shouldAddressWhoeverLastSavedTheApplicationWithTheDeletionDateAndLink() {
            EnforcementApplicationEntity enfApplication = EnforcementApplicationEntity.builder()
                .pcsCase(pcsCaseEntity)
                .lastSavedByFirstName("Sam")
                .lastSavedByLastName("Saver")
                .build();

            Map<String, Object> map = factory
                .enforcementDraftReminder(enfApplication, LocalDate.of(2026, 12, 17))
                .toMap();

            assertThat(map)
                .containsEntry("firstName", "Sam")
                .containsEntry("lastName", "Saver")
                .containsEntry("caseNumber", "1234-5678-90")
                .containsEntry("caseName", "Jane Smith vs John Doe")
                .containsEntry("deletionDate", "17 December 2026")
                .containsEntry("deletionDateCy", "17 Rhagfyr 2026")
                .containsEntry("nextStepUrl", "manageCaseUrl/cases/case-details/PCS/PCS/1234567890");
        }

        @Test
        void shouldSendTheDeletionDateInEnglishAndWelshAndBlankNamesWhenUnknown() {
            EnforcementApplicationEntity enfApplication = EnforcementApplicationEntity.builder()
                .pcsCase(pcsCaseEntity)
                .build();

            Map<String, Object> map = factory
                .enforcementDraftReminder(enfApplication, LocalDate.of(2026, 1, 5))
                .toMap();

            assertThat(map)
                .containsEntry("deletionDate", "5 January 2026")
                .containsEntry("deletionDateCy", "5 Ionawr 2026")
                .containsEntry("firstName", "")
                .containsEntry("lastName", "");
        }
    }

    @Nested
    @DisplayName("forClaimant (ClaimEntity)")
    class ForClaimantEntityTests {
        @Test
        @DisplayName("Should build correct personalisation for claimant")
        void shouldBuildCorrectPersonalisation() {
            PartyEntity claimantParty = stubClaimantParty();
            ClaimEntity claim = createClaim(claimantParty);

            ClaimBasePersonalisation result = factory.forClaimant(claim);

            Map<String, Object> map = result.toMap();
            assertThat(map)
                .containsEntry("firstName", "Jane")
                .containsEntry("lastName", "Smith")
                .containsEntry("caseNumber", "1234-5678-90")
                .containsEntry("caseName", "Jane Smith vs John Doe")
                .containsEntry("claimantName", "JANE SMITH")
                .containsEntry("primaryDefendantName", "JOHN DOE")
                .containsEntry("nextStepUrl", "manageCaseUrl/cases/case-details/PCS/PCS/1234567890#Case%20Parties");
        }

        @Test
        @DisplayName("Should use organisation name as firstName when firstName is null for claimant")
        void shouldBuildBasePersonalisationWithClaimantOrgName() {
            PartyEntity claimantParty = stubClaimantParty();
            claimantParty.setFirstName(null);
            claimantParty.setLastName(null);
            claimantParty.setOrgName("Claimant Corp");
            ClaimEntity claim = createClaim(claimantParty);

            ClaimBasePersonalisation result = factory.forClaimant(claim);

            Map<String, Object> map = result.toMap();
            assertThat(map)
                .containsEntry("firstName", "Claimant Corp")
                .containsEntry("lastName", "");
        }

        @Test
        @DisplayName("Should greet a client claimant by their own name when the claim has no firm name")
        void shouldGreetAClientClaimantByTheirNameWithoutAFirmName() {
            PartyEntity claimantParty = stubClaimantParty();
            ClaimEntity claim = createClaim(claimantParty);
            claim.setClaimMadeFor(ClaimMadeFor.A_CLIENT);
            claim.setLegalRepOrganisationName(" ");

            assertThat(factory.forClaimant(claim).toMap()).containsEntry("firstName", "Jane Smith");
        }

        @Test
        @DisplayName("Should use PERSONS UNKNOWN when defendant name is not known")
        void shouldUsePersonsUnknownWhenDefendantNameNotKnown() {
            PartyEntity claimantParty = stubClaimantParty();
            PartyEntity defendantParty = stubDefendantParty(VerticalYesNo.NO);
            ClaimEntity claim = createClaim(claimantParty, defendantParty);

            ClaimBasePersonalisation result = factory.forClaimant(claim);

            assertThat(result.toMap()).containsEntry("primaryDefendantName", "PERSONS UNKNOWN");
        }
    }

    @Nested
    @DisplayName("forClaimant (caseReference, PCSCase)")
    class ForClaimantPcsCaseTests {
        @Test
        @DisplayName("Should build correct claimant base personalisation")
        void shouldBuildCorrectClaimantBasePersonalisation() {
            PCSCase pcsCase = createPcsCase(VerticalYesNo.YES, "Jane Smith", "Override Name");

            ClaimantBasePersonalisation result = factory.forClaimant(CASE_REFERENCE, pcsCase);

            Map<String, Object> map = result.toMap();
            assertThat(map)
                .containsEntry("toLineClaimantName", "Jane Smith")
                .containsEntry("caseNumber", "1234-5678-90")
                .containsEntry("caseName", "Jane Smith vs John Doe")
                .containsEntry("claimantName", "JANE SMITH")
                .containsEntry("primaryDefendantName", "JOHN DOE")
                .containsEntry("nextStepUrl", "manageCaseUrl/cases/case-details/PCS/PCS/1234567890#Next%20steps");
        }

        @Test
        @DisplayName("Should address the firm and name the client when the claim is made for a client")
        void shouldAddressTheFirmAndNameTheClientWhenTheClaimIsForAClient() {
            PCSCase pcsCase = createPcsCase(VerticalYesNo.YES, "Firm name", null);
            pcsCase.setClaimMadeFor(ClaimMadeFor.A_CLIENT);
            pcsCase.privateLandlordClaim().setClientClaimantDetails(ClientClaimantDetails.builder()
                                                 .clientClaimantType(ClientClaimantType.ORGANISATION)
                                                 .organisationName("Acme Lettings Ltd")
                                                 .build());

            ClaimantBasePersonalisation result = factory.forClaimant(CASE_REFERENCE, pcsCase);

            assertThat(result.toMap())
                .containsEntry("toLineClaimantName", "Firm name")
                .containsEntry("caseName", "Acme Lettings Ltd vs John Doe")
                .containsEntry("claimantName", "ACME LETTINGS LTD");
        }

        @Test
        @DisplayName("Should address the firm by the fallback name the claim was started with")
        void shouldAddressTheFirmByTheFallbackName() {
            PCSCase pcsCase = createPcsCase(VerticalYesNo.YES, "Firm name", null);
            pcsCase.getClaimantInformation().setOrgNameFound(YesOrNo.NO);
            pcsCase.getClaimantInformation().setFallbackClaimantName("Typed Firm");
            pcsCase.setClaimMadeFor(ClaimMadeFor.A_CLIENT);
            pcsCase.privateLandlordClaim().setClientClaimantDetails(ClientClaimantDetails.builder()
                                                 .clientClaimantType(ClientClaimantType.ORGANISATION)
                                                 .organisationName("Acme Lettings Ltd")
                                                 .build());

            assertThat(factory.forClaimant(CASE_REFERENCE, pcsCase).toMap())
                .containsEntry("toLineClaimantName", "Typed Firm")
                .containsEntry("claimantName", "ACME LETTINGS LTD");
        }

        @Test
        @DisplayName("Should address the firm by the client name when there is no firm name")
        void shouldFallBackToTheClientNameWhenTheFirmNameIsNotFound() {
            PCSCase pcsCase = createPcsCase(VerticalYesNo.YES, "Firm name", null);
            pcsCase.setClaimantInformation(null);
            pcsCase.setClaimMadeFor(ClaimMadeFor.A_CLIENT);
            pcsCase.privateLandlordClaim().setClientClaimantDetails(ClientClaimantDetails.builder()
                                                 .clientClaimantType(ClientClaimantType.ORGANISATION)
                                                 .organisationName("Acme Lettings Ltd")
                                                 .build());

            assertThat(factory.forClaimant(CASE_REFERENCE, pcsCase).toMap())
                .containsEntry("toLineClaimantName", "Acme Lettings Ltd");
        }

        @Test
        @DisplayName("Should not fail for a draft with no client name and no claimant information")
        void shouldNotFailWithoutAnyClaimantName() {
            PCSCase pcsCase = createPcsCase(VerticalYesNo.YES, "Firm name", null);
            pcsCase.setClaimantInformation(null);

            assertThat(factory.forClaimant(CASE_REFERENCE, pcsCase).toMap())
                .containsEntry("claimantName", "");
        }

        @Test
        @DisplayName("Should keep the firm name out of a client draft that has no client name yet")
        void shouldKeepTheFirmNameOutOfAClientDraftWithoutAClientName() {
            PCSCase pcsCase = createPcsCase(VerticalYesNo.YES, "Firm name", null);
            pcsCase.setClaimMadeFor(ClaimMadeFor.A_CLIENT);

            assertThat(factory.forClaimant(CASE_REFERENCE, pcsCase).toMap())
                .containsEntry("toLineClaimantName", "Firm name")
                .containsEntry("claimantName", "")
                .doesNotContainEntry("caseName", "Firm name vs John Doe");
        }

        @Test
        @DisplayName("Should use the fallback claimant name when the My HMCTS organisation was not found")
        void shouldUseTheFallbackNameWhenTheOrganisationWasNotFound() {
            PCSCase pcsCase = createPcsCase(null, null, null);
            pcsCase.getClaimantInformation().setOrgNameFound(YesOrNo.NO);
            pcsCase.getClaimantInformation().setFallbackClaimantName("Typed Name");

            assertThat(factory.forClaimant(CASE_REFERENCE, pcsCase).toMap())
                .containsEntry("toLineClaimantName", "Typed Name")
                .containsEntry("claimantName", "TYPED NAME");
        }

        @Test
        @DisplayName("Should use overridden claimant name when name flag is NO")
        void shouldUseOverriddenClaimantNameWhenFlagIsNo() {
            PCSCase pcsCase = createPcsCase(VerticalYesNo.NO, "Jane Smith", "Override Name");

            ClaimantBasePersonalisation result = factory.forClaimant(CASE_REFERENCE, pcsCase);

            Map<String, Object> map = result.toMap();
            assertThat(map)
                .containsEntry("toLineClaimantName", "Override Name")
                .containsEntry("claimantName", "OVERRIDE NAME")
                .containsEntry("caseName", "Override Name vs John Doe");
        }

        @Test
        @DisplayName("Should default to claimant name when name flag is null")
        void shouldDefaultToClaimantNameWhenFlagIsNull() {
            PCSCase pcsCase = createPcsCase(null, "Jane Smith", "Override Name");

            ClaimantBasePersonalisation result = factory.forClaimant(CASE_REFERENCE, pcsCase);

            Map<String, Object> map = result.toMap();
            assertThat(map)
                .containsEntry("toLineClaimantName", "Jane Smith")
                .containsEntry("claimantName", "JANE SMITH")
                .containsEntry("caseName", "Jane Smith vs John Doe");
        }

        @Test
        @DisplayName("Should use PERSONS UNKNOWN when defendant name is not known")
        void shouldUsePersonsUnknownWhenDefendantNameNotKnown() {
            PCSCase pcsCase = createPcsCase(VerticalYesNo.YES, "Jane Smith", "Override Name");
            pcsCase.getDefendant1().setNameKnown(VerticalYesNo.NO);

            ClaimantBasePersonalisation result = factory.forClaimant(CASE_REFERENCE, pcsCase);

            Map<String, Object> map = result.toMap();
            assertThat(map)
                .containsEntry("primaryDefendantName", "PERSONS UNKNOWN")
                .containsEntry("caseName", "Jane Smith vs Persons unknown");
        }

        @Test
        @DisplayName("Should use PERSONS UNKNOWN when defendant name known is null")
        void shouldUsePersonsUnknownWhenDefendantNameKnownIsNull() {
            PCSCase pcsCase = createPcsCase(VerticalYesNo.YES, "Jane Smith", "Override Name");
            pcsCase.getDefendant1().setNameKnown(null);

            ClaimantBasePersonalisation result = factory.forClaimant(CASE_REFERENCE, pcsCase);

            Map<String, Object> map = result.toMap();
            assertThat(map)
                .containsEntry("primaryDefendantName", "PERSONS UNKNOWN")
                .containsEntry("caseName", "Jane Smith vs Persons unknown");
        }

        @Test
        @DisplayName("Should use PERSONS UNKNOWN when defendant first name is null")
        void shouldUsePersonsUnknownWhenDefendantFirstNameIsNull() {
            PCSCase pcsCase = createPcsCase(VerticalYesNo.YES, "Jane Smith", "Override Name");
            pcsCase.getDefendant1().setFirstName(null);

            ClaimantBasePersonalisation result = factory.forClaimant(CASE_REFERENCE, pcsCase);

            Map<String, Object> map = result.toMap();
            assertThat(map)
                .containsEntry("primaryDefendantName", "PERSONS UNKNOWN")
                .containsEntry("caseName", "Jane Smith vs Persons unknown");
        }

        @Test
        @DisplayName("Should use PERSONS UNKNOWN when defendant last name is null")
        void shouldUsePersonsUnknownWhenDefendantLastNameIsNull() {
            PCSCase pcsCase = createPcsCase(VerticalYesNo.YES, "Jane Smith", "Override Name");
            pcsCase.getDefendant1().setLastName(null);

            ClaimantBasePersonalisation result = factory.forClaimant(CASE_REFERENCE, pcsCase);

            Map<String, Object> map = result.toMap();
            assertThat(map)
                .containsEntry("primaryDefendantName", "PERSONS UNKNOWN")
                .containsEntry("caseName", "Jane Smith vs Persons unknown");
        }
    }

    @Nested
    @DisplayName("forParty")
    class ForPartyEntityTests {
        @Test
        @DisplayName("Should build correct personalisation for party")
        void shouldBuildCorrectPersonalisation() {
            PartyEntity partyEntity = createParty("Another", "Party");
            stubClaimantParty();
            stubDefendantParty();

            BasePersonalisation result = factory.forParty(partyEntity, pcsCaseEntity);

            Map<String, Object> map = result.toMap();
            assertThat(map)
                .containsEntry("firstName", "Another")
                .containsEntry("lastName", "Party")
                .containsEntry("caseNumber", "1234-5678-90")
                .containsEntry("caseName", "Jane Smith vs John Doe")
                .containsEntry("claimantName", "JANE SMITH")
                .containsEntry("primaryDefendantName", "JOHN DOE");
        }
    }

    @Nested
    @DisplayName("forLegalRepresentative")
    class ForLegalRepresentativeTests {

        @Test
        @DisplayName("Should build correct base personalisation for legal representative")
        void shouldBuildCorrectLegalRepresentativeBasePersonalisation() {
            OrganisationEntity organisationEntity = createOrganisation("hmcts");

            PartyEntity claimantParty = stubClaimantParty();
            PartyEntity defendantParty = stubDefendantParty();
            when(partyService.getPrimaryClaimantPartyEntity(pcsCaseEntity)).thenReturn(claimantParty);
            when(partyService.getPrimaryDefendantPartyEntity(pcsCaseEntity)).thenReturn(defendantParty);

            OrganisationBasePersonalisation result = factory.forOrganisation(organisationEntity,
                                                                             pcsCaseEntity);
            Map<String, Object> map = result.toMap();
            assertThat(map)
                .containsEntry("organisationName", "hmcts")
                .containsEntry("caseNumber", "1234-5678-90")
                .containsEntry("caseName", "Jane Smith vs John Doe")
                .containsEntry("claimantName", "JANE SMITH")
                .containsEntry("primaryDefendantName", "JOHN DOE")
                .doesNotContainKey("firstName")
                .doesNotContainKey("lastName");
        }
    }

    @Nested
    @DisplayName("counterclaimSuccess")
    class CounterclaimSuccessTests {
        @Test
        @DisplayName("Should include base fields and paymentReferenceNumber")
        void shouldIncludePaymentReferenceNumber() {
            PartyEntity claimantParty = stubClaimantParty();
            PartyEntity defendantParty = stubDefendantParty();
            DefendantResponseEntity response = createDefendantResponse(claimantParty, defendantParty);

            String paymentReference = "PAY-123";

            CounterclaimPaymentSuccessPersonalisation result = factory.counterclaimSuccess(response, paymentReference);

            Map<String, Object> map = result.toMap();
            assertThat(map)
                .containsEntry("paymentReferenceNumber", paymentReference)
                .containsEntry("firstName", "John")
                .containsEntry("lastName", "Doe")
                .containsEntry("claimantName", "JANE SMITH")
                .containsEntry("primaryDefendantName", "JOHN DOE")
                .containsEntry("caseName", "Jane Smith vs John Doe")
                .containsEntry("nextStepUrl", "frontEndUrl/claims");
        }
    }

    @Nested
    @DisplayName("counterclaimSuccessLegalRep")
    class CounterclaimSuccessForLegalRepTests {
        @Test
        @DisplayName("Should include base legal rep fields, organisationName, and paymentReferenceNumber")
        void shouldIncludePaymentReferenceNumberForLegalRep() {
            OrganisationEntity legalRepresentativeOrganisationEntity = createOrganisation("HMCTS");
            PartyEntity claimantParty = stubClaimantParty();
            PartyEntity defendantParty = stubDefendantParty();
            DefendantResponseEntity response = createDefendantResponse(claimantParty, defendantParty);

            String paymentReference = "PAY-456";

            CounterclaimPaymentSuccessPersonalisationLegalRep result = factory.counterclaimSuccessOrganisation(
                response, paymentReference, legalRepresentativeOrganisationEntity);

            Map<String, Object> map = result.toMap();
            assertThat(map)
                .containsEntry("paymentReferenceNumber", paymentReference)
                .containsEntry("claimantName", "JANE SMITH")
                .containsEntry("primaryDefendantName", "JOHN DOE")
                .containsEntry("caseName", "Jane Smith vs John Doe")
                .containsEntry("organisationName", "HMCTS");
        }
    }

    @Nested
    @DisplayName("noticeOfChangeCompleted")
    class NoticeOfChangeCompletedTests {

        @Test
        @DisplayName("Should include base fields and the formatted property address")
        void shouldIncludeFormattedPropertyAddress() {
            stubClaimantParty();
            stubDefendantParty();

            AddressEntity propertyAddress = new AddressEntity();
            when(pcsCaseEntity.getPropertyAddress()).thenReturn(propertyAddress);
            when(addressMapper.toAddressUK(propertyAddress)).thenReturn(AddressUK.builder()
                .addressLine1("10 Example Street")
                .postTown("Example Town")
                .postCode("EX1 2AB")
                .build());

            PartyEntity partyEntity = createParty("Another", "Party");
            NoticeOfChangeCompletedPersonalisation result =
                factory.noticeOfChangeCompleted(partyEntity, pcsCaseEntity);

            assertThat(result.toMap())
                .containsEntry("firstName", "Another")
                .containsEntry("caseNumber", "1234-5678-90")
                .containsEntry("claimantName", "JANE SMITH")
                .containsEntry("primaryDefendantName", "JOHN DOE")
                .containsEntry("caseName", "Jane Smith vs John Doe")
                .containsEntry("address", "10 Example Street, Example Town, EX1 2AB");
        }

        @Test
        @DisplayName("Should use an empty address when the case has no property address")
        void shouldUseEmptyAddressWhenPropertyAddressIsNull() {
            stubClaimantParty();
            stubDefendantParty();
            when(pcsCaseEntity.getPropertyAddress()).thenReturn(null);

            PartyEntity partyEntity = createParty("Another", "Party");
            assertThat(factory.noticeOfChangeCompleted(partyEntity, pcsCaseEntity).toMap())
                .containsEntry("address", "");
        }
    }

    @Nested
    @DisplayName("noticeOfChangeNoLongerRepresenting")
    class NoticeOfChangeNoLongerRepresentingTests {

        @Test
        @DisplayName("Should address the organisation, which has no personal name recorded")
        void shouldAddressTheOrganisation() {
            stubClaimantParty();
            stubDefendantParty();

            OrganisationEntity legalRepresentativeOrganisation =
                OrganisationEntity.builder()
                    .organisationName("Test Solicitors LLP")
                    .build();

            assertThat(factory.noticeOfChangeNoLongerRepresenting(
                legalRepresentativeOrganisation, pcsCaseEntity).toMap())
                .containsEntry("organisationName", "Test Solicitors LLP")
                .containsEntry("caseNumber", "1234-5678-90")
                .containsEntry("claimantName", "JANE SMITH")
                .containsEntry("primaryDefendantName", "JOHN DOE")
                .containsEntry("caseName", "Jane Smith vs John Doe");
        }

        @Test
        @DisplayName("Should fall back to an empty name when no organisation name is recorded")
        void shouldFallBackToEmptyNameWhenOrganisationNameIsMissing() {
            stubClaimantParty();
            stubDefendantParty();

            OrganisationEntity legalRepresentativeOrganisation =
                OrganisationEntity.builder().build();

            assertThat(factory.noticeOfChangeNoLongerRepresenting(
                legalRepresentativeOrganisation, pcsCaseEntity).toMap())
                .containsEntry("organisationName", "");
        }
    }

    @Nested
    @DisplayName("noticeOfChangeCompleteLegalRep")
    class NoticeOfChangeCompleteLegalRepTests {

        @Test
        @DisplayName("Should address the organisation and name the party it now represents")
        void shouldAddressTheOrganisationAndNameTheRepresentedParty() {
            stubClaimantParty();
            stubDefendantParty();

            OrganisationEntity legalRepresentativeOrganisation =
                OrganisationEntity.builder()
                    .organisationName("Test Solicitors LLP")
                    .build();

            assertThat(factory.noticeOfChangeCompleteLegalRep(
                legalRepresentativeOrganisation, createRepresentedDefendant("Sam", "Jones")).toMap())
                .containsEntry("organisationName", "Test Solicitors LLP")
                .containsEntry("partyName", "SAM JONES")
                .containsEntry("caseNumber", "1234-5678-90")
                .containsEntry("claimantName", "JANE SMITH")
                .containsEntry("primaryDefendantName", "JOHN DOE")
                .containsEntry("caseName", "Jane Smith vs John Doe");
        }

        private PartyEntity createRepresentedDefendant(String firstName, String lastName) {
            PartyEntity representedDefendant = createParty(firstName, lastName);
            representedDefendant.setPcsCase(pcsCaseEntity);
            return representedDefendant;
        }

        @Test
        @DisplayName("Should include organisation counterclaim details")
        void shouldIncludeCounterclaimDetailsForOrganisation() {
            stubClaimantParty();
            stubDefendantParty();

            OrganisationEntity organisationEntity = OrganisationEntity.builder().organisationName("HMCTS").build();
            CounterclaimPaymentRequiredPersonalisation result = factory
                .counterclaimPaymentRequired(organisationEntity, pcsCaseEntity);

            Map<String, Object> map = result.toMap();
            assertThat(map)
                .containsEntry("organisationName", "HMCTS")
                .containsEntry("claimantName", "JANE SMITH")
                .containsEntry("primaryDefendantName", "JOHN DOE")
                .containsEntry("caseName", "Jane Smith vs John Doe")
                .containsEntry("paymentUrl", "manageCaseUrl/cases/case-details/PCS/PCS/1234567890#Service%20Request");
        }

        @Test
        @DisplayName("Should include citizen counterclaim details")
        void shouldIncludeCounterclaimDetailsForCitizen() {
            PartyEntity claimantParty = stubClaimantParty();
            PartyEntity defendantParty = stubDefendantParty();

            DefendantResponseEntity response = createDefendantResponse(claimantParty, defendantParty);
            CounterclaimPaymentRequiredPersonalisation result = factory
                .counterclaimPaymentRequired(response);

            Map<String, Object> map = result.toMap();
            assertThat(map)
                .containsEntry("firstName", "John")
                .containsEntry("lastName", "Doe")
                .containsEntry("claimantName", "JANE SMITH")
                .containsEntry("primaryDefendantName", "JOHN DOE")
                .containsEntry("caseName", "Jane Smith vs John Doe")
                .containsEntry("paymentUrl", "frontEndUrl/claims");
        }
    }

    @Nested
    @DisplayName("counterclaimPaymentRequired")
    class CounterclaimPaymentRequiredTests {
        @Test
        @DisplayName("Should include base fields and paymentReferenceNumber")
        void shouldIncludePaymentUrl() {
            PartyEntity claimantParty = stubClaimantParty();
            PartyEntity defendantParty = stubDefendantParty();
            DefendantResponseEntity response = createDefendantResponse(claimantParty, defendantParty);

            CounterclaimPaymentRequiredPersonalisation result = factory.counterclaimPaymentRequired(response);

            Map<String, Object> map = result.toMap();
            assertThat(map)
                .containsEntry("paymentUrl", "frontEndUrl/claims")
                .containsEntry("firstName", "John")
                .containsEntry("claimantName", "JANE SMITH")
                .containsEntry("primaryDefendantName", "JOHN DOE")
                .containsEntry("caseName", "Jane Smith vs John Doe")
                .containsEntry("nextStepUrl", "frontEndUrl/claims")
                .containsEntry("caseNumber", "1234-5678-90");
        }
    }

    @Nested
    @DisplayName("formatCaseReference")
    class FormatCaseReferenceTests {

        @Test
        @DisplayName("Should return null when case reference is null")
        void shouldReturnNullWhenCaseReferenceIsNull() {
            assertThat(NotificationPersonalisationFactory.formatCaseReference(null)).isNull();
        }

        @Test
        @DisplayName("Should format case reference correctly")
        void shouldFormatCaseReferenceCorrectly() {
            assertThat(NotificationPersonalisationFactory.formatCaseReference("1234567812345678"))
                .isEqualTo("1234-5678-1234-5678");
        }
    }

    @Nested
    @DisplayName("getFormattedDraftCaseName")
    class GetFormattedDraftCaseNameTests {

        @Test
        @DisplayName("Should include both draft defendants")
        void shouldHandleTwoDefendants() {
            PCSCase pcsCase = createPcsCase(VerticalYesNo.YES, "Claimant Corp", null);
            pcsCase.setAddAnotherDefendant(VerticalYesNo.YES);
            pcsCase.setAdditionalDefendants(List.of(draftDefendant("Sam", "Jones")));

            assertThat(factory.forClaimant(CASE_REFERENCE, pcsCase).toMap())
                .containsEntry("caseName", "Claimant Corp vs John Doe and Sam Jones");
        }

        @Test
        @DisplayName("Should use Others for more than two draft defendants")
        void shouldHandleThreeDefendants() {
            PCSCase pcsCase = createPcsCase(VerticalYesNo.YES, "Claimant Corp", null);
            pcsCase.setAddAnotherDefendant(VerticalYesNo.YES);
            pcsCase.setAdditionalDefendants(List.of(
                draftDefendant("Sam", "Jones"), draftDefendant("Other", "Defendant")));

            assertThat(factory.forClaimant(CASE_REFERENCE, pcsCase).toMap())
                .containsEntry("caseName", "Claimant Corp vs John Doe, Sam Jones and Others");
        }

        @Test
        @DisplayName("Should ignore additional defendants when they are deselected")
        void shouldHandleDeselectedAdditionalDefendants() {
            PCSCase pcsCase = createPcsCase(VerticalYesNo.YES, "Claimant Corp", null);
            pcsCase.setAddAnotherDefendant(VerticalYesNo.NO);
            pcsCase.setAdditionalDefendants(List.of(draftDefendant("Sam", "Jones")));

            assertThat(factory.forClaimant(CASE_REFERENCE, pcsCase).toMap())
                .containsEntry("caseName", "Claimant Corp vs John Doe");
        }

        private ListValue<DefendantDetails> draftDefendant(String firstName, String lastName) {
            DefendantDetails defendant =  new DefendantDetails();
            defendant.setNameKnown(VerticalYesNo.YES);
            defendant.setFirstName(firstName);
            defendant.setLastName(lastName);
            return ListValue.<DefendantDetails>builder().value(defendant).build();
        }
    }

    @Nested
    @DisplayName("getFormattedCaseName")
    class GetFormattedCaseNameTests {

        @Test
        @DisplayName("Should select parties by role and preserve rank order")
        void shouldSelectPartiesByRoleAndRank() {
            PartyEntity claimant = stubClaimantParty();
            PartyEntity defendant = stubDefendantParty();
            ClaimEntity claim = createClaim(claimant, defendant);

            claim.addParty(createParty("Sam", "Jones"), PartyRole.DEFENDANT);
            claim.addParty(createParty("Other", "Defendant"), PartyRole.DEFENDANT);
            claim.addParty(createParty("Other Party", "One"), PartyRole.UNDERLESSEE_OR_MORTGAGEE);
            claim.addParty(createParty("Other Party", "Two"), PartyRole.LITIGATION_FRIEND);

            Collections.reverse(claim.getClaimParties());

            assertThat(factory.getFormattedCaseName(pcsCaseEntity))
                .isEqualTo("Jane Smith vs John Doe, Sam Jones and Others");
        }

        @Test
        @DisplayName("Should preserve organisation claimant name and unknown defendants")
        void shouldFormatOrganisationClaimantAndUnknownDefendants() {
            PartyEntity claimant = stubClaimantParty();
            claimant.setOrgName("Claimant Corp");
            PartyEntity defendant = stubDefendantParty(VerticalYesNo.NO);
            createClaim(claimant, defendant);

            assertThat(factory.getFormattedCaseName(pcsCaseEntity))
                .isEqualTo("Claimant Corp vs Persons unknown");
        }
    }

    @Nested
    @DisplayName("Release 1.4 feature flag")
    class Release14FeatureFlagTests {

        @Test
        @DisplayName("Should not format a case name when flag is disabled")
        void shouldNotFormatCaseNameWhenFlagIsDisabled() {
            when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)).thenReturn(false);
            when(pcsCaseEntity.getClaims()).thenReturn(List.of());
            PartyEntity claimant = stubClaimantParty();
            stubDefendantParty();

            assertThat(factory.forParty(claimant, pcsCaseEntity).toMap()).containsEntry("caseName", "");
        }

        @Test
        @DisplayName("Should not format draft case name when flag is disabled")
        void shouldNotFormatDraftCaseNameWhenFlagIsDisabled() {
            when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)).thenReturn(false);

            assertThat(factory.forClaimant(CASE_REFERENCE, createPcsCase(VerticalYesNo.YES,
                                                                         "Jane Smith", null)).toMap())
                .containsEntry("caseName", "");
        }

        @Test
        @DisplayName("Should retain the previous defendant payment link when flag is disabled")
        void shouldUsePreviousDefendantPaymentLinkWhenFlagIsDisabled() {
            when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)).thenReturn(false);
            DefendantResponseEntity response = createDefendantResponse(stubClaimantParty(), stubDefendantParty());

            assertThat(factory.counterclaimPaymentRequired(response).toMap())
                .containsEntry("paymentUrl",
                               "frontEndUrl/case/1234567890/respond-to-claim/counter-claim-application-fee-amount");
        }

        @Test
        @DisplayName("Should retain the previous legal rep payment link when flag is disabled")
        void shouldUsePreviousLegalRepPaymentLinkWhenFlagIsDisabled() {
            when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)).thenReturn(false);
            stubClaimantParty();
            stubDefendantParty();

            assertThat(factory.counterclaimPaymentRequired(createOrganisation("Solicitors Org"), pcsCaseEntity).toMap())
                .containsEntry("paymentUrl",
                               "frontEndUrl/case/1234567890/respond-to-claim/counter-claim-application-fee-amount");
        }
    }

    private PartyEntity stubClaimantParty() {
        PartyEntity claimantPartyEntity = createParty("Jane", "Smith");
        when(partyService.getPrimaryClaimantPartyEntity(pcsCaseEntity)).thenReturn(claimantPartyEntity);
        return claimantPartyEntity;
    }

    private PartyEntity stubDefendantParty() {
        return stubDefendantParty(VerticalYesNo.YES);
    }

    private PartyEntity stubDefendantParty(VerticalYesNo nameKnown) {
        PartyEntity defendantParty = createParty("John", "Doe");
        defendantParty.setNameKnown(nameKnown);
        when(partyService.getPrimaryDefendantPartyEntity(pcsCaseEntity)).thenReturn(defendantParty);
        return defendantParty;
    }

    @Test
    void shouldAddressAHearingNoticeEmailToThePartyWithTheCaseAndLoginLink() {
        stubClaimantParty();
        PartyEntity defendant = stubDefendantParty();

        assertThat(factory.hearingNotice(pcsCaseEntity, defendant, null).toMap())
            .containsEntry("firstName", "John")
            .containsEntry("lastName", "Doe")
            .containsEntry("caseNumber", "1234-5678-90")
            .containsEntry("claimantName", "JANE SMITH")
            .containsEntry("primaryDefendantName", "JOHN DOE")
            .containsEntry("loginUrl", "frontEndUrl")
            .containsKey("caseName");
    }

    @Test
    void shouldAddressAHearingNoticeEmailSentThroughALegalRepresentativeToTheFirm() {
        stubClaimantParty();
        PartyEntity defendant = stubDefendantParty();

        assertThat(factory.hearingNotice(pcsCaseEntity, defendant, createOrganisation("Solicitors Org")).toMap())
            .containsEntry("firstName", "Solicitors Org")
            .containsEntry("lastName", "")
            .containsEntry("primaryDefendantName", "JOHN DOE")
            .containsEntry("loginUrl", "frontEndUrl");
    }

    private PartyEntity createParty(String firstName, String lastName) {
        PartyEntity party = new PartyEntity();
        party.setId(UUID.randomUUID());
        party.setFirstName(firstName);
        party.setLastName(lastName);
        party.setNameKnown(VerticalYesNo.YES);
        return party;
    }

    private OrganisationEntity createOrganisation(String organisationName) {
        OrganisationEntity organisationEntity = new OrganisationEntity();
        organisationEntity.setId(1);
        organisationEntity.setOrganisationName(organisationName);
        return organisationEntity;
    }

    private ClaimEntity createClaim(PartyEntity claimantParty) {
        return createClaim(claimantParty, stubDefendantParty());
    }

    private ClaimEntity createClaim(PartyEntity claimantParty, PartyEntity defendantParty) {
        ClaimEntity claim = new ClaimEntity();
        claim.setPcsCase(pcsCaseEntity);

        claim.addParty(claimantParty, PartyRole.CLAIMANT);
        claim.addParty(defendantParty, PartyRole.DEFENDANT);
        when(pcsCaseEntity.getClaims()).thenReturn(List.of(claim));

        return claim;
    }

    private DefendantResponseEntity createDefendantResponse(PartyEntity claimantParty, PartyEntity defendantParty) {
        DefendantResponseEntity response = new DefendantResponseEntity();
        response.setId(1);
        response.setPcsCase(pcsCaseEntity);
        response.setParty(defendantParty);
        response.setClaim(createClaim(claimantParty, defendantParty));
        return response;
    }

    private PCSCase createPcsCase(VerticalYesNo nameFlag, String claimantName, String overriddenName) {
        ClaimantInformation claimantInformation = new ClaimantInformation();
        claimantInformation.setIsClaimantNameCorrect(nameFlag);
        claimantInformation.setClaimantName(claimantName);
        claimantInformation.setOverriddenClaimantName(overriddenName);

        DefendantDetails defendant = new DefendantDetails();
        defendant.setNameKnown(VerticalYesNo.YES);
        defendant.setFirstName("John");
        defendant.setLastName("Doe");

        return PCSCase.builder()
            .claimantInformation(claimantInformation)
            .defendant1(defendant)
            .build();
    }
}
