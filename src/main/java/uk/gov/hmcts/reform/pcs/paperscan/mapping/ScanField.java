package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import lombok.Getter;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanValueParser.PersonName;

import java.util.List;
import java.util.UUID;

import static uk.gov.hmcts.reform.pcs.paperscan.mapping.Form.N119;
import static uk.gov.hmcts.reform.pcs.paperscan.mapping.Form.N5;
import static uk.gov.hmcts.reform.pcs.paperscan.mapping.Form.OTHER;

/**
 * Every value read off the scanned forms, where it is printed, and where it goes on the case. This is the one place
 * to change to read another value: add a constant with the {@link Source}s to try in order, and the applier that
 * writes the parsed value into the case data the review event shows.
 *
 * <p>A source names the form, the section of that form (a numbered question of the N119, or the claimant or
 * defendant block of the N5) and the printed labels, which are matched as normalised text, never by page position.
 * The first source that has a value wins.</p>
 */
@Getter
public enum ScanField {

    PROPERTY_ADDRESS("propertyAddress", "Property address", ScanField::applyPropertyAddress,
        Source.addressBoxes(N119, "1"),
        Source.value(N5, null, "the claimant is claiming possession of", "claiming possession of")),

    CLAIMANT_NAME("claimantName", "Claimant name(s)", ScanField::applyClaimantNames,
        Source.parties(N5, Role.CLAIMANT),
        Source.value(N119, null, "name of claimant")),

    DEFENDANT_NAMES("defendantNames", "Defendant name(s)", ScanField::applyDefendantNames,
        Source.parties(N5, Role.DEFENDANT),
        Source.value(N119, null, "name of defendant"),
        Source.value(N5, null, "defendants name")),

    TENANCY_START_DATE("tenancyStartDate", "Tenancy start date", ScanField::applyTenancyStartDate,
        Source.date(N119, "3.1", "date tenancy started"),
        Source.of(Kind.WALES_START_DATE, N119)),

    RENT_AMOUNT("rentAmount", "Rent amount", ScanField::applyRentAmount,
        Source.money(N119, "3.2", "the current rent is"),
        Source.money(N119, "3", "the current rent is")),

    RENT_FREQUENCY("rentFrequency", "Rent frequency", ScanField::applyRentFrequency,
        Source.selection(N119, "3.2"),
        Source.of(Kind.WALES_RENT_PERIOD, N119)),

    DAILY_RENT("dailyRent", "Daily rate for unpaid rent", ScanField::applyDailyRent,
        Source.money(N119, "3.3", "any unpaid rent or charge for use and occupation should be calculated at")),

    TOTAL_ARREARS("totalArrears", "Total arrears", ScanField::applyTotalArrears,
        Source.money(OTHER, null, "total arrears", "total rent arrears", "arrears total", "amount of arrears"),
        Source.of(Kind.SCHEDULE_TOTAL, OTHER)),

    POSSESSION_GROUNDS("possessionGrounds", "Grounds for possession", ScanField::applyNothing,
        Source.ticks(N5)),

    FEE_NOT_INCLUDED("feeNotIncluded", "Why payment of the court fee is not included",
        ScanField::applyFeeNotIncluded, Source.of(Kind.FEE_REASON, N5)),

    FEE_PAYMENT_METHOD("feePaymentMethod", "How the court fee is paid", ScanField::applyFeePaymentMethod,
        Source.of(Kind.FEE_METHOD, N5)),

    FEE_ACCOUNT("feeAccount", "Fee account number and reference", ScanField::applyFeeAccount,
        Source.of(Kind.FEE_ACCOUNT, N5)),

    STATEMENT_OF_TRUTH("statementOfTruth", "Statement of truth", ScanField::applyStatementOfTruth,
        Source.of(Kind.STATEMENT_OF_TRUTH, N5)),

