package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DocumentServiceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WalesDocuments;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WelshCompliance;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaimFixtures;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.MandatoryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.UploadedDocumentChecklistType;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim.BLOCK_MANDATORY_DOCUMENT_MISSING;
import static uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim.BLOCK_NOT_LICENSED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim.BLOCK_WRITTEN_TERMS_NOT_SERVED;

/**
 * The Wales private landlord answers added from the designer's spreadsheet: written terms, Rent Smart Wales, the
 * service of the three mandatory documents, deposit and HMO, the typed-in notice type, and the three blocks.
 */
class CitizenPossessionClaimWalesLandlordTest {

    private final CitizenPossessionClaimValidator validator = new CitizenPossessionClaimValidator();
    private final CitizenPossessionClaimApplicableAnswers applicableAnswers =
        new CitizenPossessionClaimApplicableAnswers(CitizenPossessionClaimFixtures.draftObjectMapper());

    private List<String> validate(CitizenPossessionClaim claim) {
        return validator.validateForSubmit(applicableAnswers.of(claim));
    }

    @Test
    void shouldAcceptTheCompleteWalesClaim() {
        assertThat(validate(CitizenPossessionClaimFixtures.completeWalesClaim())).isEmpty();
    }

    @Test
    void shouldBlockAClaimWhoseWrittenTermsWereNotServed() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getWelshCompliance().setWrittenTermsServed(VerticalYesNo.NO);

