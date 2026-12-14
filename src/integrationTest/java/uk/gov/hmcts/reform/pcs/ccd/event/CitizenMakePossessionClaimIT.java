package uk.gov.hmcts.reform.pcs.ccd.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kagkarlsson.scheduler.ScheduledExecution;
import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.serializer.JacksonSerializer;
import com.google.common.collect.ImmutableSet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import uk.gov.hmcts.ccd.sdk.ConfigBuilderImpl;
import uk.gov.hmcts.ccd.sdk.ResolvedCCDConfig;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.Event;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.api.callback.MidEvent;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport.Actor;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.CitizenClaimRentProofType;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimAdditionalClaimant;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimClaimant;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimDefendant;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimEligibility;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimGroundReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimNotice;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimNoticeMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimNoticeType;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimOtherInformation;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimOtherInformation;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimOtherTenancyGroundReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRegulatedGroundReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentArrears;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentPeriodEntry;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimServiceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimTenancy;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimTenancyType;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimWalesGroundReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimWeekday;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimWhoIsClaiming;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimantKind;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.EstateManagementGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.MandatoryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.UploadedDocumentChecklistType;
import uk.gov.hmcts.reform.pcs.ccd.page.citizenmakepossessionclaim.CitizenMakePossessionClaimDraftSavePage;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.notify.model.SendEmailTaskData;
import uk.gov.hmcts.reform.pcs.notify.service.NotificationPersonalisationFactory;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.reset;
import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenCreatePossessionClaim.SERVICE_NOT_AVAILABLE;
import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenMakePossessionClaim.CASE_ACCESS_DENIED;
import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenMakePossessionClaim.DRAFT_CHANGED;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.citizenCreatePossessionClaim;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.citizenMakePossessionClaim;

/**
 * A self-represented private landlord opens the claim they created, which reads its draft for the task list, and saves
 * their answers to it page by page.
 */
@DisplayName("Citizen make possession claim")
@PcsCcdEventTest
class CitizenMakePossessionClaimIT extends AbstractPostgresContainerIT {

    private static final AddressUK ENGLISH_PROPERTY = AddressUK.builder()
        .addressLine1("1 Test Street").postTown("Bradford").postCode("BD10 0JB").build();
    private static final AddressUK WELSH_PROPERTY = AddressUK.builder()
        .addressLine1("1 Test Street").postTown("Llanfairfechan").postCode("LL33 0HA").build();

    @Autowired
    private CcdEventTestSupport<PCSCase, State> events;
    @Autowired
    private FeatureToggleService featureToggleService;
    @Autowired
    private SecurityContextService securityContextService;
    @Autowired
    private CitizenMakePossessionClaim citizenMakePossessionClaimEvent;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private SchedulerClient schedulerClient;
    @Autowired
    private ObjectMapper objectMapper;

    private Actor landlord;
    private long caseReference;

