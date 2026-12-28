package uk.gov.hmcts.reform.pcs.paperscan.review;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.service.AddressValidator;
import uk.gov.hmcts.reform.pcs.ccd.service.DefendantValidator;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Address;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Alternatives;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Arrears;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.GroundReason;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Information;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Notice;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Particulars;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Underlessee;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.EligibilityResult;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.EligibilityStatus;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.postcodecourt.service.EligibilityService;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.lenient;

/**
 * The validation of the answers that come from the N119's particulars of claim, with the limits and the rules of the
 * online claim's pages for the same answers.
 */
@ExtendWith(MockitoExtension.class)
class PaperClaimReviewValidatorParticularsTest {

    private static final Address ADDRESS = new Address("1 Bank Street", "", "", "Leeds", "", "LS1 1AA");

    @Mock
    private AddressValidator addressValidator;
    @Mock
    private DefendantValidator defendantValidator;
    @Mock
    private EligibilityService eligibilityService;

    private PaperClaimReviewValidator underTest;

    @BeforeEach
    void setUp() {
        underTest = new PaperClaimReviewValidator(addressValidator, defendantValidator, eligibilityService);
        lenient().when(addressValidator.validateAddressFields(any(AddressUK.class))).thenReturn(List.of());
        lenient().when(defendantValidator.validateDefendant1(any(), anyBoolean())).thenReturn(List.of());
        lenient().when(eligibilityService.checkEligibility(any(), any())).thenReturn(
            EligibilityResult.builder().status(EligibilityStatus.ELIGIBLE)
                .legislativeCountry(LegislativeCountry.ENGLAND).build());
    }

    @Test
    void shouldAcceptAClaimWithNoParticularsAndOneWithEveryParticularAnswered() {
        assertThat(underTest.validate(PaperClaimReviewServiceTest.validRequest())).isEmpty();
        assertThat(underTest.validate(with(new Particulars(
            List.of(new GroundReason("GROUND_8", "The arrears were over two months.")),
            new Information(true, "Letters were sent."), new Notice(true, "NOTICE_SEEKING_POSSESSION", null,
                                                                   "FIRST_CLASS_POST", "2026-09-03"),
            new Information(true, "He works part time."), new Information(false, null),
            new Underlessee(true, true, "Halifax", true, ADDRESS),
            null, new Arrears("2026-12-01", "4075.00", null), List.of("The claimants rely on ground 8."),
            List.of("8"))))).isEmpty();
    }

    @Test
    void shouldRefuseAReasonForAGroundThatIsLongerThanTheOnlineClaimTakes() {
        // Given
        String longReason = "x".repeat(501);

        // When / Then
        assertThat(underTest.validate(with(particulars().withGroundReasons(
            List.of(new GroundReason("GROUND_8", longReason))))))
            .containsExactly(
                "The reason for the ground Serious rent arrears (ground 8) must be 500 characters or fewer.");
    }

    @Test
    void shouldCheckEachReasonAgainstTheLimitAndNotTheirTotal() {
        // Given
        List<GroundReason> reasons = List.of(new GroundReason("GROUND_8", "a".repeat(300)),
                                             new GroundReason("GROUND_10", "b".repeat(300)));

        // When / Then
        assertThat(underTest.validate(withGrounds(List.of("GROUND_8", "GROUND_10"),
                                                  particulars().withGroundReasons(reasons)))).isEmpty();
    }

    @Test
    void shouldCheckTheReasonsOfTwoGroundsTheOnlineClaimKeepsAsOneTogether() {
        // Given
        PaperClaimReviewRequest valid = PaperClaimReviewServiceTest.validRequest();
        List<GroundReason> reasons = List.of(new GroundReason("SECURE_RENT_ARREARS", "a".repeat(300)),
                                             new GroundReason("SECURE_BREACH_OF_TENANCY", "b".repeat(300)));
        PaperClaimReviewRequest secure = new PaperClaimReviewRequest(
            valid.propertyAddress(), valid.legislativeCountry(), valid.claimant(), null, "PROVIDER_OF_SOCIAL_HOUSING",
            valid.defendants(), new PaperClaimReviewRequest.Tenancy("SECURE_TENANCY", null, null, null, "2019-03-01"),
            valid.rent(), valid.dailyRate(), valid.arrearsTotal(),
            List.of("SECURE_RENT_ARREARS", "SECURE_BREACH_OF_TENANCY"), null, valid.fees(), valid.statementOfTruth(),
            null, null, particulars().withGroundReasons(reasons));

        // When / Then
        assertThat(underTest.validate(secure)).containsExactly(
            "The reasons for the grounds Rent arrears (ground 1) and Breach of the tenancy (ground 1) together must "
                + "be 500 characters or fewer.");
    }

