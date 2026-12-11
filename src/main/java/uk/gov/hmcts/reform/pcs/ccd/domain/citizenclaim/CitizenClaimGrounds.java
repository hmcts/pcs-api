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

import java.util.List;
import java.util.Set;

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

}
