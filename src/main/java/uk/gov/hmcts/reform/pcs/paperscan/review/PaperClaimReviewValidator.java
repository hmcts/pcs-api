package uk.gov.hmcts.reform.pcs.paperscan.review;

import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.HelpWithFeesReference;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.DemotionOfTenancyHousingAct;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeType;
import uk.gov.hmcts.reform.pcs.ccd.domain.SuspensionOfRightToBuyHousingAct;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimHelpWithFees;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.AgreementClaimantLegalRep;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthAgreementClaimant;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthCompletedBy;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.service.AddressValidator;
import uk.gov.hmcts.reform.pcs.ccd.service.DefendantValidator;
import uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation.AddressRules;
import uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation.ClaimFieldLimits;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.FeeAccountReading;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.N5FeeReason;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.N5PaymentMethod;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Address;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Alternatives;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Arrears;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.GroundReason;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Information;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Notice;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Particulars;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Underlessee;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Claimant;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Contact;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.DailyRate;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Defendant;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Fees;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.PaperOnly;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Rent;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.StatementOfTruth;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Tenancy;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.EligibilityResult;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.EligibilityStatus;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.postcodecourt.service.EligibilityService;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Checks a reviewed paper claim with the validation the online claim runs on the same answers: the address, the
 * postcode's country and court, the defendants, the rent, the tenancy, the grounds, how the court fee is paid and the
 * statement of truth. Every error is a full sentence for the
 * caseworker.
 */
@Component
@RequiredArgsConstructor
public class PaperClaimReviewValidator {

    static final String PROPERTY_MUST_BE_IN_ENGLAND_OR_WALES = "The property must be located in England or Wales.";
    static final String NO_COURT_FOR_POSTCODE = "Based on the postcode, we cannot determine which court the claim "
        + "should be assigned to, so it cannot be made through this service.";

    private static final Pattern AMOUNT = Pattern.compile("\\d+(\\.\\d{1,2})?");
    private static final Pattern PBA_ACCOUNT = Pattern.compile("PBA\\d{7}");
    private static final int OTHER_FREQUENCY_MAX_LENGTH = 60;
    // The phone number the online claim's contact preferences take: 11 digits starting 0
    private static final Pattern PHONE_NUMBER = Pattern.compile("0\\d{10}");
    private static final Pattern PHONE_SEPARATORS = Pattern.compile("[\\s\\-()]");
    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");
    private static final int NOTICE_TYPE_DETAILS_MAX_LENGTH = 60;
    private static final ZoneId UK_ZONE_ID = ZoneId.of("Europe/London");

    private final AddressValidator addressValidator;
    private final DefendantValidator defendantValidator;
    private final EligibilityService eligibilityService;

    public List<String> validate(PaperClaimReviewRequest request) {
        if (request == null) {
            return List.of("Enter the claim details.");
        }
        List<String> errors = new ArrayList<>();
        Optional<LegislativeCountry> country = property(request, errors);
        claimant(request, country.orElse(null), errors);
        defendants(request.defendants(), errors);
        rent(request.rent(), request.dailyRate(), errors);
        tenancy(request.tenancy(), country.orElse(null), errors);
        grounds(request, country.orElse(null), errors);
        if (StringUtils.isNotBlank(request.arrearsTotal()) && !isAmount(request.arrearsTotal())) {
            errors.add("Enter the total arrears as an amount in pounds, for example 1250.50.");
        }
        fees(request.fees(), errors);
        statementOfTruth(request.statementOfTruth(), errors);
        contact(request.contact(), errors);
        paperOnly(request.paperOnly(), errors);
        particulars(request, country.orElse(null), errors);
        return errors;
    }

    private static void particulars(PaperClaimReviewRequest request, LegislativeCountry country,
                                    List<String> errors) {
        Particulars particulars = request.particulars();
        if (particulars == null) {
            return;
        }
        groundReasons(request, country, errors);
        information(particulars.arrearsRecovery(), "previous steps have been taken to recover the rent arrears",
                    "the previous steps taken to recover the rent arrears", ClaimFieldLimits.MEDIUM_TEXT, errors);
        information(particulars.claimantCircumstances(), "there is any information about the claimant's circumstances",
                    "the claimant's circumstances", ClaimFieldLimits.LONG_TEXT, errors);
        information(particulars.defendantCircumstances(),
                    "there is any information about the defendants' circumstances",
                    "the defendants' circumstances", ClaimFieldLimits.LONG_TEXT, errors);
        notice(particulars.notice(), errors);
        underlessee(particulars.underlesseeOrMortgagee(), errors);
        alternatives(particulars.alternatives(), errors);
        arrears(particulars.arrears(), errors);
    }