    GROUND_REASONS("groundReasons", "Reasons for possession", ScanField::applyText,
        Source.written(N119, "^\\s*4\\.1\\s",
                       "The reason the claimant is seeking possession is provided in section 3.1 of the claim form:",
                       "details are set out below", "details set out below"),
        Source.written(N119, "^\\s*\\(e\\)\\s+because", "because: (including any (other) statutory grounds)")),

    ARREARS_RECOVERY("arrearsRecovery", "Steps taken to recover the arrears", ScanField::applyText,
        Source.written(N119, "^\\s*5\\s*\\.\\s",
                       "The following steps have already been taken to recover any arrears:")),

    NOTICE("notice", "Notice served", ScanField::applyNotice,
        Source.of(Kind.NOTICE, N119)),

    DEFENDANT_CIRCUMSTANCES("defendantCircumstances", "Information about the defendant's circumstances",
        ScanField::applyText,
        Source.written(N119, "^\\s*7\\.1\\s",
                       "The following information is known about the defendant's circumstances:"),
        Source.written(N119, "^\\s*8\\s*\\.\\s+The following information",
                       "The following information is known about the defendant's circumstances:")),

    CLAIMANT_CIRCUMSTANCES("claimantCircumstances", "Information about the claimant", ScanField::applyText,
        Source.written(N119, "^\\s*8\\.1\\s",
                       "The claimant is asking the court to take the following financial or other information "
                           + "into account when making its decision whether or not to grant an order for "
                           + "possession:"),
        Source.written(N119, "^\\s*9a\\s*\\.\\s",
                       "The claimant(s) is/are asking the court to take the following financial or other "
                           + "information into account when making its decision whether or not to grant an order "
                           + "for possession:")),

    UNDERLESSEE_OR_MORTGAGEE("underlesseeOrMortgagee", "Underlessee or mortgagee", ScanField::applyUnderlessee,
        Source.of(Kind.UNDERLESSEE, N119)),

    ALTERNATIVES_TO_POSSESSION("alternativesToPossession", "Claim in the alternative to possession",
        ScanField::applyAlternatives, Source.of(Kind.ALTERNATIVES, N119)),

    EXPRESS_TERMS("expressTerms", "Statement of express terms of the demoted tenancy", ScanField::applyExpressTerms,
        Source.of(Kind.EXPRESS_TERMS, N119)),

    ALTERNATIVES_REASON("alternativesReason", "Details of the conduct alleged for the demotion or suspension",
        ScanField::applyText,
        Source.written(N119, "^\\s*14\\s*\\.\\s", "")),

    ARREARS_SCHEDULE("arrearsSchedule", "Schedule of rent arrears", ScanField::applyArrearsSchedule,
        Source.of(Kind.SCHEDULE, OTHER)),

    CLAIMANT_ADDRESS("claimantAddress", "Claimant address(es)", ScanField::applyPartyAddresses,
        Source.partyAddresses(N5, Role.CLAIMANT)),

    DEFENDANT_ADDRESS("defendantAddress", "Defendant address(es)", ScanField::applyPartyAddresses,
        Source.partyAddresses(N5, Role.DEFENDANT)),

    DOCUMENTS_CONTACT("documentsContact", "Address and contact details for documents",
        ScanField::applyDocumentsContact, Source.of(Kind.CONTACT, N5)),

    TENANCY_TYPE("tenancyType", "Type of tenancy", ScanField::applyTenancyType,
        Source.of(Kind.TENANCY_TYPE, N119),
        Source.of(Kind.WALES_TENANCY_TYPE, N119)),

    RESIDENTIAL_PROPERTY("residentialProperty", "Whether the claim includes residential property",
        ScanField::applyText, Source.of(Kind.RESIDENTIAL, N5)),

    HUMAN_RIGHTS_ACT("humanRightsAct", "Human Rights Act 1998 issues", ScanField::applyText,
        Source.yesNo(N5, "human rights act")),

