package uk.gov.hmcts.reform.pcs.ccd.domain;

import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.ClaimFeeReadAccess;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.type.FieldType;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.CitizenAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.DefendantReadAccess;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGroundReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGroundReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WelshCompliance;

import java.util.List;
import java.util.Set;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.TextArea;

/**
 * The answers only a legal representative's claim for a private landlord asks for, and the read-only claim fee.
 * They are grouped so the case data class stays within the JVM's constructor parameter limit; each is still its own
 * case field.
 */
@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PrivateLandlordClaim {

    @CCD(
        label = "Are there any other claimants?",
        hint = "Other claimants might be people who share ownership of the property with the claimant.",
        searchable = false
    )
    private VerticalYesNo hasAdditionalClaimants;

    @CCD(label = "Additional claimant", searchable = false)
    private List<ListValue<AdditionalClaimantDetails>> additionalClaimants;

    @JsonUnwrapped(prefix = "plGrounds_")
    private PrivateLandlordGroundsForPossession groundsForPossession;

    @JsonUnwrapped(prefix = "plAssuredReasons_")
    private PrivateLandlordAssuredGroundReasons assuredGroundReasons;

    @JsonUnwrapped(prefix = "plRegulatedReasons_")
    private PrivateLandlordRegulatedGroundReasons regulatedGroundReasons;

    @CCD(searchable = false)
    private YesOrNo showPrivateLandlordOtherContractGroundsWales;

    @CCD(
        label = "What are your grounds for possession?",
        hint = "Select all that apply",
        searchable = false,
        typeOverride = FieldType.MultiSelectList,
        typeParameterOverride = "IntroductoryDemotedOrOtherGrounds"
    )
    private Set<IntroductoryDemotedOrOtherGrounds> privateLandlordOtherContractGroundsWales;

    @CCD(searchable = false)
    private YesOrNo showPrivateLandlordOtherContractReasonsWales;

    @JsonUnwrapped(prefix = "plWalesOtherReasons_")
    private IntroductoryDemotedOtherGroundReason privateLandlordOtherContractReasonsWales;


    @CCD(searchable = false)
    private ClientClaimantDetails clientClaimantDetails;

    @CCD(
        label = PCSCase.NOTICE_NOT_SERVED_REASON_LABEL,
        hint = "You can enter up to 500 characters",
        typeOverride = TextArea,
        access = {CitizenAccess.class, DefendantReadAccess.class}
    )
    private String noticeNotServedReason;

    @CCD(searchable = false)
    private WelshCompliance welshCompliance;

    // Read only, for every claim: filled in by the case view, on no event's pages
    @CCD(
        label = "Claim fee",
        access = {ClaimFeeReadAccess.class},
        searchable = false
    )
    private ClaimFee claimFee;
}