    /**
     * Each reason is for one of the chosen grounds, and none is longer than the online claim's reason for a ground.
     */
    private static void groundReasons(PaperClaimReviewRequest request, LegislativeCountry country,
                                      List<String> errors) {
        List<GroundReason> reasons = PaperGroundReasons.written(request.particulars().groundReasons());
        if (reasons.isEmpty()) {
            return;
        }
        Tenancy tenancy = request.tenancy();
        ClaimantType claimantType = ClaimantType.fromName(request.claimantType());
        Optional<PaperGrounds.Family> family = tenancy == null || country == null || claimantType == null
            || !claimantType.isApplicableFor(country) ? Optional.empty()
            : PaperGrounds.family(country.name(), tenancy.type(), tenancy.walesType(), request.claimantType());
        if (family.isEmpty() || request.grounds() == null) {
            return;
        }
        List<String> chosen = PaperGrounds.chosen(family.get(), request.grounds()).stream()
            .map(PaperGrounds.Ground::value).toList();
        for (GroundReason reason : reasons) {
            String ground = StringUtils.trimToEmpty(reason.ground());
            if (!chosen.contains(ground)) {
                errors.add(ground.isEmpty()
                               ? "A reason was given without a ground. Choose the ground it is for or remove it."
                               : "A reason was given for the ground %s, which is not one of the grounds chosen. "
                                   .formatted(PaperGroundReasons.labelOf(family.get(), ground))
                                   + "Choose the ground or remove its reason.");
            }
        }
        Map<String, String> byGround = PaperGroundReasons.resolve(family.get(), request.grounds(), reasons, null)
            .byGround();
        byGround.forEach((ground, reason) -> {
            if (length(reason) > PaperGroundReasons.MAX_REASON) {
                errors.add("The reason for the ground %s must be %d characters or fewer."
                               .formatted(PaperGroundReasons.labelOf(family.get(), ground),
                                          PaperGroundReasons.MAX_REASON));
            }
        });
        sharedRows(family.get(), request.grounds(), byGround, errors);
    }

    /**
     * Grounds the online claim keeps as one, as the rent arrears and the breach of a secure tenancy, keep the reasons
     * of both in the one reason it has room for.
     */
    private static void sharedRows(PaperGrounds.Family family, List<String> grounds, Map<String, String> byGround,
                                   List<String> errors) {
        Map<String, List<PaperGrounds.Ground>> rows = new LinkedHashMap<>();
        PaperGrounds.chosen(family, grounds).stream().filter(ground -> byGround.containsKey(ground.value()))
            .forEach(ground -> rows.computeIfAbsent(ground.category() + ground.code(), key -> new ArrayList<>())
                .add(ground));
        rows.values().stream().filter(row -> row.size() > 1).forEach(row -> {
            String together = row.stream().map(ground -> byGround.get(ground.value()))
                .collect(Collectors.joining("\n\n"));
            if (length(together) > PaperGroundReasons.MAX_REASON
                && row.stream().allMatch(ground -> length(byGround.get(ground.value()))
                    <= PaperGroundReasons.MAX_REASON)) {
                errors.add("The reasons for the grounds %s together must be %d characters or fewer."
                               .formatted(row.stream().map(PaperGrounds.Ground::label)
                                              .collect(Collectors.joining(" and ")), PaperGroundReasons.MAX_REASON));
            }
        });
    }

    private static void information(Information information, String question, String subject, int limit,
                                    List<String> errors) {
        if (information == null) {
            return;
        }
        if (information.provided() == null) {
            errors.add("Say whether %s.".formatted(question));
        } else if (information.provided() && StringUtils.isBlank(information.details())) {
            errors.add("Give details of %s.".formatted(subject));
        } else if (information.provided() && length(information.details()) > limit) {
            errors.add("The details of %s must be %d characters or fewer.".formatted(subject, limit));
        }
    }