    @Test
    void shouldRefuseAReasonForAGroundThatIsNotChosenOrForNoGround() {
        // Given
        List<GroundReason> reasons = List.of(new GroundReason("GROUND_14", "Noise."),
                                             new GroundReason(null, "Everything."));

        // When / Then
        assertThat(underTest.validate(with(particulars().withGroundReasons(reasons)))).containsExactly(
            "A reason was given for the ground " + PaperGroundReasons.labelOf(
                PaperGrounds.Family.ASSURED_PRIVATE_LANDLORD, "GROUND_14")
                + ", which is not one of the grounds chosen. Choose the ground or remove its reason.",
            "A reason was given without a ground. Choose the ground it is for or remove it.");
    }

    @Test
    void shouldAcceptAReasonOfTheLimitWithLineBreaksCountedAsOneCharacterEach() {
        // Given
        String atTheLimit = "x".repeat(250) + "\r\n" + "x".repeat(249);
        String overTheLimit = atTheLimit + "x";

        // When / Then
        assertThat(atTheLimit.length()).isEqualTo(501);
        assertThat(underTest.validate(with(particulars().withGroundReasons(
            List.of(new GroundReason("GROUND_8", atTheLimit)))))).isEmpty();
        assertThat(underTest.validate(with(particulars().withGroundReasons(
            List.of(new GroundReason("GROUND_8", overTheLimit)))))).hasSize(1);
    }

    @Test
    void shouldCountALineBreakAsOneCharacterInEveryFreeTextField() {
        // Given
        String atTheLimit = "x".repeat(474) + "\r\n" + "x".repeat(25);

        // When / Then
        assertThat(underTest.validate(with(particulars().withArrearsRecovery(new Information(true, atTheLimit)))))
            .isEmpty();
        assertThat(underTest.validate(with(particulars().withArrearsRecovery(
            new Information(true, atTheLimit + "x"))))).hasSize(1);
        assertThat(underTest.validate(with(particulars().withClaimantCircumstances(
            new Information(true, "x".repeat(474) + "\r\n".repeat(475)))))).isEmpty();
    }

    @Test
    void shouldAskForTheStepsToRecoverTheArrearsAsTheOnlineClaimDoes() {
        assertThat(underTest.validate(with(particulars().withArrearsRecovery(new Information(null, null)))))
            .containsExactly("Say whether previous steps have been taken to recover the rent arrears.");
        assertThat(underTest.validate(with(particulars().withArrearsRecovery(new Information(true, " ")))))
            .containsExactly("Give details of the previous steps taken to recover the rent arrears.");
        assertThat(underTest.validate(with(particulars().withArrearsRecovery(new Information(true, "x".repeat(501))))))
            .containsExactly("The details of the previous steps taken to recover the rent arrears must be 500 "
                                 + "characters or fewer.");
    }

    @Test
    void shouldAskForTheInformationAboutTheClaimantAndTheDefendantsWithTheLimitOfTheOnlinePage() {
        assertThat(underTest.validate(with(particulars().withClaimantCircumstances(new Information(true, null)))))
            .containsExactly("Give details of the claimant's circumstances.");
        assertThat(underTest.validate(with(particulars().withClaimantCircumstances(
            new Information(true, "x".repeat(951))))))
            .containsExactly("The details of the claimant's circumstances must be 950 characters or fewer.");
        assertThat(underTest.validate(with(particulars().withDefendantCircumstances(new Information(null, null)))))
            .containsExactly("Say whether there is any information about the defendants' circumstances.");
        assertThat(underTest.validate(with(particulars().withDefendantCircumstances(
            new Information(true, "x".repeat(950)))))).isEmpty();
    }

    @Test
    void shouldAskForTheTypeOfNoticeAndTheDayItWasServed() {
        assertThat(underTest.validate(with(particulars().withNotice(new Notice(null, null, null, null, null)))))
            .containsExactly("Say whether a notice was served.");
        assertThat(underTest.validate(with(particulars().withNotice(new Notice(true, "SECTION_21", null, "BAD", "")))))
            .containsExactly("Select the type of notice that was served.",
                             "Select how the notice was served from the list.",
                             "Enter the date the notice was served.");
        assertThat(underTest.validate(with(particulars().withNotice(new Notice(true, "OTHER", " ", null,
                                                                               "2026-02-30")))))
            .containsExactly("Give details of the type of notice that was served.",
                             "Enter the date the notice was served as a real date.");
        assertThat(underTest.validate(with(particulars().withNotice(new Notice(true, "OTHER", "x".repeat(61), null,
                                                                               LocalDate.now().toString())))))
            .containsExactly("The details of the type of notice that was served must be 60 characters or fewer.",
                             "The date the notice was served cannot be today or in the future.");
        assertThat(underTest.validate(with(particulars().withNotice(new Notice(false, null, null, null, null)))))
            .isEmpty();
    }

