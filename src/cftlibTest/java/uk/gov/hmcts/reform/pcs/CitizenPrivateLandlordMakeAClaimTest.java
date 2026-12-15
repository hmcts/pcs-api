package uk.gov.hmcts.reform.pcs;

import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthAgreementClaimant;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.ccd.client.model.CaseDetails;
import uk.gov.hmcts.reform.ccd.client.model.CaseResource;
import uk.gov.hmcts.reform.ccd.client.model.StartEventResponse;
import uk.gov.hmcts.reform.idam.client.IdamClient;
import uk.gov.hmcts.reform.pcs.ccd.domain.CitizenClaimRentProofType;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.WalesNoticeDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimEligibility;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimGroundReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimHelpWithFees;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimNoticeMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentArrears;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentPeriodEntry;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimServiceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimSubmission;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimTenancy;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimWalesGroundReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordTenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimWhoIsClaiming;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.MandatoryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.page.citizenmakepossessionclaim.CitizenMakePossessionClaimDraftSavePage;
import uk.gov.hmcts.reform.pcs.client.CcdClient;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.rse.ccd.lib.test.CftlibTest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.reform.pcs.utils.TestDataGenerator.createTestAddress;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CitizenPrivateLandlordMakeAClaimTest extends CftlibTest {

    private static final String DRAFT_PAGE_ID =
        EventId.citizenMakePossessionClaim.name() + CitizenMakePossessionClaimDraftSavePage.PAGE_ID;

    // Mapped to Bradford (88516), a whitelisted England court, by db/migration/V026__pilot_postcodes.sql
    private static final AddressUK PROPERTY_ADDRESS = AddressUK.builder()
        .addressLine1("1 Test Street")
        .postTown("Bradford")
        .postCode("BD10 0JB")
        .build();

    // Mapped to Caernarfon (366572), a Wales court, by db/migration/V026__pilot_postcodes.sql
    private static final AddressUK WELSH_PROPERTY_ADDRESS = AddressUK.builder()
        .addressLine1("1 Test Street")
        .postTown("Betws-y-Coed")
        .postCode("LL24 0BE")
        .build();

    @Autowired
    private CcdClient ccdClient;
    @Autowired
    private IdamClient idamClient;
    @Autowired
    private ObjectMapper objectMapper;

    private String citizenToken;

    @BeforeAll
    void setup() {
        citizenToken = idamClient.getAccessToken("citizen@pcs.com", "password");
    }

    @Test
    void citizenCanCreateSaveAndSubmitAClaim() throws Exception {
        CitizenPossessionClaim tenancy = CitizenPossessionClaim.builder()
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                                       .privateLandlordTypeOfTenancyLicence(
                                           PrivateLandlordTenancyLicenceType.ASSURED_TENANCY)
                                       .tenancyLicenceDate(LocalDate.of(2023, 4, 1))
                                       .hasCopyOfTenancyLicence(VerticalYesNo.NO)
                                       .reasonsForNoTenancyLicenceDocuments("Lost it")
                                       .build())
            .build();
        CitizenPossessionClaim startedDraft = createSaveAndSubmit(PROPERTY_ADDRESS, tenancy, englandGrounds());

        assertThat(startedDraft.getEligibility().getLegislativeCountry()).isEqualTo(LegislativeCountry.ENGLAND);
    }

    @Test
    void citizenCanClaimForAPropertyInWalesWithItsGroundsAndMandatoryDocuments() throws Exception {
        CitizenClaimTenancy walesAnswers = CitizenClaimTenancy.builder()
            .hasEnergyPerformanceCertificate(VerticalYesNo.NO)
            .noEnergyPerformanceCertificateReason("Not issued")
            .hasGasSafetyReport(VerticalYesNo.NO)
            .noGasSafetyReportReason("No gas supply")
            .hasElectricalInstallationConditionReport(VerticalYesNo.NO)
            .noElectricalInstallationConditionReason("Not carried out")
            .energyPerformanceServed(VerticalYesNo.NO)
            .noEnergyPerformanceServedReason("Not issued")
            .gasSafetyReportServed(VerticalYesNo.NO)
            .noGasSafetyReportServedReason("No gas supply")
            .electricalInstallationServed(VerticalYesNo.NO)
            .noElectricalInstallationServedReason("Not carried out")
            .writtenTermsServed(VerticalYesNo.YES)
            .writtenTermsService(CitizenClaimServiceDetails.builder()
                                     .methods(Set.of(CitizenClaimNoticeMethod.FIRST_CLASS_POST))
                                     .postedDate(LocalDate.of(2023, 4, 1))
                                     .build())
            .writtenTermsAvailable(VerticalYesNo.NO)
            .noWrittenTermsReason("Lost it")
            .rentSmartWalesLicensed(VerticalYesNo.YES)
            .landlordRegistrationNumber("RN123456")
            .depositReceived(VerticalYesNo.NO)
            .houseInMultipleOccupation(VerticalYesNo.NO)
            .build();
        CitizenPossessionClaim occupationContract = CitizenPossessionClaim.builder()
            .occupationLicenceDetailsWales(OccupationLicenceDetailsWales.builder()
                                               .occupationLicenceTypeWales(OccupationLicenceTypeWales.STANDARD_CONTRACT)
                                               .licenceStartDate(LocalDate.of(2023, 4, 1))
                                               .hasCopyOfLicence(VerticalYesNo.NO)
                                               .reasonsForNoLicenceDocuments("Lost it")
                                               .build())
            .tenancy(walesAnswers)
            .build();

        CitizenPossessionClaim startedDraft =
            createSaveAndSubmit(WELSH_PROPERTY_ADDRESS, occupationContract, walesGrounds());

        assertThat(startedDraft.getEligibility().getLegislativeCountry()).isEqualTo(LegislativeCountry.WALES);
    }

    private CitizenPossessionClaim createSaveAndSubmit(AddressUK propertyAddress, CitizenPossessionClaim tenancy,
                                                       CitizenClaimGrounds grounds) throws Exception {
        CitizenClaimEligibility eligibility = CitizenClaimEligibility.builder()
            .claimantType(ClaimantType.PRIVATE_LANDLORD)
            .isTrespass(VerticalYesNo.NO)
            .whoIsClaiming(CitizenClaimWhoIsClaiming.MYSELF)
            .build();
        PCSCase createData = PCSCase.builder()
            .citizenPossessionClaim(CitizenPossessionClaim.builder()
                                        .propertyAddress(propertyAddress)
                                        .eligibility(eligibility)
                                        .build())
            .build();

        CaseDetails created = ccdClient.createCase(EventId.citizenCreatePossessionClaim, createData, citizenToken);
        long caseReference = created.getId();
        assertThat(created.getState()).isEqualTo(State.AWAITING_SUBMISSION_TO_HMCTS.name());

        StartEventResponse start = ccdClient.startEvent(
            EventId.citizenMakePossessionClaim, caseReference, citizenToken);
        CitizenPossessionClaim startedDraft = toPcsCase(start.getCaseDetails().getData()).getCitizenPossessionClaim();
        assertThat(startedDraft.getEligibility().getClaimantType()).isEqualTo(ClaimantType.PRIVATE_LANDLORD);

        CitizenPossessionClaim answers = completeAnswers(eligibility, tenancy, grounds);
        CaseDetails saved = ccdClient.midEvent(
            EventId.citizenMakePossessionClaim, caseReference, DRAFT_PAGE_ID,
            PCSCase.builder().citizenPossessionClaim(answers).build(), start.getToken(), citizenToken);
        CitizenPossessionClaim savedDraft = toPcsCase(saved.getData()).getCitizenPossessionClaim();
        assertThat(savedDraft.getClaimant().getFirstName()).isEqualTo("Jane");

        PCSCase reviewed = PCSCase.builder()
            .citizenPossessionClaim(CitizenPossessionClaim.builder().draftVersion(savedDraft.getDraftVersion()).build())
            .build();
        CaseResource submitted = ccdClient.submitEvent(
            EventId.citizenMakePossessionClaim, caseReference, reviewed, start.getToken(), citizenToken);

        assertThat(submitted.getState()).isEqualTo(State.PENDING_CASE_ISSUED.name());

        CitizenClaimSubmission submission = toPcsCase(
            ccdClient.getCaseDetails(caseReference, citizenToken).getData()).getCitizenPossessionClaim()
            .getSubmission();
        assertThat(submission.getServiceRequestReference()).isNotBlank();
        assertThat(submission.getFeeAmount()).isPositive();
        return startedDraft;
    }


    private static CitizenClaimGrounds englandGrounds() {
        return CitizenClaimGrounds.builder()
            .hasRentArrearsGrounds(VerticalYesNo.YES)
            .rentArrearsGrounds(Set.of(PrivateLandlordAssuredGround.GROUND_8))
            .hasOtherGrounds(VerticalYesNo.YES)
            .otherGrounds(Set.of(PrivateLandlordAssuredGround.GROUND_1A))
            .groundReasons(List.of(ListValue.<CitizenClaimGroundReason>builder()
                                       .value(CitizenClaimGroundReason.builder()
                                                  .ground(PrivateLandlordAssuredGround.GROUND_1A)
                                                  .reason("I am selling the property.")
                                                  .build())
                                       .build()))
            .build();
    }

    private static CitizenClaimGrounds walesGrounds() {
        return CitizenClaimGrounds.builder()
            .hasRentArrearsGrounds(VerticalYesNo.YES)
            .walesDiscretionaryGrounds(Set.of(DiscretionaryGroundWales.RENT_ARREARS_S157,
                                              DiscretionaryGroundWales.OTHER_BREACH_OF_CONTRACT_S157))
            .walesMandatoryGrounds(Set.of(MandatoryGroundWales.LANDLORD_BREAK_CLAUSE_S199))
            .walesGroundReasons(List.of(
                walesReason(DiscretionaryGroundWales.OTHER_BREACH_OF_CONTRACT_S157, "Keeps a dog"),
                walesReason(MandatoryGroundWales.LANDLORD_BREAK_CLAUSE_S199, "Break clause used")))
            .build();
    }

    private static ListValue<CitizenClaimWalesGroundReason> walesReason(Enum<?> ground, String reason) {
        return ListValue.<CitizenClaimWalesGroundReason>builder()
            .value(CitizenClaimWalesGroundReason.builder().ground(ground.name()).reason(reason).build())
            .build();
    }

    private PCSCase toPcsCase(Map<String, Object> data) {
        return objectMapper.convertValue(data, PCSCase.class);
    }

    private static CitizenPossessionClaim completeAnswers(CitizenClaimEligibility eligibility,
                                                          CitizenPossessionClaim tenancy,
                                                          CitizenClaimGrounds grounds) {
        return CitizenPossessionClaim.builder()
            .eligibility(eligibility)
            .claimant(ClientClaimantDetails.builder()
                          .clientClaimantType(ClientClaimantType.INDIVIDUAL)
                          .firstName("Jane")
                          .lastName("Landlord")
                          .address(createTestAddress())
                          .emailAddress("citizen@pcs.com")
                          .contactByEmail(VerticalYesNo.YES)
                          .contactByPhone(VerticalYesNo.NO)
                          .contactByText(VerticalYesNo.NO)
                          .build())
            .hasAdditionalClaimants(VerticalYesNo.NO)
            .defendants(List.of(ListValue.<DefendantDetails>builder()
                                    .value(DefendantDetails.builder()
                                               .nameKnown(VerticalYesNo.YES)
                                               .firstName("Tom")
                                               .lastName("Tenant")
                                               .addressKnown(VerticalYesNo.YES)
                                               .addressSameAsPossession(VerticalYesNo.YES)
                                               .build())
                                    .build()))
            .additionalDefendants(VerticalYesNo.NO)
            .tenancyLicenceDetails(tenancy.getTenancyLicenceDetails())
            .occupationLicenceDetailsWales(tenancy.getOccupationLicenceDetailsWales())
            .tenancy(tenancy.getTenancy())
            .grounds(grounds)
            .noticeServed(YesOrNo.NO)
            .walesNoticeDetails(WalesNoticeDetails.builder().noticeServed(YesOrNo.NO).build())
            .rentArrears(CitizenClaimRentArrears.builder()
                             .rentAmount(new BigDecimal("1250.00"))
                             .rentFrequency(RentPaymentFrequency.MONTHLY)
                             .currentArrears(new BigDecimal("5000.00"))
                             .rentDueDay(1)
                             .proofType(CitizenClaimRentProofType.TABLE)
                             .rentHistoryTable(List.of(
                                 rentPeriod(CitizenClaimRentPeriodEntry.builder()
                                                .periodStart(LocalDate.of(2026, 10, 1))
                                                .dateDue(LocalDate.of(2026, 10, 1))
                                                .amountDue(new BigDecimal("1250.00"))
                                                .datePaid(LocalDate.of(2026, 10, 5))
                                                .amountPaid(new BigDecimal("50.00"))),
                                 rentPeriod(CitizenClaimRentPeriodEntry.builder()
                                                .periodStart(LocalDate.of(2026, 10, 1))
                                                .datePaid(LocalDate.of(2026, 10, 15))
                                                .amountPaid(new BigDecimal("200.00"))),
                                 rentPeriod(CitizenClaimRentPeriodEntry.builder()
                                                .periodStart(LocalDate.of(2026, 11, 1))
                                                .dateDue(LocalDate.of(2026, 11, 1))
                                                .amountDue(new BigDecimal("1250.00")))))
                             .moneyJudgmentWanted(VerticalYesNo.YES)
                             .build())
            .languageUsed(LanguageUsed.ENGLISH)
            .applicationWithClaim(VerticalYesNo.NO)
            .helpWithFees(CitizenClaimHelpWithFees.builder().needHwf(VerticalYesNo.NO).build())
            .statementOfTruth(StatementOfTruthDetails.builder()
                                  .agreementClaimant(List.of(StatementOfTruthAgreementClaimant.BELIEVE_TRUE))
                                  .fullNameParty("Jane Landlord")
                                  .build())
            .build();
    }

    private static ListValue<CitizenClaimRentPeriodEntry> rentPeriod(
        CitizenClaimRentPeriodEntry.CitizenClaimRentPeriodEntryBuilder period) {
        return ListValue.<CitizenClaimRentPeriodEntry>builder().value(period.build()).build();
    }

}