    private static void notice(Notice notice, List<String> errors) {
        if (notice == null) {
            return;
        }
        if (notice.served() == null) {
            errors.add("Say whether a notice was served.");
            return;
        }
        if (!notice.served()) {
            return;
        }
        NoticeType type = StringUtils.isBlank(notice.type()) ? null : enumValue(NoticeType.values(), notice.type());
        if (type == null) {
            errors.add("Select the type of notice that was served.");
        } else if (type == NoticeType.OTHER) {
            if (StringUtils.isBlank(notice.otherTypeDetails())) {
                errors.add("Give details of the type of notice that was served.");
            } else if (length(notice.otherTypeDetails()) > NOTICE_TYPE_DETAILS_MAX_LENGTH) {
                errors.add("The details of the type of notice that was served must be %d characters or fewer."
                               .formatted(NOTICE_TYPE_DETAILS_MAX_LENGTH));
            }
        }
        if (StringUtils.isNotBlank(notice.serviceMethod())
            && enumValue(NoticeServiceMethod.values(), notice.serviceMethod()) == null) {
            errors.add("Select how the notice was served from the list.");
        }
        if (StringUtils.isBlank(notice.dateServed())) {
            errors.add("Enter the date the notice was served.");
        } else if (!isDate(notice.dateServed())) {
            errors.add("Enter the date the notice was served as a real date.");
        } else if (!LocalDate.parse(notice.dateServed()).isBefore(LocalDate.now(UK_ZONE_ID))) {
            errors.add("The date the notice was served cannot be today or in the future.");
        }
    }

    private static void underlessee(Underlessee underlessee, List<String> errors) {
        if (underlessee == null) {
            return;
        }
        if (underlessee.present() == null) {
            errors.add("Say whether there is an underlessee or mortgagee entitled to claim relief against "
                           + "forfeiture.");
            return;
        }
        if (!underlessee.present()) {
            return;
        }
        if (underlessee.nameKnown() == null) {
            errors.add("Say whether you know the name of the underlessee or mortgagee.");
        } else if (underlessee.nameKnown() && StringUtils.isBlank(underlessee.name())) {
            errors.add("Enter the name of the underlessee or mortgagee.");
        } else if (underlessee.nameKnown() && length(underlessee.name()) > ClaimFieldLimits.NAME) {
            errors.add("The name of the underlessee or mortgagee must be %d characters or fewer."
                           .formatted(ClaimFieldLimits.NAME));
        }
        if (underlessee.addressKnown() == null) {
            errors.add("Say whether you know the address for service of the underlessee or mortgagee.");
        } else if (underlessee.addressKnown()) {
            if (underlessee.address() == null || underlessee.address().isBlank()) {
                errors.add("Enter the address for service of the underlessee or mortgagee.");
            } else {
                address(underlessee.address(), "the address for service of the underlessee or mortgagee", errors);
            }
        }
    }

    private static void alternatives(Alternatives alternatives, List<String> errors) {
        if (alternatives == null) {
            return;
        }
        boolean demotion = Boolean.TRUE.equals(alternatives.demotion());
        boolean suspension = Boolean.TRUE.equals(alternatives.suspension());
        if (demotion) {
            if (enumValue(DemotionOfTenancyHousingAct.values(), alternatives.demotionHousingAct()) == null) {
                errors.add("Select the section of the Housing Act the claim for demotion of tenancy is made under.");
            }
            reason(alternatives.demotionReason(), "requesting a demotion of tenancy", errors);
            if (alternatives.expressTermsServed() == null) {
                errors.add("Say whether the defendants were served with a statement of the express terms which will "
                               + "apply to the demoted tenancy.");
            } else if (alternatives.expressTermsServed()) {
                if (StringUtils.isBlank(alternatives.expressTermsDetails())) {
                    errors.add("Give details of the terms of the demoted tenancy.");
                } else if (length(alternatives.expressTermsDetails()) > ClaimFieldLimits.LONG_TEXT) {
                    errors.add("The details of the terms of the demoted tenancy must be %d characters or fewer."
                                   .formatted(ClaimFieldLimits.LONG_TEXT));
                }
            }
        }
        if (suspension) {
            if (enumValue(SuspensionOfRightToBuyHousingAct.values(), alternatives.suspensionHousingAct()) == null) {
                errors.add("Select the section of the Housing Act the suspension of right to buy claim is made "
                               + "under.");
            }
            reason(alternatives.suspensionReason(), "requesting a suspension of right to buy", errors);
        }
    }

    private static void reason(String reason, String subject, List<String> errors) {
        if (StringUtils.isBlank(reason)) {
            errors.add("Give the reason for %s.".formatted(subject));
        } else if (length(reason) > ClaimFieldLimits.SHORT_TEXT) {
            errors.add("The reason for %s must be %d characters or fewer.".formatted(subject,
                                                                                    ClaimFieldLimits.SHORT_TEXT));
        }
    }

    private static void arrears(Arrears arrears, List<String> errors) {
        if (arrears == null) {
            return;
        }
        if (StringUtils.isNotBlank(arrears.totalDate()) && !isDate(arrears.totalDate())) {
            errors.add("Enter the date the rent arrears total was worked out as a real date.");
        }
        if (StringUtils.isNotBlank(arrears.atNotice()) && !isAmount(arrears.atNotice())) {
            errors.add("Enter the rent arrears on the date the notice was served as an amount in pounds, for example "
                           + "1250.50.");
        }
    }

