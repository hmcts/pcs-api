package uk.gov.hmcts.reform.pcs.paperscan.review;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.AlternativesToPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantCircumstances;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantCircumstances;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.DemotionOfTenancy;
import uk.gov.hmcts.reform.pcs.ccd.domain.DemotionOfTenancyHousingAct;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.SuspensionOfRightToBuy;
import uk.gov.hmcts.reform.pcs.ccd.domain.SuspensionOfRightToBuyDemotionOfTenancy;
import uk.gov.hmcts.reform.pcs.ccd.domain.SuspensionOfRightToBuyHousingAct;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.UnderlesseeMortgageeDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.AgreementClaimantLegalRep;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthAgreementClaimant;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthCompletedBy;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Address;
import static uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Alternatives;
import static uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.DailyRate;
import static uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Defendant;
import static uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Information;
import static uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Particulars;
import static uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Rent;
import static uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.StatementOfTruth;
import static uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Tenancy;
import static uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Underlessee;

/**
 * Converts between the answers pcs-frontend works with and the case data the claim is saved from, which is what the
 * online claim's services read.
 */
@Component
public class PaperClaimAnswersMapper {

    /** The answers a scan pre-filled into the case data. */
    public PaperClaimReviewRequest answers(PCSCase caseData) {
        RentDetails rent = caseData.getRentDetails();
        boolean other = rent != null && rent.getFrequency() == RentPaymentFrequency.OTHER;
        return new PaperClaimReviewRequest(
            address(caseData.getPropertyAddress()),
            supportedCountry(caseData.getLegislativeCountry()),
            null,
            null,
            null,
            defendants(caseData),
            tenancy(caseData),
            new Rent(rent == null ? null : money(rent.getCurrentRent()),
                     rent == null || rent.getFrequency() == null ? null : rent.getFrequency().name(),
                     rent == null ? null : rent.getOtherFrequency(),
                     other ? money(rent.getDailyCharge()) : null),
            new DailyRate(rent == null ? null : money(rent.getDailyCharge()), null,
                          rent == null ? null : money(rent.getAmendedDailyCharge())),
            caseData.getRentArrears() == null ? null : money(caseData.getRentArrears().getTotal()),
            null,
            null);
    }

    /** The case data the reviewed claim is saved from. */
    public PCSCase caseData(PaperClaimReviewRequest request) {
        LegislativeCountry country = LegislativeCountry.valueOf(request.legislativeCountry());
        Tenancy tenancy = request.tenancy();
        var caseData = PCSCase.builder()
            .propertyAddress(address(request.propertyAddress()))
            .legislativeCountry(country)
            .claimantType(claimantType(request.claimantType()))
            .rentDetails(rentDetails(request))
            .rentArrears(rentArrears(request))
            .statementOfTruth(statementOfTruth(request.statementOfTruth()))
            .claimantCircumstances(circumstances(particulars(request).claimantCircumstances(),
                                                 information -> ClaimantCircumstances.builder()
                                                     .claimantCircumstancesSelect(information.select())
                                                     .claimantCircumstancesDetails(information.details()).build()))
            .defendantCircumstances(circumstances(particulars(request).defendantCircumstances(),
                                                  information -> DefendantCircumstances.builder()
                                                      .hasDefendantCircumstancesInfo(information.select())
                                                      .defendantCircumstancesInfo(information.details()).build()));

        List<DefendantDetails> defendants = request.defendants().stream().map(this::defendant).toList();
        caseData.defendant1(defendants.getFirst());
        if (defendants.size() > 1) {
            caseData.addAnotherDefendant(VerticalYesNo.YES)
                .additionalDefendants(defendants.stream().skip(1)
                                          .map(defendant -> ListValue.<DefendantDetails>builder()
                                              .id(UUID.randomUUID().toString()).value(defendant).build())
                                          .toList());
        } else {
            caseData.addAnotherDefendant(VerticalYesNo.NO);
        }

        LocalDate startDate = StringUtils.isBlank(tenancy.startDate()) ? null : LocalDate.parse(tenancy.startDate());
        if (country == LegislativeCountry.WALES) {
            caseData.occupationLicenceDetailsWales(OccupationLicenceDetailsWales.builder()
                .occupationLicenceTypeWales(OccupationLicenceTypeWales.valueOf(tenancy.walesType()))
                .otherLicenceTypeDetails(tenancy.walesOtherTypeDetails())
                .licenceStartDate(startDate)
                .build());
        } else {
            caseData.tenancyLicenceDetails(TenancyLicenceDetails.builder()
                .typeOfTenancyLicence(TenancyLicenceType.valueOf(tenancy.type()))
                .detailsOfOtherTypeOfTenancyLicence(tenancy.otherTypeDetails())
                .tenancyLicenceDate(startDate)
                .build());
        }
        PCSCase built = caseData.build();
        underlessee(built, particulars(request).underlesseeOrMortgagee());
        if (alternativesAreAsked(request)) {
            alternatives(built, particulars(request).alternatives());
        }
        return built;
    }

