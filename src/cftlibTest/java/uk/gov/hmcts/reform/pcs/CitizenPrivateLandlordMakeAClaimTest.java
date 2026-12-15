package uk.gov.hmcts.reform.pcs;

import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsReasonsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.PrivateLandlordDiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGroundReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredAdditionalMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredRentArrearsGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredRentArrearsPossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DocumentServiceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WalesDocuments;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WelshCompliance;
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
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsProofType;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.WalesNoticeDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimEligibility;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimHelpWithFees;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentStatement;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentPeriodEntry;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimSubmission;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordTenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimWhoIsClaiming;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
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
        WalesDocuments walesDocuments = WalesDocuments.builder()
            .hasEnergyPerformanceCertificate(VerticalYesNo.NO)
            .noEpcReason("Not issued")
            .hasGasSafetyReport(VerticalYesNo.NO)
            .noGasReportReason("No gas supply")
            .hasElectricalInstallationConditionReport(VerticalYesNo.NO)
            .noEicrReason("Not carried out")
            .build();
        WelshCompliance walesAnswers = WelshCompliance.builder()
            .energyPerformanceServed(VerticalYesNo.NO)
            .noEnergyPerformanceServedReason("Not issued")
            .gasSafetyReportServed(VerticalYesNo.NO)
            .noGasSafetyReportServedReason("No gas supply")
            .electricalInstallationServed(VerticalYesNo.NO)
            .noElectricalInstallationServedReason("Not carried out")
            .writtenTermsServed(VerticalYesNo.YES)
            .writtenTermsService(DocumentServiceDetails.builder()
                                     .methods(Set.of(NoticeServiceMethod.FIRST_CLASS_POST))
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
            .requiredDocumentsWales(walesDocuments)
            .welshCompliance(walesAnswers)
            .build();

        CitizenPossessionClaim startedDraft =
            createSaveAndSubmit(WELSH_PROPERTY_ADDRESS, occupationContract, walesGrounds());

        assertThat(startedDraft.getEligibility().getLegislativeCountry()).isEqualTo(LegislativeCountry.WALES);
    }

    private CitizenPossessionClaim createSaveAndSubmit(AddressUK propertyAddress, CitizenPossessionClaim tenancy,
                                                       CitizenPossessionClaim grounds) throws Exception {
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


    private static CitizenPossessionClaim englandGrounds() {
        return CitizenPossessionClaim.builder()
            .claimDueToRentArrears(YesOrNo.YES)
            .assuredRentArrearsPossessionGrounds(AssuredRentArrearsPossessionGrounds.builder()
                .rentArrearsGrounds(Set.of(AssuredRentArrearsGround.SERIOUS_RENT_ARREARS_GROUND8))
                .build())
            .hasOtherAdditionalGrounds(YesOrNo.YES)
            .groundsForPossession(PrivateLandlordGroundsForPossession.builder()
                .additionalMandatoryGrounds(Set.of(PrivateLandlordAssuredAdditionalMandatoryGround.GROUND_1A))
                .build())
            .assuredGroundReasons(PrivateLandlordAssuredGroundReasons.builder()
                .ground1A("I am selling the property.")
                .build())
            .build();
    }

    private static CitizenPossessionClaim walesGrounds() {
        return CitizenPossessionClaim.builder()
            .groundsForPossessionWales(GroundsForPossessionWales.builder()
                .privateLandlordDiscretionaryGrounds(Set.of(
                    PrivateLandlordDiscretionaryGroundWales.RENT_ARREARS_S157,
                    PrivateLandlordDiscretionaryGroundWales.OTHER_BREACH_OF_CONTRACT_S157))
                .mandatoryGrounds(Set.of(MandatoryGroundWales.LANDLORD_BREAK_CLAUSE_S199))
                .build())
            .groundsReasonsWales(GroundsReasonsWales.builder()
                .otherBreachSection157Reason("Keeps a dog")
                .landlordBreakClauseS199Reason("Break clause used")
                .build())
            .build();
    }

    private PCSCase toPcsCase(Map<String, Object> data) {
        return objectMapper.convertValue(data, PCSCase.class);
    }

    private static CitizenPossessionClaim completeAnswers(CitizenClaimEligibility eligibility,
                                                          CitizenPossessionClaim tenancy,
                                                          CitizenPossessionClaim grounds) {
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
            .requiredDocumentsWales(tenancy.getRequiredDocumentsWales())
            .welshCompliance(tenancy.getWelshCompliance())
            .claimDueToRentArrears(grounds.getClaimDueToRentArrears())
            .assuredRentArrearsPossessionGrounds(grounds.getAssuredRentArrearsPossessionGrounds())
            .hasOtherAdditionalGrounds(grounds.getHasOtherAdditionalGrounds())
            .groundsForPossession(grounds.getGroundsForPossession())
            .assuredGroundReasons(grounds.getAssuredGroundReasons())
            .groundsForPossessionWales(grounds.getGroundsForPossessionWales())
            .groundsReasonsWales(grounds.getGroundsReasonsWales())
            .noticeServed(YesOrNo.NO)
            .walesNoticeDetails(WalesNoticeDetails.builder().noticeServed(YesOrNo.NO).build())
            .rentDetails(RentDetails.builder()
                             .currentRent(new BigDecimal("1250.00"))
                             .frequency(RentPaymentFrequency.MONTHLY)
                             .build())
            .rentArrears(RentArrearsSection.builder()
                             .total(new BigDecimal("5000.00"))
                             .proofType(RentArrearsProofType.TABLE)
                             .build())
            .arrearsJudgmentWanted(VerticalYesNo.YES)
            .rentStatement(CitizenClaimRentStatement.builder()
                               .rentDueDay(1)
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