    private Optional<LegislativeCountry> property(PaperClaimReviewRequest request, List<String> errors) {
        AddressUK address = toAddress(request.propertyAddress());
        if (address == null) {
            errors.add("Enter the property address.");
            return Optional.empty();
        }
        int before = errors.size();
        errors.addAll(addressValidator.validateAddressFields(address));
        if (StringUtils.isBlank(address.getAddressLine1())) {
            errors.add("Enter the first line of the property address.");
        }

        Optional<LegislativeCountry> country = country(request.legislativeCountry(), errors);
        if (errors.size() == before && country.isPresent()) {
            errors.addAll(postcodeErrors(address.getPostCode(), country.get()));
        }
        return country;
    }

    private static Optional<LegislativeCountry> country(String name, List<String> errors) {
        if (StringUtils.isBlank(name)) {
            errors.add("Select the country the property is in.");
            return Optional.empty();
        }
        try {
            LegislativeCountry country = LegislativeCountry.valueOf(name);
            if (!PaperClaimOptions.SUPPORTED_COUNTRIES.contains(country)) {
                errors.add(PROPERTY_MUST_BE_IN_ENGLAND_OR_WALES);
                return Optional.empty();
            }
            return Optional.of(country);
        } catch (IllegalArgumentException e) {
            errors.add(PROPERTY_MUST_BE_IN_ENGLAND_OR_WALES);
            return Optional.empty();
        }
    }

    private List<String> postcodeErrors(String postcode, LegislativeCountry chosen) {
        EligibilityResult eligibility = eligibilityService.checkEligibility(postcode, null);
        if (hasNoCourt(eligibility)) {
            return List.of(NO_COURT_FOR_POSTCODE);
        }
        if (eligibility.getStatus() == EligibilityStatus.LEGISLATIVE_COUNTRY_REQUIRED) {
            List<LegislativeCountry> border = eligibility.getLegislativeCountries();
            if (border != null && !border.contains(chosen)) {
                return List.of("The postcode is on the border of %s. Choose one of those countries.".formatted(
                    border.stream().map(LegislativeCountry::getLabel).collect(Collectors.joining(" and "))));
            }
            return hasNoCourt(eligibilityService.checkEligibility(postcode, chosen))
                ? List.of(NO_COURT_FOR_POSTCODE) : List.of();
        }
        if (eligibility.getLegislativeCountry() != null && eligibility.getLegislativeCountry() != chosen) {
            return List.of("This postcode is in %s.".formatted(eligibility.getLegislativeCountry().getLabel()));
        }
        return List.of();
    }

    private static boolean hasNoCourt(EligibilityResult eligibility) {
        return eligibility.getStatus() == EligibilityStatus.NO_MATCH_FOUND
            || eligibility.getStatus() == EligibilityStatus.MULTIPLE_MATCHES_FOUND;
    }

    private static void claimant(PaperClaimReviewRequest request, LegislativeCountry country, List<String> errors) {
        claimantParty(request.claimant(), "the claimant", errors);
        List<Claimant> additional = request.additionalClaimants() == null ? List.of() : request.additionalClaimants();
        for (int i = 0; i < additional.size(); i++) {
            claimantParty(additional.get(i), "claimant %d".formatted(i + 2), errors);
        }
        if (StringUtils.isBlank(request.claimantType())) {
            errors.add("Select the type of claimant.");
            return;
        }
        ClaimantType type = ClaimantType.fromName(request.claimantType());
        if (type == null) {
            errors.add("Select a type of claimant from the list.");
        } else if (country != null && !type.isApplicableFor(country)) {
            errors.add("The claimant type %s is not available for a property in %s.".formatted(
                type.getLabel(), country.getLabel()));
        }
    }

    private static void claimantParty(Claimant claimant, String who, List<String> errors) {
        claimantName(claimant, who, errors);
        if (claimant != null && claimant.type() != null && (claimant.address() == null
            || claimant.address().isBlank())) {
            errors.add("Enter the address of %s.".formatted(who));
        } else if (claimant != null && claimant.address() != null) {
            address(claimant.address(), "the address of " + who, errors);
        }
    }