        assertThat(claim.walesBlocks()).containsExactly(BLOCK_WRITTEN_TERMS_NOT_SERVED);
        assertThat(validate(claim)).containsExactly("BLOCKED:" + BLOCK_WRITTEN_TERMS_NOT_SERVED);
    }

    @Test
    void shouldBlockOnlyWhenNeitherLicensedNorUsingALicensedAgent() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        WelshCompliance tenancy = claim.getWelshCompliance();
        tenancy.setRentSmartWalesLicensed(VerticalYesNo.NO);
        tenancy.setLicensedAgentAppointed(VerticalYesNo.YES);
        tenancy.setLicensedAgentName("Agent Ltd");
        tenancy.setLicensedAgentRegistrationNumber("LR-1");

        assertThat(validate(claim)).isEmpty();

        tenancy.setLicensedAgentAppointed(VerticalYesNo.NO);
        assertThat(claim.walesBlocks()).containsExactly(BLOCK_NOT_LICENSED);
    }

    @Test
    void shouldNeedTheRegistrationNumberOrTheAgentsDetails() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getWelshCompliance().setLandlordRegistrationNumber(null);
        assertThat(validate(claim)).containsExactly("REQUIRED:welshCompliance.landlordRegistrationNumber");

        claim.getWelshCompliance().setRentSmartWalesLicensed(VerticalYesNo.NO);
        claim.getWelshCompliance().setLicensedAgentAppointed(VerticalYesNo.YES);
        assertThat(validate(claim)).containsExactly("REQUIRED:welshCompliance.licensedAgentName",
                                                    "REQUIRED:welshCompliance.licensedAgentRegistrationNumber");
    }

    @Test
    void shouldLimitTheRentSmartWalesNumbersToFortyCharacters() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getWelshCompliance().setLandlordRegistrationNumber("RN" + "R".repeat(38));
        assertThat(validate(claim)).isEmpty();

        claim.getWelshCompliance().setLandlordRegistrationNumber("RN" + "R".repeat(39));
        assertThat(validate(claim)).containsExactly("TOO_LONG:welshCompliance.landlordRegistrationNumber");

        claim.getWelshCompliance().setRentSmartWalesLicensed(VerticalYesNo.NO);
        claim.getWelshCompliance().setLicensedAgentAppointed(VerticalYesNo.YES);
        claim.getWelshCompliance().setLicensedAgentName("Agent Ltd");
        claim.getWelshCompliance().setLicensedAgentRegistrationNumber("LR" + "L".repeat(39));
        assertThat(validate(claim)).containsExactly("TOO_LONG:welshCompliance.licensedAgentRegistrationNumber");
    }

    @ParameterizedTest
    @ValueSource(strings = {"RN1", "rn1", "  Rn1  "})
    void shouldAcceptALandlordRegistrationNumberStartingWithRnInAnyCase(String number) {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getWelshCompliance().setLandlordRegistrationNumber(number);

        assertThat(validate(claim)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"LR1", "RSW-1", "1RN", "R N1"})
    void shouldRefuseALandlordRegistrationNumberNotStartingWithRn(String number) {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getWelshCompliance().setLandlordRegistrationNumber(number);

        assertThat(validate(claim)).containsExactly("INVALID_FORMAT:welshCompliance.landlordRegistrationNumber");
    }

    @ParameterizedTest
    @ValueSource(strings = {"LR1", "lr1", "  Lr1  "})
    void shouldAcceptAnAgentLicenceNumberStartingWithLrInAnyCase(String number) {
        CitizenPossessionClaim claim = licensedAgentClaim(number);

        assertThat(validate(claim)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"RN1", "AG-1", "1LR", "L R1"})
    void shouldRefuseAnAgentLicenceNumberNotStartingWithLr(String number) {
        CitizenPossessionClaim claim = licensedAgentClaim(number);

        assertThat(validate(claim)).containsExactly("INVALID_FORMAT:welshCompliance.licensedAgentRegistrationNumber");
    }

    @Test
    void shouldNotCheckThePrefixOfALandlordRegistrationNumberWhenTheAgentIsUsed() {
        CitizenPossessionClaim claim = licensedAgentClaim("LR1");
        claim.getWelshCompliance().setLandlordRegistrationNumber("AG-1");

        assertThat(validate(claim)).isEmpty();
    }

    private static CitizenPossessionClaim licensedAgentClaim(String agentNumber) {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        WelshCompliance tenancy = claim.getWelshCompliance();
        tenancy.setRentSmartWalesLicensed(VerticalYesNo.NO);
        tenancy.setLicensedAgentAppointed(VerticalYesNo.YES);
        tenancy.setLicensedAgentName("Agent Ltd");
        tenancy.setLicensedAgentRegistrationNumber(agentNumber);
        return claim;
    }

    @ParameterizedTest
    @ValueSource(strings = {"epcUpload", "epcServed", "gasUpload", "gasServed", "eicrUpload", "eicrServed"})
    void shouldBlockAMissingMandatoryDocumentOnlyWithTheSection178Ground(String answer) {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getRequiredDocumentsWales().setHasGasSafetyReport(VerticalYesNo.YES);
        claim.getWelshCompliance().setGasSafetyReportServed(VerticalYesNo.YES);
        claim.getWelshCompliance().setGasSafetyReportService(
            CitizenPossessionClaimFixtures.postedOn(LocalDate.of(2025, 1, 10)));
        answerNo(claim, answer);

        assertThat(claim.walesBlocks()).isEmpty();

        claim.getGroundsForPossessionWales()
            .setMandatoryGrounds(Set.of(MandatoryGroundWales.LANDLORD_NOTICE_PERIODIC_S178));
        assertThat(claim.walesBlocks()).containsExactly(BLOCK_MANDATORY_DOCUMENT_MISSING);
    }

    @Test
    void shouldNotBlockAnEnglandClaim() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setWelshCompliance(new WelshCompliance());
        claim.setRequiredDocumentsWales(new WalesDocuments());
        claim.getWelshCompliance().setWrittenTermsServed(VerticalYesNo.NO);

        assertThat(claim.walesBlocks()).isEmpty();
    }

    @Test
    void shouldNeedHowEachDocumentWasServedOrWhyNot() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getWelshCompliance().setEnergyPerformanceService(DocumentServiceDetails.builder()
                                                           .methods(Set.of(NoticeServiceMethod.EMAIL))
                                                           .build());
        claim.getWelshCompliance().setNoGasSafetyReportServedReason(null);
        claim.getWelshCompliance().setElectricalInstallationServed(null);

        assertThat(validate(claim)).containsExactly(
            "REQUIRED:welshCompliance.energyPerformanceService.emailedTo",
            "REQUIRED:welshCompliance.energyPerformanceService.emailedDate",
            "REQUIRED:welshCompliance.noGasSafetyReportServedReason",
            "REQUIRED:welshCompliance.electricalInstallationServed"
        );
    }

    @Test
    void shouldNeedTheDepositAndHmoAnswers() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getWelshCompliance().setDepositProtected(VerticalYesNo.NO);
        claim.getWelshCompliance().setHouseInMultipleOccupation(VerticalYesNo.YES);
        claim.getWelshCompliance().setHmoLicenceAvailable(VerticalYesNo.NO);

        assertThat(validate(claim)).containsExactly("REQUIRED:welshCompliance.depositNotProtectedReason",
                                                    "REQUIRED:welshCompliance.noHmoLicenceReason");
    }

    @Test
    void shouldNeedTheTypedNoticeTypeInWalesInsteadOfTheChoice() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getWalesNoticeDetails().setTypeOfNoticeServed(" ");
        claim.getNoticeServedDetails().setNoticeType(NoticeType.NOTICE_TO_QUIT);

        assertThat(validate(claim)).containsExactly("REQUIRED:walesTypeOfNoticeServed");
        assertThat(applicableAnswers.of(claim).getNoticeServedDetails().getNoticeType()).isNull();
    }

    @Test
    void shouldLimitTheTypedWalesNoticeTypeToTheLengthTheCaseFieldAllows() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getWalesNoticeDetails().setTypeOfNoticeServed("x".repeat(10));
        assertThat(validate(claim)).isEmpty();

        claim.getWalesNoticeDetails().setTypeOfNoticeServed("x".repeat(11));
        assertThat(validate(claim)).containsExactly("TOO_LONG:walesTypeOfNoticeServed");
    }

    @Test
    void shouldKeepOnlyTheAnswersDownTheBranchesTaken() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        WelshCompliance tenancy = claim.getWelshCompliance();
        tenancy.setNoEnergyPerformanceServedReason("Left from No");
        tenancy.getEnergyPerformanceService().setHandedToName("Left from handed");
        tenancy.setGasSafetyReportService(CitizenPossessionClaimFixtures.postedOn(LocalDate.of(2025, 1, 1)));
        tenancy.setLicensedAgentAppointed(VerticalYesNo.YES);
        tenancy.setLicensedAgentName("Left from No");
        tenancy.setDepositNotProtectedReason("Left from No");
        tenancy.setHmoLicenceAvailable(VerticalYesNo.YES);

        WelshCompliance applicable = applicableAnswers.of(claim).getWelshCompliance();

        assertThat(applicable.getNoEnergyPerformanceServedReason()).isNull();
        assertThat(applicable.getEnergyPerformanceService().getHandedToName()).isNull();
        assertThat(applicable.getEnergyPerformanceService().getPostedDate()).isNotNull();
        assertThat(applicable.getGasSafetyReportService()).isNull();
        assertThat(applicable.getLicensedAgentAppointed()).isNull();
        assertThat(applicable.getLicensedAgentName()).isNull();
        assertThat(applicable.getDepositNotProtectedReason()).isNull();
        assertThat(applicable.getHmoLicenceAvailable()).isNull();
    }

    @Test
    void shouldAskNothingAfterUnservedWrittenTerms() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getWelshCompliance().setWrittenTermsServed(VerticalYesNo.NO);

        WelshCompliance applicable = applicableAnswers.of(claim).getWelshCompliance();

        assertThat(applicable.getWrittenTermsService()).isNull();
        assertThat(applicable.getWrittenTermsAvailable()).isNull();
        assertThat(applicable.getWrittenTermsDocuments()).isNull();
    }

    @Test
    void shouldClearTheWalesAnswersAndChecklistForAPropertyInEngland() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getEligibility().setLegislativeCountry(LegislativeCountry.ENGLAND);
        claim.setDocumentsYouveUploaded(Set.of(UploadedDocumentChecklistType.DEPOSIT_SCHEME));

        CitizenPossessionClaim applicable = applicableAnswers.of(claim);

        assertThat(applicable.getWelshCompliance()).isNull();
        assertThat(applicable.getRequiredDocumentsWales()).isNull();
        assertThat(applicable.getWalesNoticeDetails()).isNull();
        assertThat(applicable.getDocumentsYouveUploaded()).isNull();
    }

    private static void answerNo(CitizenPossessionClaim claim, String answer) {
        WelshCompliance tenancy = claim.getWelshCompliance();
        switch (answer) {
            case "epcUpload" -> {
                claim.getRequiredDocumentsWales().setHasEnergyPerformanceCertificate(VerticalYesNo.NO);
                claim.getRequiredDocumentsWales().setNoEpcReason("Lost");
            }
            case "epcServed" -> {
                tenancy.setEnergyPerformanceServed(VerticalYesNo.NO);
                tenancy.setNoEnergyPerformanceServedReason("Not given");
            }
            case "gasUpload" -> {
                claim.getRequiredDocumentsWales().setHasGasSafetyReport(VerticalYesNo.NO);
                claim.getRequiredDocumentsWales().setNoGasReportReason("Lost");
            }
            case "gasServed" -> {
                tenancy.setGasSafetyReportServed(VerticalYesNo.NO);
                tenancy.setNoGasSafetyReportServedReason("Not given");
            }
            case "eicrUpload" -> {
                claim.getRequiredDocumentsWales().setHasElectricalInstallationConditionReport(VerticalYesNo.NO);
                claim.getRequiredDocumentsWales().setNoEicrReason("Lost");
            }
            default -> {
                tenancy.setElectricalInstallationServed(VerticalYesNo.NO);
                tenancy.setNoElectricalInstallationServedReason("Not given");
            }
        }
    }

}