    /**
     * Whether the online claim asks about a demotion of the tenancy or a suspension of the right to buy, which it
     * does for a claim in England that is not a private landlord's. The paper's answers for any other claim are kept
     * in a case note.
     */
    static boolean alternativesAreAsked(PaperClaimReviewRequest request) {
        return LegislativeCountry.ENGLAND.name().equals(request.legislativeCountry())
            && !ClaimantType.PRIVATE_LANDLORD.name().equals(request.claimantType());
    }

    private static Particulars particulars(PaperClaimReviewRequest request) {
        return request.particulars() == null ? new Particulars(null, null, null, null, null, null, null, null)
            : request.particulars();
    }

    private record Answered(VerticalYesNo select, String details) {
    }

    private static <T> T circumstances(Information information, java.util.function.Function<Answered, T> build) {
        if (information == null || information.provided() == null) {
            return null;
        }
        return build.apply(new Answered(VerticalYesNo.from(information.provided()),
                                        information.provided() ? information.details() : null));
    }

    private static RentArrearsSection rentArrears(PaperClaimReviewRequest request) {
        if (StringUtils.isBlank(request.arrearsTotal())) {
            return null;
        }
        Particulars particulars = particulars(request);
        RentArrearsSection.RentArrearsSectionBuilder arrears = RentArrearsSection.builder()
            .total(new BigDecimal(request.arrearsTotal()));
        Information recovery = particulars.arrearsRecovery();
        if (recovery != null && recovery.provided() != null) {
            arrears.recoveryAttempted(VerticalYesNo.from(recovery.provided()))
                .recoveryAttemptDetails(recovery.provided() ? recovery.details() : null);
        }
        if (particulars.arrears() != null) {
            arrears.totalDate(date(particulars.arrears().totalDate()))
                .arrearsAtNoticeDate(StringUtils.isBlank(particulars.arrears().atNotice()) ? null
                    : new BigDecimal(particulars.arrears().atNotice()));
        }
        return arrears.build();
    }

    private static LocalDate date(String value) {
        return StringUtils.isBlank(value) ? null : LocalDate.parse(value);
    }

    private static void underlessee(PCSCase caseData, Underlessee underlessee) {
        if (underlessee == null || underlessee.present() == null) {
            return;
        }
        caseData.setHasUnderlesseeOrMortgagee(VerticalYesNo.from(underlessee.present()));
        if (underlessee.present()) {
            caseData.setAddAdditionalUnderlesseeOrMortgagee(VerticalYesNo.NO);
            caseData.setUnderlesseeOrMortgagee1(UnderlesseeMortgageeDetails.builder()
                .nameKnown(VerticalYesNo.from(underlessee.nameKnown()))
                .name(Boolean.TRUE.equals(underlessee.nameKnown()) ? underlessee.name() : null)
                .addressKnown(VerticalYesNo.from(underlessee.addressKnown()))
                .address(Boolean.TRUE.equals(underlessee.addressKnown()) ? address(underlessee.address()) : null)
                .build());
        }
    }