    /**
     * An address as the online claim asks for one: a first line, a town or city and a postcode in the postcode format,
     * each line within what the address table holds.
     */
    private static void address(Address address, String subject, List<String> errors) {
        if (StringUtils.isBlank(address.addressLine1())) {
            errors.add("Enter the first line of %s.".formatted(subject));
        }
        if (StringUtils.isBlank(address.postTown())) {
            errors.add("Enter the town or city of %s.".formatted(subject));
        }
        if (StringUtils.isBlank(address.postCode())) {
            errors.add("Enter the postcode of %s.".formatted(subject));
        } else if (!AddressRules.isValidPostcode(address.postCode())) {
            errors.add("Enter a valid postcode for %s.".formatted(subject));
        } else if (length(address.postCode()) > ClaimFieldLimits.POSTCODE) {
            errors.add("The postcode of %s must be %d characters or fewer.".formatted(subject,
                                                                                    ClaimFieldLimits.POSTCODE));
        }
        if (Stream.of(address.addressLine1(), address.addressLine2(), address.addressLine3(), address.postTown(),
                      address.county())
            .anyMatch(line -> line != null && length(line) > ClaimFieldLimits.ADDRESS_LINE)) {
            errors.add("Each line of %s must be %d characters or fewer.".formatted(subject,
                                                                                 ClaimFieldLimits.ADDRESS_LINE));
        }
    }

    private static void contact(Contact contact, List<String> errors) {
        if (contact == null) {
            return;
        }
        if (contact.address() != null && !contact.address().isBlank()) {
            address(contact.address(), "the address for documents", errors);
        }
        if (StringUtils.isNotBlank(contact.email())) {
            if (length(contact.email()) > ClaimFieldLimits.EMAIL) {
                errors.add("The email address must be %d characters or fewer.".formatted(ClaimFieldLimits.EMAIL));
            } else if (!EMAIL.matcher(contact.email().trim()).matches()) {
                errors.add("Enter the email address in the format name@example.com.");
            }
        }
        if (StringUtils.isNotBlank(contact.phoneNumber())
            && !PHONE_NUMBER.matcher(PHONE_SEPARATORS.matcher(contact.phoneNumber()).replaceAll("")).matches()) {
            errors.add("Enter the phone number as 11 digits starting with 0, for example 01614960734.");
        }
    }

    private static void paperOnly(PaperOnly paperOnly, List<String> errors) {
        if (paperOnly == null) {
            return;
        }
        if (paperOnly.personsInPossession() != null
            && length(paperOnly.personsInPossession()) > ClaimFieldLimits.MEDIUM_TEXT) {
            errors.add("The persons in possession of the property must be %d characters or fewer."
                           .formatted(ClaimFieldLimits.MEDIUM_TEXT));
        }
        if (StringUtils.isNotBlank(paperOnly.legalRepresentativeCosts())
            && !isAmount(paperOnly.legalRepresentativeCosts())) {
            errors.add("Enter the legal representative's costs as an amount in pounds, for example 79.50.");
        }
        if (StringUtils.isNotBlank(paperOnly.totalAmount()) && !isAmount(paperOnly.totalAmount())) {
            errors.add("Enter the total amount as an amount in pounds, for example 483.50.");
        }
        if (paperOnly.reference() != null && length(paperOnly.reference()) > ClaimFieldLimits.SHORT_TEXT) {
            errors.add("The reference number must be %d characters or fewer.".formatted(ClaimFieldLimits.SHORT_TEXT));
        }
        if (paperOnly.dxNumber() != null && length(paperOnly.dxNumber()) > ClaimFieldLimits.SHORT_TEXT) {
            errors.add("The DX number must be %d characters or fewer.".formatted(ClaimFieldLimits.SHORT_TEXT));
        }
    }

    private static void claimantName(Claimant claimant, String who, List<String> errors) {
        String type = claimant == null ? null : claimant.type();
        if (Claimant.PERSON.equals(type)) {
            if (StringUtils.isBlank(claimant.firstName()) || StringUtils.isBlank(claimant.lastName())) {
                errors.add("Enter the first and last name of %s.".formatted(who));
            } else if (length(claimant.firstName()) > ClaimFieldLimits.NAME
                || length(claimant.lastName()) > ClaimFieldLimits.NAME) {
                errors.add("The first and last name of %s must be %d characters or fewer."
                               .formatted(who, ClaimFieldLimits.NAME));
            }
        } else if (Claimant.ORGANISATION.equals(type)) {
            if (StringUtils.isBlank(claimant.organisationName())) {
                errors.add("Enter the name of the organisation that is %s.".formatted(who));
            } else if (length(claimant.organisationName()) > ClaimFieldLimits.NAME) {
                errors.add("The name of the organisation that is %s must be %d characters or fewer."
                               .formatted(who, ClaimFieldLimits.NAME));
            }
        } else {
            errors.add("Say whether %s is a person or an organisation.".formatted(who));
        }
    }

