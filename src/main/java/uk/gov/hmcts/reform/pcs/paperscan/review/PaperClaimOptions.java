package uk.gov.hmcts.reform.pcs.paperscan.review;

import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.DemotionOfTenancyHousingAct;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PaymentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.SuspensionOfRightToBuyHousingAct;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.AgreementClaimantLegalRep;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthAgreementClaimant;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthCompletedBy;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.service.DailyRentCalculator;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.N5FeeReason;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.N5Ground;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.N5PaymentMethod;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Claimant;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewStart.GroundOption;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewStart.Option;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewStart.Options;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The choices the review offers, labelled as the online claim labels them.
 */
public final class PaperClaimOptions {

    static final Set<LegislativeCountry> SUPPORTED_COUNTRIES =
        EnumSet.of(LegislativeCountry.ENGLAND, LegislativeCountry.WALES);

    private PaperClaimOptions() {
    }

    public static Options all(Set<N5Ground> ticked) {
        return all(ticked, List.of());
    }

    public static Options all(Set<N5Ground> ticked, List<String> namedGrounds) {
        Map<String, List<Option>> claimantTypes = new LinkedHashMap<>();
        SUPPORTED_COUNTRIES.forEach(country -> claimantTypes.put(country.name(), Arrays.stream(ClaimantType.values())
            .filter(type -> type.isApplicableFor(country))
            .map(type -> new Option(type.name(), type.getLabel()))
            .toList()));

        Map<String, BigDecimal> divisors = new LinkedHashMap<>();
        for (RentPaymentFrequency frequency : RentPaymentFrequency.values()) {
            if (frequency != RentPaymentFrequency.OTHER) {
                divisors.put(frequency.name(), DailyRentCalculator.divisor(frequency));
            }
        }

        Map<String, List<GroundOption>> groundSets = new LinkedHashMap<>();
        for (PaperGrounds.Family family : PaperGrounds.Family.values()) {
            Set<String> preselected = PaperGrounds.preselected(family, ticked, namedGrounds);
            groundSets.put(family.name(), PaperGrounds.grounds(family).stream()
                .map(ground -> new GroundOption(ground.value(), ground.label(), ground.group(), ground.rentArrears(),
                                                ground.needsDescription(),
                                                preselected.contains(ground.value())))
                .toList());
        }

        return new Options(claimantTypes, List.of(new Option(Claimant.PERSON, "A person"),
                                                  new Option(Claimant.ORGANISATION, "An organisation")),
                           options(TenancyLicenceType.values()), options(OccupationLicenceTypeWales.values()),
                           options(RentPaymentFrequency.values()), divisors, groundSets, PaperGrounds.familyKeys(),
                           feeNotIncludedReasons(), paymentMethods(), statementOfTruthSigners(),
                           statementOfTruthAgreements(), options(NoticeType.values()),
                           options(NoticeServiceMethod.values()), housingActs());
    }

    private static Map<String, List<Option>> housingActs() {
        return Map.of("demotion", options(DemotionOfTenancyHousingAct.values()),
                      "suspension", options(SuspensionOfRightToBuyHousingAct.values()));
    }

    private static List<Option> feeNotIncludedReasons() {
        return List.of(new Option(N5FeeReason.HWF_ONLINE.name(), "I have applied for Help with Fees online"),
                       new Option(N5FeeReason.HWF_EX160.name(), "I am applying for Help with Fees (form EX160)"),
                       new Option(N5FeeReason.OTHER.name(), "Other"));
    }

    private static List<Option> paymentMethods() {
        return List.of(new Option(N5PaymentMethod.CARD.name(), PaymentType.CARD.getLabel()),
                       new Option(N5PaymentMethod.PHONE.name(), "Pay over the phone"),
                       new Option(N5PaymentMethod.EMAIL.name(), "Email me details of how to pay"),
                       new Option(N5PaymentMethod.CHEQUE.name(), "Send a cheque or postal order"),
                       new Option(N5PaymentMethod.IN_PERSON.name(), "Pay in person at the court or office counter"),
                       new Option(N5PaymentMethod.PBA.name(), PaymentType.PBA.getLabel()));
    }

    private static List<Option> statementOfTruthSigners() {
        return Arrays.stream(StatementOfTruthCompletedBy.values())
            .map(signer -> new Option(signer.name(), ccdLabel(signer)))
            .toList();
    }

    private static Map<String, List<Option>> statementOfTruthAgreements() {
        return Map.of(
            StatementOfTruthCompletedBy.CLAIMANT.name(),
            List.of(new Option(StatementOfTruthAgreementClaimant.BELIEVE_TRUE.name(),
                               StatementOfTruthAgreementClaimant.BELIEVE_TRUE.getLabel())),
            StatementOfTruthCompletedBy.LEGAL_REPRESENTATIVE.name(),
            List.of(new Option(AgreementClaimantLegalRep.AGREED.name(),
                               AgreementClaimantLegalRep.AGREED.getLabel())));
    }

    private static String ccdLabel(Enum<?> value) {
        try {
            return value.getDeclaringClass().getField(value.name()).getAnnotation(CCD.class).label();
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException("No such enum constant: " + value, e);
        }
    }

    private static <E extends Enum<E> & HasLabel> List<Option> options(E[] values) {
        return Arrays.stream(values).map(value -> new Option(value.name(), value.getLabel())).toList();
    }
}