    private static void alternatives(PCSCase caseData, Alternatives alternatives) {
        if (alternatives == null) {
            return;
        }
        boolean demotion = Boolean.TRUE.equals(alternatives.demotion());
        boolean suspension = Boolean.TRUE.equals(alternatives.suspension());
        if (!demotion && !suspension) {
            return;
        }
        Set<AlternativesToPossession> chosen = new LinkedHashSet<>();
        if (suspension) {
            chosen.add(AlternativesToPossession.SUSPENSION_OF_RIGHT_TO_BUY);
        }
        if (demotion) {
            chosen.add(AlternativesToPossession.DEMOTION_OF_TENANCY);
        }
        caseData.setAlternativesToPossession(chosen);
        DemotionOfTenancyHousingAct demotionAct = demotion
            ? DemotionOfTenancyHousingAct.valueOf(alternatives.demotionHousingAct()) : null;
        SuspensionOfRightToBuyHousingAct suspensionAct = suspension
            ? SuspensionOfRightToBuyHousingAct.valueOf(alternatives.suspensionHousingAct()) : null;
        if (demotion) {
            boolean served = Boolean.TRUE.equals(alternatives.expressTermsServed());
            caseData.setDemotionOfTenancy(DemotionOfTenancy.builder()
                .housingAct(demotionAct)
                .statementOfExpressTermsServed(VerticalYesNo.from(served))
                .statementOfExpressTermsDetails(served ? alternatives.expressTermsDetails() : null)
                .reason(alternatives.demotionReason())
                .build());
        }
        if (suspension && !demotion) {
            caseData.setSuspensionOfRightToBuy(SuspensionOfRightToBuy.builder()
                .housingAct(suspensionAct).reason(alternatives.suspensionReason()).build());
        }
        if (suspension && demotion) {
            caseData.setSuspensionOfRightToBuyDemotionOfTenancy(SuspensionOfRightToBuyDemotionOfTenancy.builder()
                .suspensionOfRightToBuyActs(suspensionAct)
                .demotionOfTenancyActs(demotionAct)
                .suspensionOrderReason(alternatives.suspensionReason())
                .demotionOrderReason(alternatives.demotionReason())
                .build());
        }
    }

    private static StatementOfTruthDetails statementOfTruth(StatementOfTruth statement) {
        if (statement == null) {
            return null;
        }
        StatementOfTruthCompletedBy completedBy = StatementOfTruthCompletedBy.valueOf(statement.completedBy());
        StatementOfTruthDetails.StatementOfTruthDetailsBuilder details = StatementOfTruthDetails.builder()
            .completedBy(completedBy);
        if (completedBy == StatementOfTruthCompletedBy.CLAIMANT) {
            details.agreementClaimant(List.of(StatementOfTruthAgreementClaimant.valueOf(statement.agreement())))
                .fullNameParty(statement.fullName())
                .positionParty(StringUtils.trimToNull(statement.position()));
        } else {
            details.agreementClaimantLegalRep(List.of(AgreementClaimantLegalRep.valueOf(statement.agreement())))
                .fullNameLegalRep(statement.fullName())
                .firmNameLegalRep(statement.firmName())
                .positionLegalRep(statement.position());
        }
        return details.build();
    }

    private static RentDetails rentDetails(PaperClaimReviewRequest request) {
        Rent rent = request.rent();
        DailyRate dailyRate = request.dailyRate();
        RentPaymentFrequency frequency = RentPaymentFrequency.valueOf(rent.frequency());
        RentDetails.RentDetailsBuilder details = RentDetails.builder()
            .currentRent(new BigDecimal(rent.amount()))
            .frequency(frequency);
        if (frequency == RentPaymentFrequency.OTHER) {
            details.otherFrequency(rent.otherFrequency()).dailyCharge(new BigDecimal(rent.dailyCharge()));
        } else {
            details.perDayCorrect(VerticalYesNo.from(dailyRate.perDayCorrect()));
            if (Boolean.FALSE.equals(dailyRate.perDayCorrect())) {
                details.amendedDailyCharge(new BigDecimal(dailyRate.amended()));
            }
        }
        return details.build();
    }

