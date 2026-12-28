package uk.gov.hmcts.reform.pcs.paperscan.review;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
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
    PaperOnly paperOnly,
    Particulars particulars) {

    public PaperClaimReviewRequest(Address propertyAddress, String legislativeCountry, Claimant claimant,
                                   List<Claimant> additionalClaimants, String claimantType,
                                   List<Defendant> defendants, Tenancy tenancy, Rent rent, DailyRate dailyRate,
                                   String arrearsTotal, List<String> grounds, String otherGroundDescription) {
        this(propertyAddress, legislativeCountry, claimant, additionalClaimants, claimantType, defendants, tenancy,
             rent, dailyRate, arrearsTotal, grounds, otherGroundDescription, null, null, null, null, null);
    }

    public PaperClaimReviewRequest(Address propertyAddress, String legislativeCountry, Claimant claimant,
                                   List<Claimant> additionalClaimants, String claimantType,
                                   List<Defendant> defendants, Tenancy tenancy, Rent rent, DailyRate dailyRate,
                                   String arrearsTotal, List<String> grounds, String otherGroundDescription,
                                   Fees fees, StatementOfTruth statementOfTruth, Contact contact,
                                   PaperOnly paperOnly) {
        this(propertyAddress, legislativeCountry, claimant, additionalClaimants, claimantType, defendants, tenancy,
             rent, dailyRate, arrearsTotal, grounds, otherGroundDescription, fees, statementOfTruth, contact,
             paperOnly, null);
    }

    public PaperClaimReviewRequest(Address propertyAddress, String legislativeCountry, Claimant claimant,
                                   List<Claimant> additionalClaimants, String claimantType,
                                   List<Defendant> defendants, Tenancy tenancy, Rent rent, DailyRate dailyRate,
                                   String arrearsTotal, List<String> grounds, String otherGroundDescription,
                                   Fees fees, StatementOfTruth statementOfTruth) {
        this(propertyAddress, legislativeCountry, claimant, additionalClaimants, claimantType, defendants, tenancy,
             rent, dailyRate, arrearsTotal, grounds, otherGroundDescription, fees, statementOfTruth, null, null,
             null);
    }

    private static final ObjectMapper LINE_BREAKS = new ObjectMapper();

    /**
     * The request with every line break in its free text as one newline character, which is how the online claim
     * counts them, so what is validated is what is saved.
     */
    public PaperClaimReviewRequest withNormalisedLineBreaks() {
        JsonNode tree = LINE_BREAKS.valueToTree(this);
        normaliseLineBreaks(tree);
        try {
            return LINE_BREAKS.treeToValue(tree, PaperClaimReviewRequest.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("The answers could not be read back", e);
        }
    }

    private static void normaliseLineBreaks(JsonNode node) {
        if (node instanceof ObjectNode object) {
            object.properties().forEach(entry -> {
                if (entry.getValue().isTextual()) {
                    object.put(entry.getKey(), PaperGroundReasons.normalised(entry.getValue().textValue()));
                } else {
                    normaliseLineBreaks(entry.getValue());
                }
            });
        } else if (node instanceof ArrayNode array) {
            for (int i = 0; i < array.size(); i++) {
                if (array.get(i).isTextual()) {
                    array.set(i, PaperGroundReasons.normalised(array.get(i).textValue()));
                } else {
                    normaliseLineBreaks(array.get(i));
                }
            }
        }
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
                                           otherGroundDescription, fees, statementOfTruth, contact, paperOnly,
                                           particulars);
    }

    PaperClaimReviewRequest withDefendants(List<Defendant> newDefendants) {
        return new PaperClaimReviewRequest(propertyAddress, legislativeCountry, claimant, additionalClaimants,
                                           claimantType, newDefendants, tenancy, rent, dailyRate, arrearsTotal,
                                           grounds, otherGroundDescription, fees, statementOfTruth, contact,
                                           paperOnly, particulars);
    }

    PaperClaimReviewRequest withClaimantType(String newClaimantType) {
        return new PaperClaimReviewRequest(propertyAddress, legislativeCountry, claimant, additionalClaimants,
                                           newClaimantType, defendants, tenancy, rent, dailyRate, arrearsTotal,
                                           grounds, otherGroundDescription, fees, statementOfTruth, contact,
                                           paperOnly, particulars);
    }

    public PaperClaimReviewRequest withParticulars(Particulars newParticulars) {
        return new PaperClaimReviewRequest(propertyAddress, legislativeCountry, claimant, additionalClaimants,
                                           claimantType, defendants, tenancy, rent, dailyRate, arrearsTotal, grounds,
                                           otherGroundDescription, fees, statementOfTruth, contact, paperOnly,
                                           newParticulars);
    }

    public PaperClaimReviewRequest withFeesAndStatementOfTruth(Fees newFees, StatementOfTruth newStatementOfTruth) {
        return new PaperClaimReviewRequest(propertyAddress, legislativeCountry, claimant, additionalClaimants,
                                           claimantType, defendants, tenancy, rent, dailyRate, arrearsTotal, grounds,
                                           otherGroundDescription, newFees, newStatementOfTruth, contact, paperOnly,
                                           particulars);
    }

    public PaperClaimReviewRequest withContactAndPaperOnly(Contact newContact, PaperOnly newPaperOnly) {
        return new PaperClaimReviewRequest(propertyAddress, legislativeCountry, claimant, additionalClaimants,
                                           claimantType, defendants, tenancy, rent, dailyRate, arrearsTotal, grounds,
                                           otherGroundDescription, fees, statementOfTruth, newContact, newPaperOnly,
                                           particulars);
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

    /**
     * What the N119's particulars of claim say that the online claim asks in its own pages: a reason for each chosen
     * ground, the reasons that are for none of them, the numbers of the grounds the reasons name, the steps taken to
     * recover the arrears, the notice, what is known about the claimant and the defendants, the underlessee or
     * mortgagee, the claim in the alternative to possession, and the arrears. Every part is optional, and a part that
     * is absent is not asked of the caseworker or saved.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Particulars(List<GroundReason> groundReasons, Information arrearsRecovery, Notice notice,
                              Information defendantCircumstances, Information claimantCircumstances,
                              Underlessee underlesseeOrMortgagee, Alternatives alternatives, Arrears arrears,
                              List<String> unassignedReasons, List<String> namedGrounds) {

        public Particulars(List<GroundReason> groundReasons, Information arrearsRecovery, Notice notice,
                           Information defendantCircumstances, Information claimantCircumstances,
                           Underlessee underlesseeOrMortgagee, Alternatives alternatives, Arrears arrears) {
            this(groundReasons, arrearsRecovery, notice, defendantCircumstances, claimantCircumstances,
                 underlesseeOrMortgagee, alternatives, arrears, null, null);
        }

        public Particulars withGroundReasons(List<GroundReason> value) {
            return new Particulars(value, arrearsRecovery, notice, defendantCircumstances, claimantCircumstances,
                                   underlesseeOrMortgagee, alternatives, arrears, unassignedReasons, namedGrounds);
        }

        public Particulars withArrearsRecovery(Information value) {
            return new Particulars(groundReasons, value, notice, defendantCircumstances, claimantCircumstances,
                                   underlesseeOrMortgagee, alternatives, arrears, unassignedReasons, namedGrounds);
        }

        public Particulars withNotice(Notice value) {
            return new Particulars(groundReasons, arrearsRecovery, value, defendantCircumstances,
                                   claimantCircumstances, underlesseeOrMortgagee, alternatives, arrears,
                                   unassignedReasons, namedGrounds);
        }

        public Particulars withDefendantCircumstances(Information value) {
            return new Particulars(groundReasons, arrearsRecovery, notice, value, claimantCircumstances,
                                   underlesseeOrMortgagee, alternatives, arrears, unassignedReasons, namedGrounds);
        }

        public Particulars withClaimantCircumstances(Information value) {
            return new Particulars(groundReasons, arrearsRecovery, notice, defendantCircumstances, value,
                                   underlesseeOrMortgagee, alternatives, arrears, unassignedReasons, namedGrounds);
        }

        public Particulars withUnderlesseeOrMortgagee(Underlessee value) {
            return new Particulars(groundReasons, arrearsRecovery, notice, defendantCircumstances,
                                   claimantCircumstances, value, alternatives, arrears, unassignedReasons,
                                   namedGrounds);
        }

        public Particulars withAlternatives(Alternatives value) {
            return new Particulars(groundReasons, arrearsRecovery, notice, defendantCircumstances,
                                   claimantCircumstances, underlesseeOrMortgagee, value, arrears, unassignedReasons,
                                   namedGrounds);
        }

        public Particulars withArrears(Arrears value) {
            return new Particulars(groundReasons, arrearsRecovery, notice, defendantCircumstances,
                                   claimantCircumstances, underlesseeOrMortgagee, alternatives, value,
                                   unassignedReasons, namedGrounds);
        }

        public Particulars withUnassignedReasons(List<String> value) {
            return new Particulars(groundReasons, arrearsRecovery, notice, defendantCircumstances,
                                   claimantCircumstances, underlesseeOrMortgagee, alternatives, arrears, value,
                                   namedGrounds);
        }

        public Particulars withNamedGrounds(List<String> value) {
            return new Particulars(groundReasons, arrearsRecovery, notice, defendantCircumstances,
                                   claimantCircumstances, underlesseeOrMortgagee, alternatives, arrears,
                                   unassignedReasons, value);
        }
    }

    /**
     * A reason for possession written in N119 4.1, for one of the chosen grounds. {@code ground} is the value of
     * that ground's option, the value the chosen grounds are sent with.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GroundReason(String ground, String reason) {
    }

    /**
     * An answer the online claim asks as "is there any information" and then "give details".
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Information(Boolean provided, String details) {
    }

    /**
     * The notice served, N119 question 6. {@code type} is {@code NOTICE_SEEKING_POSSESSION}, {@code NOTICE_TO_QUIT}
     * or {@code OTHER}, as the online claim's notice types, and {@code serviceMethod} is a notice service method of the
     * online claim, which the paper form does not ask.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Notice(Boolean served, String type, String otherTypeDetails, String serviceMethod,
                         String dateServed) {
    }

    /**
     * The underlessee or mortgagee entitled to claim relief against forfeiture, N119 question 9.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Underlessee(Boolean present, Boolean nameKnown, String name, Boolean addressKnown,
                              Address address) {
    }

    /**
     * The claim in the alternative to possession: a demotion of the tenancy, an order suspending the right to buy, or
     * both. The housing act sections are names of the online claim's, the statement of express terms is asked for a
     * demotion, and each order has the reason for it.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Alternatives(Boolean demotion, Boolean suspension, String demotionHousingAct,
                               String suspensionHousingAct, Boolean expressTermsServed, String expressTermsDetails,
                               String demotionReason, String suspensionReason) {
    }

    /**
     * What the schedule of arrears that is attached to the claim says beyond its total: when the total was worked
     * out, the arrears when the notice was served, and a summary of the schedule, which is kept in a case note.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Arrears(String totalDate, String atNotice, ArrearsSchedule schedule) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ArrearsSchedule(Integer entries, String firstDate, String lastDate, String totalDue,
                                  String totalPaid, String closingBalance, Integer scanPage) {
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
