package uk.gov.hmcts.reform.pcs.paperscan.review;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;

import java.util.List;

/**
 * What the caseworker confirmed or corrected when reviewing a paper claim. It is also the shape of the answers the
 * review starts with. Amounts are decimal strings in pounds, enum values are the names of the online claim's enums,
 * the start date and the date the statement of truth was signed are ISO dates.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PaperClaimReviewRequest(
    Address propertyAddress,
    String legislativeCountry,
    Claimant claimant,
    List<Claimant> additionalClaimants,
    String claimantType,
    List<Defendant> defendants,
    Tenancy tenancy,
    Rent rent,
    DailyRate dailyRate,
    String arrearsTotal,
    List<String> grounds,
    String otherGroundDescription,
    Fees fees,
    StatementOfTruth statementOfTruth,
    Contact contact,
    PaperOnly paperOnly) {

    public PaperClaimReviewRequest(Address propertyAddress, String legislativeCountry, Claimant claimant,
                                   List<Claimant> additionalClaimants, String claimantType,
                                   List<Defendant> defendants, Tenancy tenancy, Rent rent, DailyRate dailyRate,
                                   String arrearsTotal, List<String> grounds, String otherGroundDescription) {
        this(propertyAddress, legislativeCountry, claimant, additionalClaimants, claimantType, defendants, tenancy,
             rent, dailyRate, arrearsTotal, grounds, otherGroundDescription, null, null, null, null);
    }

    public PaperClaimReviewRequest(Address propertyAddress, String legislativeCountry, Claimant claimant,
                                   List<Claimant> additionalClaimants, String claimantType,
                                   List<Defendant> defendants, Tenancy tenancy, Rent rent, DailyRate dailyRate,
                                   String arrearsTotal, List<String> grounds, String otherGroundDescription,
                                   Fees fees, StatementOfTruth statementOfTruth) {
        this(propertyAddress, legislativeCountry, claimant, additionalClaimants, claimantType, defendants, tenancy,
             rent, dailyRate, arrearsTotal, grounds, otherGroundDescription, fees, statementOfTruth, null, null);
    }

    /**
     * A claimant. The address is the one written for the claimant in section 1 of the N5; an organisation's name is
     * written in the first name box of the form, as the N5 has no box for an organisation.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Claimant(String type, String firstName, String lastName, String organisationName,
                           Address address) {

        public static final String PERSON = "PERSON";
        public static final String ORGANISATION = "ORGANISATION";

        public Claimant(String type, String firstName, String lastName, String organisationName) {
            this(type, firstName, lastName, organisationName, null);
        }

        public Claimant withAddress(Address newAddress) {
            return new Claimant(type, firstName, lastName, organisationName, newAddress);
        }
    }

    PaperClaimReviewRequest withClaimants(Claimant first, List<Claimant> others) {
        return new PaperClaimReviewRequest(propertyAddress, legislativeCountry, first, others, claimantType,
                                           defendants, tenancy, rent, dailyRate, arrearsTotal, grounds,
                                           otherGroundDescription, fees, statementOfTruth, contact, paperOnly);
    }

    PaperClaimReviewRequest withDefendants(List<Defendant> newDefendants) {
        return new PaperClaimReviewRequest(propertyAddress, legislativeCountry, claimant, additionalClaimants,
                                           claimantType, newDefendants, tenancy, rent, dailyRate, arrearsTotal,
                                           grounds, otherGroundDescription, fees, statementOfTruth, contact,
                                           paperOnly);
    }

    public PaperClaimReviewRequest withFeesAndStatementOfTruth(Fees newFees, StatementOfTruth newStatementOfTruth) {
        return new PaperClaimReviewRequest(propertyAddress, legislativeCountry, claimant, additionalClaimants,
                                           claimantType, defendants, tenancy, rent, dailyRate, arrearsTotal, grounds,
                                           otherGroundDescription, newFees, newStatementOfTruth, contact, paperOnly);
    }

    public PaperClaimReviewRequest withContactAndPaperOnly(Contact newContact, PaperOnly newPaperOnly) {
        return new PaperClaimReviewRequest(propertyAddress, legislativeCountry, claimant, additionalClaimants,
                                           claimantType, defendants, tenancy, rent, dailyRate, arrearsTotal, grounds,
                                           otherGroundDescription, fees, statementOfTruth, newContact, newPaperOnly);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Address(String addressLine1, String addressLine2, String addressLine3, String postTown,
                          String county, String postCode) {

        public AddressUK toAddressUK() {
            return AddressUK.builder()
                .addressLine1(addressLine1)
                .addressLine2(addressLine2)
                .addressLine3(addressLine3)
                .postTown(postTown)
                .county(county)
                .postCode(postCode)
                .build();
        }

        public static Address from(AddressUK address) {
            return address == null ? null : new Address(
                nullToEmpty(address.getAddressLine1()), nullToEmpty(address.getAddressLine2()),
                nullToEmpty(address.getAddressLine3()), nullToEmpty(address.getPostTown()),
                nullToEmpty(address.getCounty()), nullToEmpty(address.getPostCode()));
        }

        public boolean isBlank() {
            return java.util.stream.Stream.of(addressLine1, addressLine2, addressLine3, postTown, county, postCode)
                .allMatch(line -> line == null || line.isBlank());
        }

        private static String nullToEmpty(String value) {
            return value == null ? "" : value;
        }
    }

    /**
     * Where documents for the claimant are sent and how to reach them, from the details the claimant or their legal
     * representative gave on page 8 of the N5: an address that differs from the claimant's own, an email address and
     * a phone number.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Contact(Address address, String email, String phoneNumber) {
    }

    /**
     * Answers the paper forms ask that the online claim has no field for. They are kept on the case in a case note,
     * labelled as the form labels them. Amounts are decimal strings in pounds.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PaperOnly(Boolean includesResidentialProperty, Boolean humanRightsAct, String personsInPossession,
                            String legalRepresentativeCosts, String totalAmount, String reference,
                            String dxNumber) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Defendant(Boolean nameKnown, String firstName, String lastName, Boolean addressKnown,
                            Boolean addressSameAsProperty, Address correspondenceAddress) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Tenancy(String type, String otherTypeDetails, String walesType, String walesOtherTypeDetails,
                          String startDate) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Rent(String amount, String frequency, String otherFrequency, String dailyCharge) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DailyRate(String onForm, Boolean perDayCorrect, String amended) {
    }

    /**
     * How the court fee is paid. Either a reason payment is not included, or a payment method. The Help with Fees
     * reference goes with {@code HWF_ONLINE}, the explanation with {@code OTHER}, and the fee account number and
     * reference with the {@code PBA} method.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Fees(String notIncludedReason, String helpWithFeesReference, String otherReason,
                       String paymentMethod, String accountNumber, String reference) {
    }

    /**
     * The statement of truth. {@code completedBy} is a name of the online claim's statement of truth, and
     * {@code agreement} the agreement it ticks: {@code BELIEVE_TRUE} for the claimant and {@code AGREED} for the
     * claimant's legal representative. A firm is for the legal representative.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record StatementOfTruth(String completedBy, String agreement, String fullName, String position,
                                   String firmName, String dateSigned) {
    }
}