    PERSONS_IN_POSSESSION("personsInPossession", "Persons in possession of the property", ScanField::applyText,
        Source.freeText(N119, "2",
                        "to the best of the claimants knowledge the following persons are in possession of the "
                            + "property")),

    LEGAL_COSTS("legalCosts", "Legal representative's costs", ScanField::applyMoney,
        Source.money(N5, null, "legal representatives costs")),

    TOTAL_AMOUNT("totalAmount", "Total amount", ScanField::applyMoney,
        Source.money(N5, null, "total amount"));

    public enum Role {
        CLAIMANT, DEFENDANT
    }

    /**
     * The boxes of the name and address block that the N5 repeats for each party, and the N119 has once for the
     * property.
     */
    public enum Box {
        FIRST_NAME("first name"),
        LAST_NAME("last name"),
        FIRST_LINE("first line of address", "building and street"),
        SECOND_LINE("second line of address"),
        TOWN("town or city"),
        COUNTY("county", "county optional"),
        POSTCODE("postcode");

        @Getter
        private final List<String> labels;

        Box(String... labels) {
            this.labels = List.of(labels);
        }
    }

    public enum Kind {
        VALUE, MONEY, DATE, ADDRESS_BOXES, PARTIES, SELECTION, TICKS, FEE_REASON, FEE_METHOD, FEE_ACCOUNT,
        STATEMENT_OF_TRUTH, PARTY_ADDRESSES, CONTACT, TENANCY_TYPE, RESIDENTIAL, YES_NO, FREE_TEXT, WRITTEN,
        NOTICE, UNDERLESSEE, ALTERNATIVES, EXPRESS_TERMS, SCHEDULE, SCHEDULE_TOTAL, WALES_TENANCY_TYPE,
        WALES_START_DATE, WALES_RENT_PERIOD
    }

    /**
     * Where to look for a value. A null section means anywhere on the form.
     */
    public record Source(Kind kind, Form form, String section, Role role, List<String> labels) {

        static Source value(Form form, String section, String... labels) {
            return new Source(Kind.VALUE, form, section, null, List.of(labels));
        }

        static Source money(Form form, String section, String... labels) {
            return new Source(Kind.MONEY, form, section, null, List.of(labels));
        }

        static Source date(Form form, String section, String... labels) {
            return new Source(Kind.DATE, form, section, null, List.of(labels));
        }

        static Source addressBoxes(Form form, String section) {
            return new Source(Kind.ADDRESS_BOXES, form, section, null, List.of());
        }

        static Source parties(Form form, Role role) {
            return new Source(Kind.PARTIES, form, null, role, List.of());
        }

        static Source partyAddresses(Form form, Role role) {
            return new Source(Kind.PARTY_ADDRESSES, form, null, role, List.of());
        }

        static Source yesNo(Form form, String heading) {
            return new Source(Kind.YES_NO, form, null, null, List.of(heading));
        }

        /**
         * Text written under a question: the regular expression its printed heading starts with, the words the form
         * prints for the heading (an empty string for none), and any other printed text under it.
         */
        static Source written(Form form, String heading, String printedHeading, String... printed) {
            List<String> labels = new java.util.ArrayList<>(List.of(heading, printedHeading));
            labels.addAll(List.of(printed));
            return new Source(Kind.WRITTEN, form, null, null, List.copyOf(labels));
        }

        static Source freeText(Form form, String section, String... headings) {
            return new Source(Kind.FREE_TEXT, form, section, null, List.of(headings));
        }

        static Source selection(Form form, String section) {
            return new Source(Kind.SELECTION, form, section, null, List.of());
        }

        static Source ticks(Form form) {
            return new Source(Kind.TICKS, form, null, null, List.of());
        }

        static Source of(Kind kind, Form form) {
            return new Source(kind, form, null, null, List.of());
        }
    }

    @FunctionalInterface
    interface Applier {
        boolean apply(PCSCase caseData, String text);
    }