    @Test
    void shouldAskForTheNameAndAddressOfAnUnderlesseeOrMortgageeThatThereIs() {
        assertThat(underTest.validate(with(particulars().withUnderlesseeOrMortgagee(
            new Underlessee(null, null, null, null, null)))))
            .containsExactly("Say whether there is an underlessee or mortgagee entitled to claim relief against "
                                 + "forfeiture.");
        assertThat(underTest.validate(with(particulars().withUnderlesseeOrMortgagee(
            new Underlessee(true, null, null, null, null)))))
            .containsExactly("Say whether you know the name of the underlessee or mortgagee.",
                             "Say whether you know the address for service of the underlessee or mortgagee.");
        assertThat(underTest.validate(with(particulars().withUnderlesseeOrMortgagee(
            new Underlessee(true, true, "", true, new Address("", "", "", "", "", ""))))))
            .containsExactly("Enter the name of the underlessee or mortgagee.",
                             "Enter the address for service of the underlessee or mortgagee.");
        assertThat(underTest.validate(with(particulars().withUnderlesseeOrMortgagee(
            new Underlessee(true, true, "x".repeat(61), true, new Address("1 Bank Street", "", "", "", "", "")))))
        ).containsExactly("The name of the underlessee or mortgagee must be 60 characters or fewer.",
                          "Enter the town or city of the address for service of the underlessee or mortgagee.",
                          "Enter the postcode of the address for service of the underlessee or mortgagee.");
        assertThat(underTest.validate(with(particulars().withUnderlesseeOrMortgagee(
            new Underlessee(false, null, null, null, null))))).isEmpty();
    }

    @Test
    void shouldAskForTheHousingActAndTheReasonForEachOrderAsTheOnlineClaimDoes() {
        // Given
        Alternatives incomplete = new Alternatives(true, true, null, null, null, null, null, null);

        // When / Then
        assertThat(underTest.validate(with(particulars().withAlternatives(incomplete)))).containsExactly(
            "Select the section of the Housing Act the claim for demotion of tenancy is made under.",
            "Give the reason for requesting a demotion of tenancy.",
            "Say whether the defendants were served with a statement of the express terms which will apply to the "
                + "demoted tenancy.",
            "Select the section of the Housing Act the suspension of right to buy claim is made under.",
            "Give the reason for requesting a suspension of right to buy.");
        assertThat(underTest.validate(with(particulars().withAlternatives(new Alternatives(
            true, false, "SECTION_121A", null, true, "x".repeat(951), "x".repeat(251), null)))))
            .containsExactly("Select the section of the Housing Act the claim for demotion of tenancy is made under.",
                             "The reason for requesting a demotion of tenancy must be 250 characters or fewer.",
                             "The details of the terms of the demoted tenancy must be 950 characters or fewer.");
        assertThat(underTest.validate(with(particulars().withAlternatives(new Alternatives(
            true, true, "SECTION_6A_2", "SECTION_121A", true, "Handed over on 20 August 2026", "Nuisance.",
            "Nuisance."))))).isEmpty();
    }

    @Test
    void shouldCheckTheDateAndTheAmountOfTheArrears() {
        assertThat(underTest.validate(with(particulars().withArrears(new Arrears("tomorrow", "lots", null)))))
            .containsExactly("Enter the date the rent arrears total was worked out as a real date.",
                             "Enter the rent arrears on the date the notice was served as an amount in pounds, for "
                                 + "example 1250.50.");
    }

    private static PaperClaimReviewRequest with(Particulars particulars) {
        return PaperClaimReviewServiceTest.validRequest().withParticulars(particulars);
    }

    private static PaperClaimReviewRequest withGrounds(List<String> grounds, Particulars particulars) {
        PaperClaimReviewRequest valid = PaperClaimReviewServiceTest.validRequest();
        return new PaperClaimReviewRequest(
            valid.propertyAddress(), valid.legislativeCountry(), valid.claimant(), valid.additionalClaimants(),
            valid.claimantType(), valid.defendants(), valid.tenancy(), valid.rent(), valid.dailyRate(),
            valid.arrearsTotal(), grounds, valid.otherGroundDescription(), valid.fees(), valid.statementOfTruth(),
            valid.contact(), valid.paperOnly(), particulars);
    }

    private static Particulars particulars() {
        return new Particulars(null, null, null, null, null, null, null, null);
    }
}