    private static void grounds(PaperClaimReviewRequest request, LegislativeCountry country, List<String> errors) {
        List<String> chosen = request.grounds() == null ? List.of() : request.grounds();
        if (chosen.isEmpty()) {
            errors.add("Select at least one ground for possession.");
            return;
        }
        Tenancy tenancy = request.tenancy();
        ClaimantType claimantType = ClaimantType.fromName(request.claimantType());
        Optional<PaperGrounds.Family> family = tenancy == null || country == null || claimantType == null
            || !claimantType.isApplicableFor(country) ? Optional.empty()
            : PaperGrounds.family(country.name(), tenancy.type(), tenancy.walesType(), request.claimantType());
        if (family.isEmpty()) {
            return;
        }
        List<String> offered = PaperGrounds.grounds(family.get()).stream().map(PaperGrounds.Ground::value).toList();
        if (!offered.containsAll(chosen)) {
            errors.add("Select the grounds for possession from the list for this type of tenancy or contract.");
            return;
        }
        String description = request.otherGroundDescription();
        if (PaperGrounds.needsDescription(family.get(), chosen)) {
            if (StringUtils.isBlank(description)) {
                errors.add("Give details of the other ground for possession.");
            } else if (length(description) > ClaimFieldLimits.MEDIUM_TEXT) {
                errors.add("The details of the other ground for possession must be %d characters or fewer."
                               .formatted(ClaimFieldLimits.MEDIUM_TEXT));
            }
        }
    }

    private static void fees(Fees fees, List<String> errors) {
        boolean noPayment = fees != null && StringUtils.isNotBlank(fees.notIncludedReason());
        boolean method = fees != null && StringUtils.isNotBlank(fees.paymentMethod());
        if (!noPayment && !method) {
            errors.add("Say whether payment of the court fee is included or why it is not.");
            return;
        }
        if (noPayment && method) {
            errors.add("Choose either why payment of the court fee is not included or how it is paid, not both.");
            return;
        }
        if (noPayment) {
            feeNotIncluded(fees, errors);
        } else {
            feePaymentMethod(fees, errors);
        }
    }

    private static void feeNotIncluded(Fees fees, List<String> errors) {
        N5FeeReason reason = enumValue(N5FeeReason.values(), fees.notIncludedReason());
        if (reason == null) {
            errors.add("Select why payment of the court fee is not included from the list.");
        } else if (reason == N5FeeReason.HWF_ONLINE) {
            String reference = fees.helpWithFeesReference();
            if (StringUtils.isBlank(reference)) {
                errors.add("Enter the Help with Fees reference number.");
            } else if (length(reference) > CitizenClaimHelpWithFees.HWF_REFERENCE_MAX) {
                errors.add("The Help with Fees reference number must be %d characters or fewer."
                               .formatted(CitizenClaimHelpWithFees.HWF_REFERENCE_MAX));
            } else if (!HelpWithFeesReference.HWF_REFERENCE.matcher(StringUtils.deleteWhitespace(reference))
                .matches()) {
                errors.add("Enter the Help with Fees reference number in the format HWF-A1B-23C.");
            }
        } else if (reason == N5FeeReason.OTHER) {
            if (StringUtils.isBlank(fees.otherReason())) {
                errors.add("Explain why payment of the court fee is not included.");
            } else if (length(fees.otherReason()) > ClaimFieldLimits.SHORT_TEXT) {
                errors.add("The reason payment of the court fee is not included must be %d characters or fewer."
                               .formatted(ClaimFieldLimits.SHORT_TEXT));
            }
        }
    }

    private static void feePaymentMethod(Fees fees, List<String> errors) {
        N5PaymentMethod method = enumValue(N5PaymentMethod.values(), fees.paymentMethod());
        if (method == null) {
            errors.add("Select how the court fee is paid from the list.");
        } else if (method == N5PaymentMethod.PBA) {
            String account = FeeAccountReading.accountNumber(fees.accountNumber());
            if (StringUtils.isBlank(account)) {
                errors.add("Enter the fee account number.");
            } else if (!PBA_ACCOUNT.matcher(account).matches()) {
                errors.add("Enter the fee account number as PBA followed by 7 numbers, for example PBA1234567.");
            }
            if (fees.reference() != null && length(fees.reference()) > ClaimFieldLimits.SHORT_TEXT) {
                errors.add("The fee account reference must be %d characters or fewer."
                               .formatted(ClaimFieldLimits.SHORT_TEXT));
            }
        }
    }