    private static List<Defendant> defendants(PCSCase caseData) {
        List<Defendant> defendants = new ArrayList<>();
        if (caseData.getDefendant1() != null) {
            defendants.add(defendant(caseData.getDefendant1()));
        }
        if (caseData.getAdditionalDefendants() != null) {
            caseData.getAdditionalDefendants().forEach(added -> defendants.add(defendant(added.getValue())));
        }
        return defendants;
    }

    private static Defendant defendant(DefendantDetails details) {
        return new Defendant(yesNo(details.getNameKnown()), details.getFirstName(), details.getLastName(),
                             yesNo(details.getAddressKnown()), yesNo(details.getAddressSameAsPossession()),
                             details.getCorrespondenceAddress() == null ? null
                                 : address(details.getCorrespondenceAddress()));
    }

    private DefendantDetails defendant(Defendant defendant) {
        return DefendantDetails.builder()
            .nameKnown(VerticalYesNo.from(defendant.nameKnown()))
            .firstName(defendant.firstName())
            .lastName(defendant.lastName())
            .addressKnown(VerticalYesNo.from(defendant.addressKnown()))
            .addressSameAsPossession(VerticalYesNo.from(defendant.addressSameAsProperty()))
            .correspondenceAddress(Boolean.TRUE.equals(defendant.addressKnown())
                                       && Boolean.FALSE.equals(defendant.addressSameAsProperty())
                                       ? address(defendant.correspondenceAddress()) : null)
            .build();
    }

    private static Tenancy tenancy(PCSCase caseData) {
        TenancyLicenceDetails england = caseData.getTenancyLicenceDetails();
        OccupationLicenceDetailsWales wales = caseData.getOccupationLicenceDetailsWales();
        LocalDate start = england != null && england.getTenancyLicenceDate() != null
            ? england.getTenancyLicenceDate() : wales == null ? null : wales.getLicenceStartDate();
        return new Tenancy(
            england == null || england.getTypeOfTenancyLicence() == null ? null
                : england.getTypeOfTenancyLicence().name(),
            england == null ? null : england.getDetailsOfOtherTypeOfTenancyLicence(),
            wales == null || wales.getOccupationLicenceTypeWales() == null ? null
                : wales.getOccupationLicenceTypeWales().name(),
            wales == null ? null : wales.getOtherLicenceTypeDetails(),
            start == null ? null : start.toString());
    }

    private static Address address(AddressUK address) {
        return address == null ? new Address("", "", "", "", "", "")
            : new Address(blank(address.getAddressLine1()), blank(address.getAddressLine2()),
                          blank(address.getAddressLine3()), blank(address.getPostTown()),
                          blank(address.getCounty()), blank(address.getPostCode()));
    }

    private static AddressUK address(Address address) {
        return address == null ? null : AddressUK.builder()
            .addressLine1(address.addressLine1())
            .addressLine2(address.addressLine2())
            .addressLine3(address.addressLine3())
            .postTown(address.postTown())
            .county(address.county())
            .postCode(address.postCode())
            .build();
    }

    private static DynamicStringList claimantType(String name) {
        ClaimantType type = ClaimantType.valueOf(name);
        return DynamicStringList.builder()
            .value(DynamicStringListElement.builder().code(type.name()).label(type.getLabel()).build())
            .build();
    }

    private static String supportedCountry(LegislativeCountry country) {
        return country == LegislativeCountry.ENGLAND || country == LegislativeCountry.WALES ? country.name() : null;
    }

    private static Boolean yesNo(VerticalYesNo value) {
        return value == null ? null : value == VerticalYesNo.YES;
    }

    private static String money(BigDecimal amount) {
        return amount == null ? null : amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String blank(String value) {
        return value == null ? "" : value;
    }
}
