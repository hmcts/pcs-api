package uk.gov.hmcts.reform.pcs.paperscan.review;

import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.service.AddressValidator;
import uk.gov.hmcts.reform.pcs.ccd.service.DefendantValidator;
import uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation.ClaimFieldLimits;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Address;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Claimant;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.DailyRate;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Defendant;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Rent;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Tenancy;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.EligibilityResult;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.EligibilityStatus;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.postcodecourt.service.EligibilityService;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Checks a reviewed paper claim with the validation the online claim runs on the same answers: the address, the
 * postcode's country and court, the defendants, the rent and the tenancy. Every error is a full sentence for the
 * caseworker.
 */
@Component
@RequiredArgsConstructor
public class PaperClaimReviewValidator {

    static final String PROPERTY_MUST_BE_IN_ENGLAND_OR_WALES = "The property must be located in England or Wales.";
    static final String NO_COURT_FOR_POSTCODE = "Based on the postcode, we cannot determine which court the claim "
        + "should be assigned to, so it cannot be made through this service.";

    private static final Pattern AMOUNT = Pattern.compile("\\d+(\\.\\d{1,2})?");
    private static final int OTHER_FREQUENCY_MAX_LENGTH = 60;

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
        return errors;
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
        String type = claimant == null ? null : claimant.type();
        if (Claimant.PERSON.equals(type)) {
            if (StringUtils.isBlank(claimant.firstName()) || StringUtils.isBlank(claimant.lastName())) {
                errors.add("Enter the first and last name of %s.".formatted(who));
            } else if (claimant.firstName().length() > ClaimFieldLimits.NAME
                || claimant.lastName().length() > ClaimFieldLimits.NAME) {
                errors.add("The first and last name of %s must be %d characters or fewer."
                               .formatted(who, ClaimFieldLimits.NAME));
            }
        } else if (Claimant.ORGANISATION.equals(type)) {
            if (StringUtils.isBlank(claimant.organisationName())) {
                errors.add("Enter the name of the organisation that is %s.".formatted(who));
            } else if (claimant.organisationName().length() > ClaimFieldLimits.NAME) {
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
            } else if (description.length() > ClaimFieldLimits.MEDIUM_TEXT) {
                errors.add("The details of the other ground for possession must be %d characters or fewer."
                               .formatted(ClaimFieldLimits.MEDIUM_TEXT));
            }
        }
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
                || rent.otherFrequency().length() > OTHER_FREQUENCY_MAX_LENGTH) {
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
}
