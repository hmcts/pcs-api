package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import lombok.Getter;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantInformation;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanValueParser.PersonName;

import java.util.List;
import java.util.UUID;

/**
 * Every value read off the scanned N5 and N119, with the printed labels it can be found under and where it goes on
 * the case. To read another value, add a constant here: the labels are matched as normalised text (see
 * {@link ScanFieldMapper}), and the applier writes the parsed value into the case data the review event shows.
 */
@Getter
public enum ScanField {

    PROPERTY_ADDRESS("propertyAddress", "Property address", ScanField::applyPropertyAddress,
        "property address", "address of the property", "the claimant is claiming possession of",
        "claiming possession of", "address of premises", "premises address", "property to be recovered"),

    CLAIMANT_NAME("claimantName", "Claimant name", ScanField::applyClaimantName,
        "claimant name", "claimants name", "name of claimant", "claimant full name", "landlord name"),

    DEFENDANT_NAMES("defendantNames", "Defendant name(s)", ScanField::applyDefendantNames,
        "defendant name", "defendants name", "name of defendant", "name of tenant", "tenant name",
        "defendant full name"),

    TENANCY_START_DATE("tenancyStartDate", "Tenancy start date", ScanField::applyTenancyStartDate,
        "tenancy start date", "start date of tenancy", "date tenancy began", "tenancy began on",
        "the defendants tenancy began on", "tenancy commenced on", "date of tenancy", "tenancy started on"),

    RENT_AMOUNT("rentAmount", "Rent amount", ScanField::applyRentAmount,
        "rent amount", "the rent is", "current rent", "amount of rent", "rent"),

    RENT_FREQUENCY("rentFrequency", "Rent frequency", ScanField::applyRentFrequency,
        "rent payable", "rent frequency", "frequency of rent", "rent is payable", "rent paid",
        "payment frequency"),

    TOTAL_ARREARS("totalArrears", "Total arrears", ScanField::applyTotalArrears,
        "total arrears", "total rent arrears", "arrears total", "arrears of rent", "amount of arrears",
        "rent arrears", "arrears");

    @FunctionalInterface
    interface Applier {
        boolean apply(PCSCase caseData, String text);
    }

    private final String key;
    private final String displayName;
    private final Applier applier;
    private final List<String> labels;

    ScanField(String key, String displayName, Applier applier, String... labels) {
        this.key = key;
        this.displayName = displayName;
        this.applier = applier;
        this.labels = List.of(labels);
    }

    /**
     * Writes the value into the case data. Returns false when the text cannot be understood as this field's value.
     */
    public boolean applyTo(PCSCase caseData, String text) {
        return applier.apply(caseData, text);
    }

    public static ScanField fromKey(String key) {
        for (ScanField field : values()) {
            if (field.key.equals(key)) {
                return field;
            }
        }
        throw new IllegalArgumentException("Unknown scan field: " + key);
    }

    private static boolean applyPropertyAddress(PCSCase caseData, String text) {
        return ScanValueParser.address(text).map(address -> {
            caseData.setPropertyAddress(address);
            return true;
        }).orElse(false);
    }

    private static boolean applyClaimantName(PCSCase caseData, String text) {
        return ScanValueParser.text(text).map(name -> {
            ClaimantInformation info = caseData.getClaimantInformation() != null
                ? caseData.getClaimantInformation() : new ClaimantInformation();
            info.setFallbackClaimantName(name);
            caseData.setClaimantInformation(info);
            return true;
        }).orElse(false);
    }

    private static boolean applyDefendantNames(PCSCase caseData, String text) {
        List<PersonName> names = ScanValueParser.personNames(text);
        if (names.isEmpty()) {
            return false;
        }
        caseData.setDefendant1(defendant(names.getFirst()));
        List<ListValue<DefendantDetails>> additional = names.stream()
            .skip(1)
            .map(name -> ListValue.<DefendantDetails>builder()
                .id(UUID.randomUUID().toString())
                .value(defendant(name))
                .build())
            .toList();
        caseData.setAddAnotherDefendant(VerticalYesNo.from(!additional.isEmpty()));
        caseData.setAdditionalDefendants(additional.isEmpty() ? null : additional);
        return true;
    }

    private static DefendantDetails defendant(PersonName name) {
        return DefendantDetails.builder()
            .nameKnown(VerticalYesNo.YES)
            .firstName(name.firstName())
            .lastName(name.lastName())
            .addressKnown(VerticalYesNo.YES)
            .addressSameAsPossession(VerticalYesNo.YES)
            .build();
    }

    private static boolean applyTenancyStartDate(PCSCase caseData, String text) {
        return ScanValueParser.date(text).map(date -> {
            TenancyLicenceDetails details = caseData.getTenancyLicenceDetails() != null
                ? caseData.getTenancyLicenceDetails() : new TenancyLicenceDetails();
            details.setTenancyLicenceDate(date);
            caseData.setTenancyLicenceDetails(details);
            return true;
        }).orElse(false);
    }

    private static boolean applyRentAmount(PCSCase caseData, String text) {
        return ScanValueParser.money(text).map(amount -> {
            rentDetails(caseData).setCurrentRent(amount);
            return true;
        }).orElse(false);
    }

    private static boolean applyRentFrequency(PCSCase caseData, String text) {
        return ScanValueParser.frequency(text).map(frequency -> {
            RentDetails rent = rentDetails(caseData);
            rent.setFrequency(frequency.frequency());
            if (frequency.frequency() == RentPaymentFrequency.OTHER) {
                rent.setOtherFrequency(frequency.otherDescription());
            }
            return true;
        }).orElse(false);
    }

    private static boolean applyTotalArrears(PCSCase caseData, String text) {
        return ScanValueParser.money(text).map(total -> {
            RentArrearsSection arrears = caseData.getRentArrears() != null
                ? caseData.getRentArrears() : new RentArrearsSection();
            arrears.setTotal(total);
            caseData.setRentArrears(arrears);
            return true;
        }).orElse(false);
    }

    private static RentDetails rentDetails(PCSCase caseData) {
        if (caseData.getRentDetails() == null) {
            caseData.setRentDetails(new RentDetails());
        }
        return caseData.getRentDetails();
    }
}