    private static void statementOfTruth(StatementOfTruth statement, List<String> errors) {
        if (statement == null || StringUtils.isBlank(statement.completedBy())) {
            errors.add("Say who signed the statement of truth.");
            return;
        }
        StatementOfTruthCompletedBy completedBy = enumValue(StatementOfTruthCompletedBy.values(),
                                                            statement.completedBy());
        if (completedBy == null) {
            errors.add("Select who signed the statement of truth from the list.");
            return;
        }
        boolean legalRepresentative = completedBy == StatementOfTruthCompletedBy.LEGAL_REPRESENTATIVE;
        String expected = legalRepresentative ? AgreementClaimantLegalRep.AGREED.name()
            : StatementOfTruthAgreementClaimant.BELIEVE_TRUE.name();
        if (!expected.equals(statement.agreement())) {
            errors.add(legalRepresentative
                           ? "Confirm that the claimant believes the facts stated in the claim form are true and "
                               + "that you are authorised to sign the statement."
                           : "Confirm that you believe the facts stated in the claim form are true.");
        }
        if (StringUtils.isBlank(statement.fullName())) {
            errors.add("Enter the full name of the person who signed the statement of truth.");
        } else if (length(statement.fullName()) > ClaimFieldLimits.STATEMENT_OF_TRUTH_NAME) {
            errors.add("The full name of the person who signed the statement of truth must be %d characters or fewer."
                           .formatted(ClaimFieldLimits.STATEMENT_OF_TRUTH_NAME));
        }
        if (legalRepresentative) {
            requiredSigningText(statement.firmName(), "the name of the firm", errors);
            requiredSigningText(statement.position(), "the position or office held", errors);
        } else if (statement.position() != null
            && length(statement.position()) > ClaimFieldLimits.STATEMENT_OF_TRUTH_NAME) {
            errors.add("The position or office held must be %d characters or fewer."
                           .formatted(ClaimFieldLimits.STATEMENT_OF_TRUTH_NAME));
        }
        if (StringUtils.isNotBlank(statement.dateSigned()) && !isDate(statement.dateSigned())) {
            errors.add("Enter the date the statement of truth was signed as a real date.");
        }
    }

    private static void requiredSigningText(String value, String what, List<String> errors) {
        if (StringUtils.isBlank(value)) {
            errors.add("Enter %s of the claimant's legal representative.".formatted(what));
        } else if (length(value) > ClaimFieldLimits.STATEMENT_OF_TRUTH_NAME) {
            errors.add("%s of the claimant's legal representative must be %d characters or fewer."
                           .formatted(StringUtils.capitalize(what), ClaimFieldLimits.STATEMENT_OF_TRUTH_NAME));
        }
    }

    private static <E extends Enum<E>> E enumValue(E[] values, String name) {
        for (E value : values) {
            if (value.name().equals(name)) {
                return value;
            }
        }
        return null;
    }

    private void defendants(List<Defendant> defendants, List<String> errors) {
        if (defendants == null || defendants.isEmpty()) {
            errors.add("Add at least one defendant.");
            return;
        }
        List<DefendantDetails> details = new ArrayList<>();
        for (int i = 0; i < defendants.size(); i++) {
            int before = errors.size();
            Defendant defendant = defendants.get(i);
            defendantAnswers(defendant, i + 1, errors);
            if (errors.size() == before) {
                details.add(toDetails(defendant));
            }
        }
        if (details.size() == defendants.size()) {
            boolean several = details.size() > 1;
            errors.addAll(defendantValidator.validateDefendant1(details.getFirst(), several));
            if (several) {
                errors.addAll(defendantValidator.validateAdditionalDefendants(
                    details.stream().skip(1).map(detail -> ListValue.<DefendantDetails>builder().value(detail).build())
                        .toList()));
            }
        }
    }

    private static void defendantAnswers(Defendant defendant, int number, List<String> errors) {
        if (defendant == null || defendant.nameKnown() == null) {
            errors.add("Say whether you know the name of defendant %d.".formatted(number));
            return;
        }
        if (defendant.nameKnown() && (StringUtils.isBlank(defendant.firstName())
            || StringUtils.isBlank(defendant.lastName()))) {
            errors.add("Enter the first and last name of defendant %d.".formatted(number));
        }
        if (defendant.addressKnown() == null) {
            errors.add("Say whether you know the address for service of defendant %d.".formatted(number));
        } else if (defendant.addressKnown() && defendant.addressSameAsProperty() == null) {
            errors.add("Say whether the address for service of defendant %d is the address of the property."
                           .formatted(number));
        } else if (defendant.addressKnown() && !defendant.addressSameAsProperty()
            && defendant.correspondenceAddress() == null) {
            errors.add("Enter the address for service of defendant %d.".formatted(number));
        }
    }

