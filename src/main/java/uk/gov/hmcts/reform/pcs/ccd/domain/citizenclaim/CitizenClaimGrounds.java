package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.EstateManagementGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.MandatoryGroundWales;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.MultiSelectList;
import static uk.gov.hmcts.ccd.sdk.type.FieldType.TextArea;

@Builder(toBuilder = true)
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CitizenClaimGrounds {

    private VerticalYesNo hasRentArrearsGrounds;

    @CCD(typeOverride = MultiSelectList, typeParameterOverride = "PrivateLandlordAssuredGround")
    private Set<PrivateLandlordAssuredGround> rentArrearsGrounds;

    private VerticalYesNo hasOtherGrounds;

    @CCD(typeOverride = MultiSelectList, typeParameterOverride = "PrivateLandlordAssuredGround")
    private Set<PrivateLandlordAssuredGround> otherGrounds;

    @CCD(typeOverride = TextArea)
    private String otherGroundsDetails;

    private List<ListValue<CitizenClaimGroundReason>> groundReasons;

    // Excluded tenancy only: replaces the assured grounds questions above
    private VerticalYesNo hasExcludedGrounds;

    @CCD(typeOverride = MultiSelectList, typeParameterOverride = "IntroductoryDemotedOrOtherGrounds")
    private Set<IntroductoryDemotedOrOtherGrounds> excludedGrounds;

    @CCD(typeOverride = TextArea)
    private String excludedOtherGroundDetails;

    @CCD(typeOverride = TextArea)
    private String excludedReason;

    // Asked instead of the assured or Wales grounds on an "Other" tenancy or occupation contract, with a reason for
    // each ground but rent arrears
    @CCD(typeOverride = MultiSelectList, typeParameterOverride = "IntroductoryDemotedOrOtherGrounds")
    private Set<IntroductoryDemotedOrOtherGrounds> otherTenancyGrounds;

    private List<ListValue<CitizenClaimOtherTenancyGroundReason>> otherTenancyGroundReasons;

    // Asked instead of the assured grounds on a regulated tenancy; "Others" is kept in otherGrounds and the owed
    // rent answer in hasRentArrearsGrounds, which is asked only with Ground 1
    @CCD(typeOverride = MultiSelectList, typeParameterOverride = "PrivateLandlordRegulatedGround")
    private Set<PrivateLandlordRegulatedGround> regulatedGrounds;

    private List<ListValue<CitizenClaimRegulatedGroundReason>> regulatedGroundReasons;

    // Asked instead of the England grounds for a property in Wales; "Others" is kept in otherGrounds
    @CCD(typeOverride = MultiSelectList, typeParameterOverride = "DiscretionaryGroundWales")
    private Set<DiscretionaryGroundWales> walesDiscretionaryGrounds;

    @CCD(typeOverride = MultiSelectList, typeParameterOverride = "MandatoryGroundWales")
    private Set<MandatoryGroundWales> walesMandatoryGrounds;

    // Chosen under section 160; each has its own reason in walesGroundReasons
    @CCD(typeOverride = MultiSelectList, typeParameterOverride = "EstateManagementGroundsWales")
    private Set<EstateManagementGroundsWales> walesEstateManagementGrounds;

    private List<ListValue<CitizenClaimWalesGroundReason>> walesGroundReasons;

    /**
     * The assured grounds chosen, rent arrears grounds and other grounds together.
     */
    public Set<PrivateLandlordAssuredGround> allGrounds() {
        Set<PrivateLandlordAssuredGround> all = new LinkedHashSet<>();
        Stream.of(rentArrearsGrounds, otherGrounds)
            .filter(Objects::nonNull)
            .flatMap(Set::stream)
            .filter(Objects::nonNull)
            .forEach(all::add);
        return all;
    }

    /**
     * The names of the chosen Wales grounds, discretionary before mandatory, with the estate management grounds
     * straight after section 160.
     */
    public Set<String> walesGroundCodes() {
        Set<String> codes = new LinkedHashSet<>();
        if (walesDiscretionaryGrounds != null) {
            walesDiscretionaryGrounds.stream()
                .filter(Objects::nonNull).sorted().forEach(ground -> {
                    codes.add(ground.name());
                    if (ground == DiscretionaryGroundWales.ESTATE_MANAGEMENT_GROUNDS_S160) {
                        chosenEstateManagementGrounds().forEach(estate -> codes.add(estate.name()));
                    }
                });
        }
        if (walesMandatoryGrounds != null) {
            walesMandatoryGrounds.stream()
                .filter(Objects::nonNull).sorted().forEach(ground -> codes.add(ground.name()));
        }
        return codes;
    }

    /**
     * The estate management grounds chosen, in the order the grounds page lists them.
     */
    public Set<EstateManagementGroundsWales> chosenEstateManagementGrounds() {
        Set<EstateManagementGroundsWales> chosen = new LinkedHashSet<>();
        if (walesEstateManagementGrounds != null) {
            walesEstateManagementGrounds.stream().filter(Objects::nonNull).sorted().forEach(chosen::add);
        }
        return chosen;
    }

    /**
     * The chosen Wales grounds asked for a reason: all but the rent arrears ones and section 160, whose estate
     * management grounds have their own.
     */
    public Set<String> walesGroundCodesNeedingReasons() {
        Set<String> codes = new LinkedHashSet<>(walesGroundCodes());
        codes.removeIf(code -> isWalesRentArrearsGround(code)
            || DiscretionaryGroundWales.ESTATE_MANAGEMENT_GROUNDS_S160.name().equals(code));
        return codes;
    }

    /**
     * The grounds chosen on an "Other" tenancy or occupation contract, in the order the grounds page lists them.
     */
    public Set<IntroductoryDemotedOrOtherGrounds> chosenOtherTenancyGrounds() {
        Set<IntroductoryDemotedOrOtherGrounds> chosen = new LinkedHashSet<>();
        if (otherTenancyGrounds != null) {
            otherTenancyGrounds.stream().filter(Objects::nonNull).sorted().forEach(chosen::add);
        }
        return chosen;
    }

    /**
     * The regulated tenancy grounds chosen, in the order the grounds page lists them.
     */
    public Set<PrivateLandlordRegulatedGround> chosenRegulatedGrounds() {
        Set<PrivateLandlordRegulatedGround> chosen = new LinkedHashSet<>();
        if (regulatedGrounds != null) {
            regulatedGrounds.stream().filter(Objects::nonNull).sorted().forEach(chosen::add);
        }
        return chosen;
    }

    /**
     * Whether a regulated tenancy claim is for rent arrears: Ground 1 is chosen and the claimant said they are owed
     * rent.
     */
    public boolean hasRegulatedRentArrearsGround() {
        return chosenRegulatedGrounds().contains(PrivateLandlordRegulatedGround.REGULATED_GROUND_1)
            && hasRentArrearsGrounds == VerticalYesNo.YES;
    }

    /**
     * Whether "Others" is chosen, which the Wales and regulated tenancy grounds keep in otherGrounds.
     */
    public boolean hasOtherGround() {
        return otherGrounds != null && otherGrounds.contains(PrivateLandlordAssuredGround.OTHER);
    }

    /**
     * Whether a Wales ground that is claimed for rent arrears is chosen: section 157 rent arrears, or the
     * mandatory section 181 or 187 grounds.
     */
    public boolean hasWalesRentArrearsGround() {
        return walesGroundCodes().stream().anyMatch(CitizenClaimGrounds::isWalesRentArrearsGround);
    }

    /**
     * Whether a mandatory Wales ground is offered on a secure contract, which has only these four.
     */
    public static boolean isOfferedOnSecureContract(MandatoryGroundWales ground) {
        return switch (ground) {
            case FAILURE_TO_GIVE_UP_POSSESSION_S170, LANDLORD_NOTICE_FT_END_S186, FAIL_TO_GIVE_UP_BREAK_NOTICE_S191,
                LANDLORD_BREAK_CLAUSE_S199 -> true;
            case LANDLORD_NOTICE_PERIODIC_S178, SERIOUS_ARREARS_PERIODIC_S181, SERIOUS_ARREARS_FIXED_TERM_S187,
                CONVERTED_FIXED_TERM_SCH12_25B2 -> false;
        };
    }

    /**
     * Whether a Wales ground code is one claimed for rent arrears: section 157, or the mandatory section 181 or 187.
     */
    // Built per call rather than held in a static field, which the CCD SDK would generate as a case field
    public static boolean isWalesRentArrearsGround(String ground) {
        return Stream.of(DiscretionaryGroundWales.RENT_ARREARS_S157,
                         MandatoryGroundWales.SERIOUS_ARREARS_PERIODIC_S181,
                         MandatoryGroundWales.SERIOUS_ARREARS_FIXED_TERM_S187)
            .map(Enum::name)
            .anyMatch(name -> name.equals(ground));
    }

}