    @BeforeEach
    void setUp() {
        landlord = events.registerActor("Lee", "Landlord", "citizen");
        doReturn(true).when(featureToggleService).isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM);
        caseReference = createdClaim();
    }

    @Test
    @DisplayName("starts for the landlord who created the claim, with the draft and the case's address and country")
    void startsWithTheDraftForTheClaimCreator() {
        CitizenPossessionClaim claim = events.start(caseReference, citizenMakePossessionClaim.name())
            .as(landlord).startExpectingSuccess().caseData().getCitizenPossessionClaim();

        assertThat(claim.getPropertyAddress().getPostCode()).isEqualTo("BD10 0JB");
        assertThat(claim.getEligibility().getClaimantType()).isEqualTo(ClaimantType.PRIVATE_LANDLORD);
        assertThat(claim.getEligibility().getWhoIsClaiming()).isEqualTo(CitizenClaimWhoIsClaiming.MYSELF);
        assertThat(claim.getEligibility().getLegislativeCountry()).isEqualTo(LegislativeCountry.ENGLAND);
    }

    @Test
    @DisplayName("does not start for another citizen")
    void doesNotStartForAnotherCitizen() {
        Actor otherCitizen = events.registerActor("Olive", "Other", "citizen");

        assertThat(events.start(caseReference, citizenMakePossessionClaim.name()).as(otherCitizen).start().errors())
            .containsExactly(CASE_ACCESS_DENIED);
    }

    @Test
    @DisplayName("does not start while the journey is switched off")
    void doesNotStartWhileTheJourneyIsOff() {
        doReturn(false).when(featureToggleService).isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM);

        assertThat(events.start(caseReference, citizenMakePossessionClaim.name()).as(landlord).start().errors())
            .containsExactly(SERVICE_NOT_AVAILABLE);
    }

    @Test
    @DisplayName("refuses to submit the claim, which is not offered yet")
    void refusesToSubmit() {
        var rejected = events.event(caseReference, citizenMakePossessionClaim.name(), PCSCase.builder().build())
            .as(landlord).submitExpectingErrors();

        assertThat(rejected.errors()).containsExactly(SERVICE_NOT_AVAILABLE);
    }

    @Test
    @DisplayName("saves the claimant's answers as the draft, which the next start reads at the version the save gave")
    void savesTheDraftAtANewVersion() {
        Long shownVersion = startedClaim().getDraftVersion();

        AboutToStartOrSubmitResponse<PCSCase, State> saved = saveDraft(claimFrom(shownVersion, "Billy"));

        assertThat(saved.getErrors()).isNullOrEmpty();
        CitizenPossessionClaim echoed = saved.getData().getCitizenPossessionClaim();
        assertThat(echoed.getDraftVersion()).isNotNull().isNotEqualTo(shownVersion);
        assertThat(echoed.getPropertyAddress().getPostCode()).isEqualTo("BD10 0JB");
        CitizenPossessionClaim reread = startedClaim();
        assertThat(reread.getClaimant().getFirstName()).isEqualTo("Billy");
        assertThat(reread.getClaimant().getIndividualOrOrganisation()).isEqualTo(CitizenClaimantKind.INDIVIDUAL);
        assertThat(reread.getDraftVersion()).isEqualTo(echoed.getDraftVersion());
        assertThat(reread.getEligibility().getWhoIsClaiming()).isEqualTo(CitizenClaimWhoIsClaiming.MYSELF);
    }

    @Test
    @DisplayName("saves a registered company claimant's name, which the next start reads")
    void savesACompanyClaimantsName() {
        CitizenPossessionClaim company = claimFrom(startedClaim().getDraftVersion(), null);
        company.setClaimant(CitizenClaimClaimant.builder()
                                .individualOrOrganisation(CitizenClaimantKind.ORGANISATION)
                                .organisationName("Landlord Lettings Ltd")
                                .build());

        assertThat(saveDraft(company).getErrors()).isNullOrEmpty();

        CitizenClaimClaimant reread = startedClaim().getClaimant();
        assertThat(reread.getIndividualOrOrganisation()).isEqualTo(CitizenClaimantKind.ORGANISATION);
        assertThat(reread.getOrganisationName()).isEqualTo("Landlord Lettings Ltd");
        assertThat(reread.getFirstName()).isNull();
    }

    @Test
    @DisplayName("saves the claimant's postal address and contact preferences, which the next start reads")
    void savesTheClaimantsContactDetails() {
        CitizenPossessionClaim contactDetails = claimFrom(startedClaim().getDraftVersion(), "Billy");
        contactDetails.getClaimant().setAddress(AddressUK.builder()
                                                    .addressLine1("2 Landlord Lane").postTown("Leeds")
                                                    .postCode("LS1 1AA").build());
        contactDetails.getClaimant().setContactByEmail(VerticalYesNo.NO);
        contactDetails.getClaimant().setEmailAddress("lettings@example.com");
        contactDetails.getClaimant().setContactByPhone(VerticalYesNo.YES);
        contactDetails.getClaimant().setPhoneNumber("01234 567890");
        contactDetails.getClaimant().setContactByText(VerticalYesNo.YES);
        contactDetails.getClaimant().setTextMessageNumber("07700 900123");

        assertThat(saveDraft(contactDetails).getErrors()).isNullOrEmpty();

        CitizenPossessionClaim reread = startedClaim();
        CitizenClaimClaimant claimant = reread.getClaimant();
        assertThat(claimant.getAddress().getAddressLine1()).isEqualTo("2 Landlord Lane");
        assertThat(claimant.getAddress().getPostCode()).isEqualTo("LS1 1AA");
        assertThat(claimant.getContactByEmail()).isEqualTo(VerticalYesNo.NO);
        assertThat(claimant.getEmailAddress()).isEqualTo("lettings@example.com");
        assertThat(claimant.getContactByPhone()).isEqualTo(VerticalYesNo.YES);
        assertThat(claimant.getPhoneNumber()).isEqualTo("01234 567890");
        assertThat(claimant.getContactByText()).isEqualTo(VerticalYesNo.YES);
        assertThat(claimant.getTextMessageNumber()).isEqualTo("07700 900123");
        assertThat(reread.getPropertyAddress().getPostCode()).isEqualTo("BD10 0JB");
    }

    @Test
    @DisplayName("saves whether anyone else is claiming with the claimant, which the next start reads")
    void savesWhetherThereAreOtherClaimants() {
        CitizenPossessionClaim otherClaimants = claimFrom(startedClaim().getDraftVersion(), "Billy");
        otherClaimants.getClaimant().setMultipleClaimants(VerticalYesNo.NO);

        assertThat(saveDraft(otherClaimants).getErrors()).isNullOrEmpty();

        assertThat(startedClaim().getClaimant().getMultipleClaimants()).isEqualTo(VerticalYesNo.NO);
        assertThat(storedDraftJson()).contains("\"multipleClaimants\":\"NO\"");
    }

    @Test
    @DisplayName("saves an individual and a company claiming with the claimant, which the next start reads")
    void savesTheAdditionalClaimants() {
        CitizenPossessionClaim withClaimants = claimFrom(startedClaim().getDraftVersion(), "Billy");
        withClaimants.getClaimant().setMultipleClaimants(VerticalYesNo.YES);
        withClaimants.setAdditionalClaimantsConfirmed(VerticalYesNo.YES);
        withClaimants.setAdditionalClaimants(List.of(
            ListValue.<CitizenClaimAdditionalClaimant>builder().id("1").value(
                CitizenClaimAdditionalClaimant.builder()
                    .individualOrOrganisation(CitizenClaimantKind.INDIVIDUAL)
                    .firstName("Pat").lastName("Jones")
                    .address(AddressUK.builder().addressLine1("4 Partner Place").postTown("Leeds")
                                 .postCode("LS2 2BB").build())
                    .emailAddress("pat@example.com")
                    .contactByPhone(VerticalYesNo.YES).phoneNumber("01234 111222")
                    .contactByText(VerticalYesNo.YES).textMessageNumber("07700 900982")
                    .build()).build(),
            ListValue.<CitizenClaimAdditionalClaimant>builder().id("2").value(
                CitizenClaimAdditionalClaimant.builder()
                    .individualOrOrganisation(CitizenClaimantKind.ORGANISATION)
                    .organisationName("Co-Owners Ltd")
                    .address(AddressUK.builder().addressLine1("5 Business Park").postTown("York")
                                 .postCode("YO1 7HH").build())
                    .contactByPhone(VerticalYesNo.NO)
                    .contactByText(VerticalYesNo.NO)
                    .build()).build()));

        assertThat(saveDraft(withClaimants).getErrors()).isNullOrEmpty();

        CitizenPossessionClaim reread = startedClaim();
        assertThat(reread.getClaimant().getMultipleClaimants()).isEqualTo(VerticalYesNo.YES);
        assertThat(reread.getAdditionalClaimantsConfirmed()).isEqualTo(VerticalYesNo.YES);
        List<ListValue<CitizenClaimAdditionalClaimant>> claimants = reread.getAdditionalClaimants();
        assertThat(claimants).extracting(ListValue::getId).containsExactly("1", "2");
        CitizenClaimAdditionalClaimant individual = claimants.get(0).getValue();
        assertThat(individual.getIndividualOrOrganisation()).isEqualTo(CitizenClaimantKind.INDIVIDUAL);
        assertThat(individual.getFirstName()).isEqualTo("Pat");
        assertThat(individual.getLastName()).isEqualTo("Jones");
        assertThat(individual.getOrganisationName()).isNull();
        assertThat(individual.getAddress().getAddressLine1()).isEqualTo("4 Partner Place");
        assertThat(individual.getAddress().getPostCode()).isEqualTo("LS2 2BB");
        assertThat(individual.getEmailAddress()).isEqualTo("pat@example.com");
        assertThat(individual.getContactByPhone()).isEqualTo(VerticalYesNo.YES);
        assertThat(individual.getPhoneNumber()).isEqualTo("01234 111222");
        assertThat(individual.getContactByText()).isEqualTo(VerticalYesNo.YES);
        assertThat(individual.getTextMessageNumber()).isEqualTo("07700 900982");
        CitizenClaimAdditionalClaimant company = claimants.get(1).getValue();
        assertThat(company.getIndividualOrOrganisation()).isEqualTo(CitizenClaimantKind.ORGANISATION);
        assertThat(company.getOrganisationName()).isEqualTo("Co-Owners Ltd");
        assertThat(company.getFirstName()).isNull();
        assertThat(company.getAddress().getPostCode()).isEqualTo("YO1 7HH");
        assertThat(company.getEmailAddress()).isNull();
        assertThat(company.getContactByPhone()).isEqualTo(VerticalYesNo.NO);
        assertThat(company.getContactByText()).isEqualTo(VerticalYesNo.NO);
        assertThat(storedDraftJson()).contains("\"organisationName\":\"Co-OwnersLtd\"");
    }

    @Test
    @DisplayName("saves the defendants' names, or that a name is not known, and their addresses for service")
    void savesTheDefendants() {
        CitizenPossessionClaim withDefendants = claimFrom(startedClaim().getDraftVersion(), "Billy");
        withDefendants.setDefendants(List.of(
            ListValue.<CitizenClaimDefendant>builder().id("1").value(
                CitizenClaimDefendant.builder()
                    .nameKnown(VerticalYesNo.YES).firstName("Sam").lastName("Smith")
                    .addressKnown(VerticalYesNo.YES).addressSameAsProperty(VerticalYesNo.YES)
                    .build()).build(),
            ListValue.<CitizenClaimDefendant>builder().id("2").value(
                CitizenClaimDefendant.builder()
                    .nameKnown(VerticalYesNo.NO)
                    .addressKnown(VerticalYesNo.YES).addressSameAsProperty(VerticalYesNo.NO)
                    .address(AddressUK.builder().addressLine1("3 Elsewhere Road").postTown("York")
                                 .postCode("YO1 7HH").build())
                    .build()).build()));
        withDefendants.setDefendantsConfirmed(VerticalYesNo.NO);

        assertThat(saveDraft(withDefendants).getErrors()).isNullOrEmpty();

        assertThat(startedClaim().getDefendantsConfirmed()).isEqualTo(VerticalYesNo.NO);
        List<ListValue<CitizenClaimDefendant>> reread = startedClaim().getDefendants();
        assertThat(reread).extracting(ListValue::getId).containsExactly("1", "2");
        CitizenClaimDefendant named = reread.get(0).getValue();
        assertThat(named.getNameKnown()).isEqualTo(VerticalYesNo.YES);
        assertThat(named.getFirstName()).isEqualTo("Sam");
        assertThat(named.getLastName()).isEqualTo("Smith");
        assertThat(named.getAddressSameAsProperty()).isEqualTo(VerticalYesNo.YES);
        assertThat(named.getAddress()).isNull();
        CitizenClaimDefendant unnamed = reread.get(1).getValue();
        assertThat(unnamed.getNameKnown()).isEqualTo(VerticalYesNo.NO);
        assertThat(unnamed.getFirstName()).isNull();
        assertThat(unnamed.getAddressKnown()).isEqualTo(VerticalYesNo.YES);
        assertThat(unnamed.getAddressSameAsProperty()).isEqualTo(VerticalYesNo.NO);
        assertThat(unnamed.getAddress().getAddressLine1()).isEqualTo("3 Elsewhere Road");
        assertThat(unnamed.getAddress().getPostCode()).isEqualTo("YO1 7HH");
    }

    @Test
    @DisplayName("saves that the defendants list is confirmed, and reopened when a defendant is added")
    void savesTheConfirmedListOfDefendants() {
        CitizenPossessionClaim confirmed = claimFrom(startedClaim().getDraftVersion(), "Billy");
        confirmed.setDefendants(List.of(namedDefendant("1", "Sam"), namedDefendant("2", "Alex")));
        confirmed.setAdditionalDefendants(VerticalYesNo.YES);
        confirmed.setDefendantsConfirmed(VerticalYesNo.YES);
        confirmed.setConfirmedSections(Set.of(CitizenClaimSection.DEFENDANT));

        assertThat(saveDraft(confirmed).getErrors()).isNullOrEmpty();

        CitizenPossessionClaim reread = startedClaim();
        assertThat(reread.getDefendants()).hasSize(2);
        assertThat(reread.getAdditionalDefendants()).isEqualTo(VerticalYesNo.YES);
        assertThat(reread.getDefendantsConfirmed()).isEqualTo(VerticalYesNo.YES);
        assertThat(reread.getConfirmedSections()).containsExactly(CitizenClaimSection.DEFENDANT);
        assertThat(storedDraftJson()).contains("\"confirmedSections\":[\"defendant-cya\"]");

        reread.setDefendants(List.of(namedDefendant("1", "Sam"), namedDefendant("2", "Alex"),
                                     namedDefendant("3", "Jo")));
        reread.setDefendantsConfirmed(VerticalYesNo.NO);
        reread.setConfirmedSections(Set.of());
        assertThat(saveDraft(reread).getErrors()).isNullOrEmpty();

        CitizenPossessionClaim reopened = startedClaim();
        assertThat(reopened.getDefendants()).hasSize(3);
        assertThat(reopened.getAdditionalDefendants()).isEqualTo(VerticalYesNo.YES);
        assertThat(reopened.getDefendantsConfirmed()).isEqualTo(VerticalYesNo.NO);
        assertThat(reopened.getConfirmedSections()).isEmpty();
    }

    @Test
    @DisplayName("saves the tenancy type, start date and agreement answers, which the next start reads")
    void savesTheTenancy() {
        CitizenPossessionClaim withTenancy = claimFrom(startedClaim().getDraftVersion(), "Billy");
        withTenancy.setTenancy(CitizenClaimTenancy.builder()
            .tenancyType(CitizenClaimTenancyType.OTHER)
            .otherTenancyTypeDetails("Licence to occupy")
            .tenancyStartDate(LocalDate.of(2023, 4, 1))
            .tenancyAgreementAvailable(VerticalYesNo.YES)
            .tenancyAgreementDocuments(List.of(ListValue.<Document>builder().id("1").value(
                Document.builder()
                    .url("http://dm-store/documents/agreement.pdf")
                    .binaryUrl("http://dm-store/documents/agreement.pdf/binary")
                    .filename("agreement.pdf")
                    .build()).build()))
            .build());

        assertThat(saveDraft(withTenancy).getErrors()).isNullOrEmpty();

        CitizenClaimTenancy reread = startedClaim().getTenancy();
        assertThat(reread.getTenancyType()).isEqualTo(CitizenClaimTenancyType.OTHER);
        assertThat(reread.getOtherTenancyTypeDetails()).isEqualTo("Licence to occupy");
        assertThat(reread.getTenancyStartDate()).isEqualTo(LocalDate.of(2023, 4, 1));
        assertThat(reread.getTenancyAgreementAvailable()).isEqualTo(VerticalYesNo.YES);
        assertThat(reread.getTenancyAgreementDocuments()).hasSize(1);
        assertThat(reread.getTenancyAgreementDocuments().getFirst().getValue().getFilename())
            .isEqualTo("agreement.pdf");
        assertThat(storedDraftJson()).contains("\"tenancyType\":\"OTHER\"");
    }

    @Test
    @DisplayName("saves the assured, regulated, other tenancy and excluded grounds with their reasons")
    void savesTheGrounds() {
        CitizenPossessionClaim withGrounds = claimFrom(startedClaim().getDraftVersion(), "Billy");
        withGrounds.setGrounds(CitizenClaimGrounds.builder()
            .hasRentArrearsGrounds(VerticalYesNo.YES)
            .rentArrearsGrounds(Set.of(PrivateLandlordAssuredGround.GROUND_8, PrivateLandlordAssuredGround.GROUND_10))
            .hasOtherGrounds(VerticalYesNo.YES)
            .otherGrounds(Set.of(PrivateLandlordAssuredGround.GROUND_14, PrivateLandlordAssuredGround.OTHER))
            .otherGroundsDetails("Another reason")
            .groundReasons(List.of(ListValue.<CitizenClaimGroundReason>builder().id("1").value(
                CitizenClaimGroundReason.builder()
                    .ground(PrivateLandlordAssuredGround.GROUND_14).reason("Noise every night").build()).build()))
            .hasExcludedGrounds(VerticalYesNo.YES)
            .excludedGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL))
            .excludedOtherGroundDetails("Other excluded detail")
            .excludedReason("Excluded reason")
            .otherTenancyGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.ABSOLUTE_GROUNDS))
            .otherTenancyGroundReasons(List.of(ListValue.<CitizenClaimOtherTenancyGroundReason>builder().id("1")
                .value(CitizenClaimOtherTenancyGroundReason.builder()
                           .ground(IntroductoryDemotedOrOtherGrounds.ABSOLUTE_GROUNDS)
                           .reason("Serious offence").build()).build()))
            .regulatedGrounds(Set.of(PrivateLandlordRegulatedGround.REGULATED_GROUND_1,
                                     PrivateLandlordRegulatedGround.REGULATED_GROUND_11))
            .regulatedGroundReasons(List.of(ListValue.<CitizenClaimRegulatedGroundReason>builder().id("1")
                .value(CitizenClaimRegulatedGroundReason.builder()
                           .ground(PrivateLandlordRegulatedGround.REGULATED_GROUND_11)
                           .reason("Owner returning").build()).build()))
            .build());

        assertThat(saveDraft(withGrounds).getErrors()).isNullOrEmpty();

        CitizenClaimGrounds reread = startedClaim().getGrounds();
        assertThat(reread.getHasRentArrearsGrounds()).isEqualTo(VerticalYesNo.YES);
        assertThat(reread.getRentArrearsGrounds())
            .containsExactlyInAnyOrder(PrivateLandlordAssuredGround.GROUND_8, PrivateLandlordAssuredGround.GROUND_10);
        assertThat(reread.getOtherGrounds())
            .containsExactlyInAnyOrder(PrivateLandlordAssuredGround.GROUND_14, PrivateLandlordAssuredGround.OTHER);
        assertThat(reread.getOtherGroundsDetails()).isEqualTo("Another reason");
        assertThat(reread.getGroundReasons()).hasSize(1);
        assertThat(reread.getGroundReasons().getFirst().getValue().getGround())
            .isEqualTo(PrivateLandlordAssuredGround.GROUND_14);
        assertThat(reread.getGroundReasons().getFirst().getValue().getReason()).isEqualTo("Noise every night");
        assertThat(reread.getHasExcludedGrounds()).isEqualTo(VerticalYesNo.YES);
        assertThat(reread.getExcludedGrounds()).containsExactly(IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL);
        assertThat(reread.getExcludedOtherGroundDetails()).isEqualTo("Other excluded detail");
        assertThat(reread.getExcludedReason()).isEqualTo("Excluded reason");
        assertThat(reread.getOtherTenancyGrounds()).containsExactly(IntroductoryDemotedOrOtherGrounds.ABSOLUTE_GROUNDS);
        assertThat(reread.getOtherTenancyGroundReasons().getFirst().getValue().getReason())
            .isEqualTo("Serious offence");
        assertThat(reread.getRegulatedGrounds()).containsExactlyInAnyOrder(
            PrivateLandlordRegulatedGround.REGULATED_GROUND_1, PrivateLandlordRegulatedGround.REGULATED_GROUND_11);
        assertThat(reread.getRegulatedGroundReasons().getFirst().getValue().getGround())
            .isEqualTo(PrivateLandlordRegulatedGround.REGULATED_GROUND_11);
        assertThat(reread.getRegulatedGroundReasons().getFirst().getValue().getReason()).isEqualTo("Owner returning");
    }

    @Test
    @DisplayName("saves the rent arrears, the rent statement and its uploaded documents, and reads them back")
    void savesTheRentArrears() {
        CitizenPossessionClaim withRentArrears = claimFrom(startedClaim().getDraftVersion(), "Billy");
        withRentArrears.setRentArrears(CitizenClaimRentArrears.builder()
            .rentAmount(new BigDecimal("1000.00"))
            .rentFrequency(RentPaymentFrequency.WEEKLY)
            .rentDueWeekday(CitizenClaimWeekday.MONDAY)
            .currentArrears(new BigDecimal("2500.50"))
            .currentArrearsDate(LocalDate.of(2026, 12, 9))
            .proofType(CitizenClaimRentProofType.TABLE)
            .rentHistoryTable(List.of(ListValue.<CitizenClaimRentPeriodEntry>builder().id("row-1").value(
                CitizenClaimRentPeriodEntry.builder()
                    .periodStart(LocalDate.of(2026, 11, 2)).dateDue(LocalDate.of(2026, 11, 2))
                    .amountDue(new BigDecimal("1000.00"))
                    .datePaid(LocalDate.of(2026, 11, 4)).amountPaid(new BigDecimal("400.00"))
                    .build()).build()))
            .rentStatementDocuments(List.of(ListValue.<Document>builder().id("doc-1").value(
                Document.builder().url("http://dm-store/documents/1")
                    .binaryUrl("http://dm-store/documents/1/binary").filename("statement.pdf").build()).build()))
            .moneyJudgmentWanted(VerticalYesNo.NO)
            .recoverySteps("Sent two letters")
            .build());
        withRentArrears.setConfirmedSections(Set.of(CitizenClaimSection.ARREARS));

        assertThat(saveDraft(withRentArrears).getErrors()).isNullOrEmpty();

        CitizenPossessionClaim reread = startedClaim();
        CitizenClaimRentArrears rentArrears = reread.getRentArrears();
        assertThat(rentArrears.getRentAmount()).isEqualByComparingTo("1000.00");
        assertThat(rentArrears.getRentFrequency()).isEqualTo(RentPaymentFrequency.WEEKLY);
        assertThat(rentArrears.getRentDueWeekday()).isEqualTo(CitizenClaimWeekday.MONDAY);
        assertThat(rentArrears.getCurrentArrears()).isEqualByComparingTo("2500.50");
        assertThat(rentArrears.getProofType()).isEqualTo(CitizenClaimRentProofType.TABLE);
        assertThat(rentArrears.getRentHistoryTable()).hasSize(1);
        assertThat(rentArrears.getRentHistoryTable().getFirst().getValue().getAmountPaid())
            .isEqualByComparingTo("400.00");
        assertThat(rentArrears.getRentStatementDocuments().getFirst().getValue().getFilename())
            .isEqualTo("statement.pdf");
        assertThat(rentArrears.getMoneyJudgmentWanted()).isEqualTo(VerticalYesNo.NO);
        assertThat(rentArrears.getRecoverySteps()).isEqualTo("Sent two letters");
        assertThat(reread.getConfirmedSections()).containsExactly(CitizenClaimSection.ARREARS);
    }

    @Test
    @DisplayName("saves the notice served, how it was served and its uploaded copy, and reads them back")
    void savesTheNotice() {
        CitizenPossessionClaim withNotice = claimFrom(startedClaim().getDraftVersion(), "Billy");
        withNotice.setNotice(CitizenClaimNotice.builder()
            .noticeServed(VerticalYesNo.YES)
            .noticeType(CitizenClaimNoticeType.NOTICE_SEEKING_POSSESSION)
            .noticeMethods(Set.of(CitizenClaimNoticeMethod.FIRST_CLASS_POST, CitizenClaimNoticeMethod.EMAIL))
            .postedDate(LocalDate.of(2026, 10, 1))
            .emailedTo("tenant@example.com")
            .emailedDate(LocalDate.of(2026, 10, 2))
            .noticeAvailable(VerticalYesNo.YES)
            .noticeDocuments(List.of(ListValue.<Document>builder().id("doc-1").value(
                Document.builder().url("http://dm-store/documents/2")
                    .binaryUrl("http://dm-store/documents/2/binary").filename("notice.pdf").build()).build()))
            .build());
        withNotice.setConfirmedSections(Set.of(CitizenClaimSection.NOTICE));

        assertThat(saveDraft(withNotice).getErrors()).isNullOrEmpty();

        CitizenPossessionClaim reread = startedClaim();
        CitizenClaimNotice notice = reread.getNotice();
        assertThat(notice.getNoticeServed()).isEqualTo(VerticalYesNo.YES);
        assertThat(notice.getNoticeType()).isEqualTo(CitizenClaimNoticeType.NOTICE_SEEKING_POSSESSION);
        assertThat(notice.getNoticeMethods())
            .containsExactlyInAnyOrder(CitizenClaimNoticeMethod.FIRST_CLASS_POST, CitizenClaimNoticeMethod.EMAIL);
        assertThat(notice.getPostedDate()).isEqualTo(LocalDate.of(2026, 10, 1));
        assertThat(notice.getEmailedTo()).isEqualTo("tenant@example.com");
        assertThat(notice.getNoticeDocuments().getFirst().getValue().getFilename()).isEqualTo("notice.pdf");
        assertThat(reread.getConfirmedSections()).containsExactly(CitizenClaimSection.NOTICE);
    }

    @Test
    @DisplayName("saves the other documents, other reasons and general application answers, and reads them back")
    void savesTheOtherInformation() {
        CitizenPossessionClaim withOther = claimFrom(startedClaim().getDraftVersion(), "Billy");
        withOther.setOtherInformation(CitizenClaimOtherInformation.builder()
            .otherDocuments(List.of(ListValue.<Document>builder().id("doc-1").value(
                Document.builder().url("http://dm-store/documents/3")
                    .binaryUrl("http://dm-store/documents/3/binary").filename("letters.pdf").build()).build()))
            .hasOtherReasons(VerticalYesNo.YES)
            .otherReasonsDetail("The tenant has refused access for repairs.")
            .generalApplicationIntent(VerticalYesNo.NO)
            .build());

        assertThat(saveDraft(withOther).getErrors()).isNullOrEmpty();

        CitizenClaimOtherInformation other = startedClaim().getOtherInformation();
        assertThat(other.getOtherDocuments().getFirst().getValue().getFilename()).isEqualTo("letters.pdf");
        assertThat(other.getHasOtherReasons()).isEqualTo(VerticalYesNo.YES);
        assertThat(other.getOtherReasonsDetail()).isEqualTo("The tenant has refused access for repairs.");
        assertThat(other.getGeneralApplicationIntent()).isEqualTo(VerticalYesNo.NO);
    }

    @Test
    @DisplayName("saves the Wales occupation contract, mandatory documents and grounds on a Wales claim, without the "
        + "details of a way of serving that is not ticked")
    void savesTheWalesAnswers() {
        caseReference = createdClaim(WELSH_PROPERTY);
        CitizenPossessionClaim withWales = claimFrom(startedClaim().getDraftVersion(), "Billy");
        withWales.setTenancy(CitizenClaimTenancy.builder()
            .occupationContractType(OccupationLicenceTypeWales.STANDARD_CONTRACT)
            .writtenTermsServed(VerticalYesNo.YES)
            .writtenTermsService(CitizenClaimServiceDetails.builder()
                .methods(Set.of(CitizenClaimNoticeMethod.EMAIL))
                .emailedTo("holder@example.com")
                .emailedDate(LocalDate.of(2024, 3, 2))
                .postedDate(LocalDate.of(2024, 3, 1))
                .build())
            .rentSmartWalesLicensed(VerticalYesNo.YES)
            .landlordRegistrationNumber("LR12345")
            .hasGasSafetyReport(VerticalYesNo.YES)
            .gasSafetyReportDocuments(List.of(ListValue.<Document>builder().id("doc-1").value(
                Document.builder().url("http://dm-store/documents/3")
                    .binaryUrl("http://dm-store/documents/3/binary").filename("gas.pdf").build()).build()))
            .build());
        withWales.setGrounds(CitizenClaimGrounds.builder()
            .walesMandatoryGrounds(Set.of(MandatoryGroundWales.LANDLORD_NOTICE_PERIODIC_S178))
            .walesEstateManagementGrounds(Set.of(EstateManagementGroundsWales.BUILDING_WORKS))
            .walesGroundReasons(List.of(ListValue.<CitizenClaimWalesGroundReason>builder().id("r1").value(
                CitizenClaimWalesGroundReason.builder().ground("BUILDING_WORKS").reason("Roof").build()).build()))
            .build());
        withWales.setOtherInformation(CitizenClaimOtherInformation.builder()
            .uploadedDocumentChecklist(Set.of(UploadedDocumentChecklistType.CURRENT_GAS_SAFETY_REPORT))
            .build());
        withWales.setConfirmedSections(Set.of(CitizenClaimSection.WALES_DOCUMENTS));

        assertThat(saveDraft(withWales).getErrors()).isNullOrEmpty();

        CitizenPossessionClaim reread = startedClaim();
        CitizenClaimTenancy tenancy = reread.getTenancy();
        assertThat(tenancy.getOccupationContractType()).isEqualTo(OccupationLicenceTypeWales.STANDARD_CONTRACT);
        assertThat(reread.getEligibility().getLegislativeCountry()).isEqualTo(LegislativeCountry.WALES);
        assertThat(tenancy.getWrittenTermsService().getEmailedTo()).isEqualTo("holder@example.com");
        assertThat(tenancy.getWrittenTermsService().getPostedDate()).isNull();
        assertThat(tenancy.getLandlordRegistrationNumber()).isEqualTo("LR12345");
        assertThat(tenancy.getGasSafetyReportDocuments().getFirst().getValue().getFilename()).isEqualTo("gas.pdf");
        assertThat(reread.getGrounds().getWalesMandatoryGrounds())
            .containsExactly(MandatoryGroundWales.LANDLORD_NOTICE_PERIODIC_S178);
        assertThat(reread.getGrounds().getWalesGroundReasons().getFirst().getValue().getReason()).isEqualTo("Roof");
        assertThat(reread.getOtherInformation().getUploadedDocumentChecklist())
            .containsExactly(UploadedDocumentChecklistType.CURRENT_GAS_SAFETY_REPORT);
        assertThat(reread.getConfirmedSections()).containsExactly(CitizenClaimSection.WALES_DOCUMENTS);
    }

    @Test
    @DisplayName("refuses a save from a page shown before another save, and keeps the answers of the first")
    void refusesASaveFromAStaleVersion() {
        Long shownVersion = startedClaim().getDraftVersion();
        assertThat(saveDraft(claimFrom(shownVersion, "Billy")).getErrors()).isNullOrEmpty();

        AboutToStartOrSubmitResponse<PCSCase, State> stale = saveDraft(claimFrom(shownVersion, "Bill"));

        assertThat(stale.getErrors()).containsExactly(DRAFT_CHANGED);
        assertThat(startedClaim().getClaimant().getFirstName()).isEqualTo("Billy");
    }

    @Test
    @DisplayName("an unversioned save gives the version it stored")
    void anUnversionedSaveGivesTheStoredVersion() {
        startedClaim();

        AboutToStartOrSubmitResponse<PCSCase, State> saved = saveDraft(claimFrom(null, "Billy"));

        assertThat(saved.getErrors()).isNullOrEmpty();
        assertThat(saved.getData().getCitizenPossessionClaim().getDraftVersion())
            .isEqualTo(startedClaim().getDraftVersion());
    }

    @Test
    @DisplayName("keeps the confirmed sections, stored by their check your answers page, and an emptied set as empty")
    void keepsTheConfirmedSections() {
        CitizenPossessionClaim confirmed = claimFrom(startedClaim().getDraftVersion(), "Billy");
        confirmed.setConfirmedSections(Set.of(CitizenClaimSection.CLAIMANT));

        AboutToStartOrSubmitResponse<PCSCase, State> saved = saveDraft(confirmed);

        assertThat(saved.getData().getCitizenPossessionClaim().getConfirmedSections())
            .containsExactly(CitizenClaimSection.CLAIMANT);
        assertThat(startedClaim().getConfirmedSections()).containsExactly(CitizenClaimSection.CLAIMANT);
        assertThat(storedDraftJson()).contains("\"confirmedSections\":[\"claimant-cya\"]");

        CitizenPossessionClaim emptied = claimFrom(startedClaim().getDraftVersion(), "Billy");
        emptied.setConfirmedSections(Set.of());
        assertThat(saveDraft(emptied).getErrors()).isNullOrEmpty();
        assertThat(startedClaim().getConfirmedSections()).isEmpty();
    }

    @Test
    @DisplayName("does not save the draft for another citizen")
    void doesNotSaveForAnotherCitizen() {
        Long shownVersion = startedClaim().getDraftVersion();
        Actor otherCitizen = events.registerActor("Olive", "Other", "citizen");

        AboutToStartOrSubmitResponse<PCSCase, State> refused =
            saveDraftAs(otherCitizen, claimFrom(shownVersion, "Olive"));

        assertThat(refused.getErrors()).containsExactly(CASE_ACCESS_DENIED);
        assertThat(startedClaim().getClaimant()).isNull();
    }

    @Test
    @DisplayName("emails the claimant on Save for later, and neither stores nor returns the flag")
    void emailsTheClaimantOnSaveForLater() {
        doReturn(true).when(featureToggleService).isEnabled(FeatureFlag.RELEASE_1_DOT_4);
        CitizenPossessionClaim savedForLater = claimWithEmail(startedClaim().getDraftVersion());
        savedForLater.setSaveForLater(VerticalYesNo.YES);

        AboutToStartOrSubmitResponse<PCSCase, State> saved = saveDraft(savedForLater);

        assertThat(saved.getErrors()).isNullOrEmpty();
        assertThat(saved.getData().getCitizenPossessionClaim().getSaveForLater()).isNull();
        assertThat(storedDraftJson()).doesNotContain("saveForLater");
        assertThat(emailsTo(claimantEmail())).singleElement().satisfies(sent -> {
            assertThat(sent.getTemplateId()).isEqualTo("477919e2-30c3-41fb-9b05-e6f11a43e407");
            assertThat(sent.getPersonalisation()).containsOnly(
                Map.entry("toLineClaimantName", "Billy Wright"),
                Map.entry("caseNumber", NotificationPersonalisationFactory.formatCaseReference(
                    Long.toString(caseReference))),
                Map.entry("caseName", "Billy Wright vs Persons unknown"));
        });
    }

    @Test
    @DisplayName("sends no email on Save and continue")
    void sendsNoEmailOnSaveAndContinue() {
        assertThat(saveDraft(claimWithEmail(startedClaim().getDraftVersion())).getErrors()).isNullOrEmpty();

        assertThat(emailsTo(claimantEmail())).isEmpty();
    }

    @Test
    @DisplayName("sends no email when a Save for later is refused as stale")
    void sendsNoEmailWhenASaveForLaterIsRefusedAsStale() {
        Long shownVersion = startedClaim().getDraftVersion();
        assertThat(saveDraft(claimWithEmail(shownVersion)).getErrors()).isNullOrEmpty();

        CitizenPossessionClaim stale = claimWithEmail(shownVersion);
        stale.setSaveForLater(VerticalYesNo.YES);
        AboutToStartOrSubmitResponse<PCSCase, State> refused = saveDraft(stale);

        assertThat(refused.getErrors()).containsExactly(DRAFT_CHANGED);
        assertThat(emailsTo(claimantEmail())).isEmpty();
    }

    private String claimantEmail() {
        return "claimant-" + caseReference + "@example.com";
    }

    private CitizenPossessionClaim claimWithEmail(Long draftVersion) {
        CitizenPossessionClaim claim = claimFrom(draftVersion, "Billy");
        claim.getClaimant().setLastName("Wright");
        claim.getClaimant().setContactByEmail(VerticalYesNo.NO);
        claim.getClaimant().setEmailAddress(claimantEmail());
        return claim;
    }

    private List<SendEmailTaskData> emailsTo(String email) {
        return schedulerClient.getScheduledExecutionsForTask("send-email-task").stream()
            .map(ScheduledExecution::getRawData)
            .map(data -> new JacksonSerializer(objectMapper).deserialize(SendEmailTaskData.class, data))
            .filter(sent -> email.equals(sent.getEmailAddress()))
            .toList();
    }

    private CitizenPossessionClaim startedClaim() {
        return events.start(caseReference, citizenMakePossessionClaim.name())
            .as(landlord).startExpectingSuccess().caseData().getCitizenPossessionClaim();
    }

    private static CitizenPossessionClaim claimFrom(Long draftVersion, String firstName) {
        return CitizenPossessionClaim.builder()
            .eligibility(CitizenClaimEligibility.builder()
                             .claimantType(ClaimantType.PRIVATE_LANDLORD)
                             .isTrespass(VerticalYesNo.NO)
                             .whoIsClaiming(CitizenClaimWhoIsClaiming.MYSELF)
                             .build())
            .claimant(CitizenClaimClaimant.builder()
                          .individualOrOrganisation(CitizenClaimantKind.INDIVIDUAL)
                          .firstName(firstName)
                          .build())
            .draftVersion(draftVersion)
            .build();
    }

    private static ListValue<CitizenClaimDefendant> namedDefendant(String id, String firstName) {
        return ListValue.<CitizenClaimDefendant>builder().id(id).value(
            CitizenClaimDefendant.builder()
                .nameKnown(VerticalYesNo.YES).firstName(firstName).lastName("Smith")
                .addressKnown(VerticalYesNo.YES).addressSameAsProperty(VerticalYesNo.YES)
                .build()).build();
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> saveDraft(CitizenPossessionClaim claim) {
        return saveDraftAs(landlord, claim);
    }

    /**
     * The draft save page's mid-event, as CCD calls it when the frontend validates the page. The test support
     * drives events through CCD's start and submit only, so the mid-event is called here as the actor.
     */
    @SuppressWarnings("unchecked")
    private AboutToStartOrSubmitResponse<PCSCase, State> saveDraftAs(Actor actor, CitizenPossessionClaim claim) {
        doReturn(UserInfo.builder().uid(actor.uid()).roles(List.of("citizen")).build())
            .when(securityContextService).getCurrentUserDetails();
        ConfigBuilderImpl<PCSCase, State, UserRole> configBuilder = new ConfigBuilderImpl<>(
            new ResolvedCCDConfig<>(PCSCase.class, State.class, UserRole.class, Map.of(), ImmutableSet.of()));
        citizenMakePossessionClaimEvent.configureDecentralised(configBuilder);
        Event<PCSCase, UserRole, State> event = configBuilder.build().getEvents()
            .get(citizenMakePossessionClaim.name());
        MidEvent<PCSCase, State> midEvent = event.getFields().getPagesToMidEvent()
            .get(CitizenMakePossessionClaimDraftSavePage.PAGE_ID);
        try {
            return midEvent.handle(
                CaseDetails.<PCSCase, State>builder()
                    .id(caseReference)
                    .data(PCSCase.builder().citizenPossessionClaim(claim).build())
                    .build(),
                null);
        } finally {
            reset(securityContextService);
        }
    }

    private String storedDraftJson() {
        return jdbcTemplate.queryForObject(
            "select case_data::text from draft.draft_case_data where case_reference = ? and event_id = ?",
            String.class, caseReference, citizenMakePossessionClaim.name()).replace(" ", "");
    }

    private long createdClaim() {
        return createdClaim(ENGLISH_PROPERTY);
    }

    private long createdClaim(AddressUK property) {
        PCSCase data = PCSCase.builder()
            .citizenPossessionClaim(CitizenPossessionClaim.builder()
                                        .propertyAddress(property)
                                        .eligibility(CitizenClaimEligibility.builder()
                                                         .claimantType(ClaimantType.PRIVATE_LANDLORD)
                                                         .isTrespass(VerticalYesNo.NO)
                                                         .whoIsClaiming(CitizenClaimWhoIsClaiming.MYSELF)
                                                         .build())
                                        .build())
            .build();
        CcdEventTestSupport<PCSCase, State>.CreateSubmission submission =
            events.create(citizenCreatePossessionClaim.name(), State.AWAITING_SUBMISSION_TO_HMCTS, data)
                .as(landlord);
        submission.submitExpectingSuccess();
        return submission.reference();
    }

}