    private static DefendantDetails toDetails(Defendant defendant) {
        boolean correspondence = Boolean.TRUE.equals(defendant.addressKnown())
            && Boolean.FALSE.equals(defendant.addressSameAsProperty());
        return DefendantDetails.builder()
            .nameKnown(VerticalYesNo.from(defendant.nameKnown()))
            .firstName(defendant.firstName())
            .lastName(defendant.lastName())
            .addressKnown(VerticalYesNo.from(defendant.addressKnown()))
            .addressSameAsPossession(VerticalYesNo.from(defendant.addressSameAsProperty()))
            .correspondenceAddress(correspondence ? toAddress(defendant.correspondenceAddress()) : null)
            .build();
    }

    private static void rent(Rent rent, DailyRate dailyRate, List<String> errors) {
        if (rent == null || StringUtils.isBlank(rent.amount())) {
            errors.add("Enter the rent as an amount in pounds.");
        } else if (!isAmount(rent.amount())) {
            errors.add("Enter the rent as an amount in pounds, for example 650.00.");
        }
        if (rent == null || StringUtils.isBlank(rent.frequency())) {
            errors.add("Select how often the rent is paid.");
            return;
        }
        RentPaymentFrequency frequency = frequency(rent.frequency());
        if (frequency == null) {
            errors.add("Select how often the rent is paid from the list.");
        } else if (frequency == RentPaymentFrequency.OTHER) {
            if (StringUtils.isBlank(rent.otherFrequency())
                || length(rent.otherFrequency()) > OTHER_FREQUENCY_MAX_LENGTH) {
                errors.add("Enter how often the rent is paid, in up to 60 characters.");
            }
            if (!isAmount(rent.dailyCharge())) {
                errors.add("Enter the amount per day that unpaid rent should be charged at, in pounds.");
            }
        } else if (dailyRate == null || dailyRate.perDayCorrect() == null) {
            errors.add("Say whether the amount per day that unpaid rent should be charged at is correct.");
        } else if (!dailyRate.perDayCorrect() && !isAmount(dailyRate.amended())) {
            errors.add("Enter the amount per day that unpaid rent should be charged at, in pounds.");
        }
    }

    private static RentPaymentFrequency frequency(String name) {
        try {
            return RentPaymentFrequency.valueOf(name);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static void tenancy(Tenancy tenancy, LegislativeCountry country, List<String> errors) {
        if (tenancy == null) {
            errors.add("Select the type of tenancy or licence.");
            return;
        }
        if (country == LegislativeCountry.WALES) {
            String type = tenancy.walesType();
            if (StringUtils.isBlank(type) || !isName(OccupationLicenceTypeWales.values(), type)) {
                errors.add("Select the type of occupation contract or licence.");
            } else if (OccupationLicenceTypeWales.OTHER.name().equals(type)
                && StringUtils.isBlank(tenancy.walesOtherTypeDetails())) {
                errors.add("Give details of the type of occupation contract or licence.");
            }
        } else if (country != null) {
            String type = tenancy.type();
            if (StringUtils.isBlank(type) || !isName(TenancyLicenceType.values(), type)) {
                errors.add("Select the type of tenancy or licence.");
            } else if (TenancyLicenceType.OTHER.name().equals(type)
                && StringUtils.isBlank(tenancy.otherTypeDetails())) {
                errors.add("Give details of the type of tenancy or licence.");
            }
        }
        if (StringUtils.isNotBlank(tenancy.startDate()) && !isDate(tenancy.startDate())) {
            errors.add("Enter the date the tenancy or licence began as a real date.");
        }
    }

    private static <E extends Enum<E>> boolean isName(E[] values, String name) {
        for (E value : values) {
            if (value.name().equals(name)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isDate(String value) {
        try {
            LocalDate.parse(value);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    private static boolean isAmount(String value) {
        return value != null && AMOUNT.matcher(value).matches();
    }

    private static AddressUK toAddress(Address address) {
        return address == null ? null : AddressUK.builder()
            .addressLine1(address.addressLine1())
            .addressLine2(address.addressLine2())
            .addressLine3(address.addressLine3())
            .postTown(address.postTown())
            .county(address.county())
            .postCode(address.postCode())
            .build();
    }

    private static int length(String value) {
        return PaperGroundReasons.length(value);
    }
}