    private final String key;
    private final String displayName;
    private final Applier applier;
    private final List<Source> sources;

    ScanField(String key, String displayName, Applier applier, Source... sources) {
        this.key = key;
        this.displayName = displayName;
        this.applier = applier;
        this.sources = List.of(sources);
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

    private static boolean applyClaimantNames(PCSCase caseData, String text) {
        return !ScanValueParser.partyNames(text).isEmpty();
    }

    private static boolean applyNothing(PCSCase caseData, String text) {
        return text != null && !text.isBlank();
    }

    private static boolean applyFeeNotIncluded(PCSCase caseData, String text) {
        return N5FeeReason.read(text).isPresent();
    }

    private static boolean applyFeePaymentMethod(PCSCase caseData, String text) {
        return N5PaymentMethod.fromDisplayName(text).isPresent();
    }

    private static boolean applyFeeAccount(PCSCase caseData, String text) {
        return FeeAccountReading.read(text).isPresent();
    }

    private static boolean applyStatementOfTruth(PCSCase caseData, String text) {
        return StatementOfTruthReading.read(text).isPresent();
    }

    private static boolean applyPartyAddresses(PCSCase caseData, String text) {
        return !ScanValueParser.partyAddresses(text).isEmpty();
    }

    private static boolean applyDocumentsContact(PCSCase caseData, String text) {
        return DocumentsContactReading.read(text).isPresent();
    }

    private static boolean applyNotice(PCSCase caseData, String text) {
        return NoticeReading.read(text).isPresent();
    }

    private static boolean applyUnderlessee(PCSCase caseData, String text) {
        return UnderlesseeReading.read(text).isPresent();
    }

    private static boolean applyAlternatives(PCSCase caseData, String text) {
        return AlternativesReading.read(text).isPresent();
    }

    private static boolean applyExpressTerms(PCSCase caseData, String text) {
        return ExpressTermsReading.read(text).isPresent();
    }

    private static boolean applyArrearsSchedule(PCSCase caseData, String text) {
        return ArrearsScheduleReading.read(text).isPresent();
    }

    private static boolean applyTenancyType(PCSCase caseData, String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        if (TenancyTypeReading.isOccupationContract(text)) {
            TenancyTypeReading.matchWales(text).ifPresent(type -> {
                OccupationLicenceDetailsWales details = caseData.getOccupationLicenceDetailsWales() != null
                    ? caseData.getOccupationLicenceDetailsWales() : new OccupationLicenceDetailsWales();
                details.setOccupationLicenceTypeWales(type);
                caseData.setOccupationLicenceDetailsWales(details);
            });
            return true;
        }
        TenancyTypeReading.match(text).ifPresent(type -> {
            TenancyLicenceDetails details = caseData.getTenancyLicenceDetails() != null
                ? caseData.getTenancyLicenceDetails() : new TenancyLicenceDetails();
            details.setTypeOfTenancyLicence(type);
            caseData.setTenancyLicenceDetails(details);
        });
        return true;
    }

    private static boolean applyText(PCSCase caseData, String text) {
        return text != null && !text.isBlank();
    }

    private static boolean applyMoney(PCSCase caseData, String text) {
        return ScanValueParser.money(text).isPresent();
    }

    private static boolean applyDefendantNames(PCSCase caseData, String text) {
        List<PersonName> names = ScanValueParser.partyNames(text);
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

    private static boolean applyDailyRent(PCSCase caseData, String text) {
        return ScanValueParser.money(text).map(amount -> {
            RentDetails rent = rentDetails(caseData);
            rent.setDailyCharge(amount);
            rent.setAmendedDailyCharge(amount);
            return true;
        }).orElse(false);
    }

    private static boolean applyTotalArrears(PCSCase caseData, String text) {
        boolean inCredit = text != null && text.trim().startsWith("-");
        return ScanValueParser.money(text).map(total -> {
            if (inCredit) {
                return true;
            }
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
