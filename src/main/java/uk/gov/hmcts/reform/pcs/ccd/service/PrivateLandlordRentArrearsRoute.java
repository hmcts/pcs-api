package uk.gov.hmcts.reform.pcs.ccd.service;

import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredAdditionalOtherGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredRentArrearsGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredRentArrearsPossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredAdditionalDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredAdditionalMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGroundOption;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * A rent arrears ground chosen on the private landlord's no-arrears grounds list makes the claim one for rent
 * arrears, as the citizen journey does: "Do your grounds for possession include rent arrears?" becomes Yes, the rent
 * arrears grounds are the ones chosen, and the other grounds become additional grounds, whose reasons are kept as
 * they are shared by both routes.
 *
 * <p>This is applied after the grounds page, not by it. Moving the answers makes that page's show condition false,
 * and Manage Case cannot leave a page that its own mid-event response hides.
 */
public final class PrivateLandlordRentArrearsRoute {

    private PrivateLandlordRentArrearsRoute() {
    }

    /**
     * Moves the grounds to the rent arrears route when the no-arrears list has a rent arrears ground; otherwise
     * leaves the answers as they are.
     */
    public static void applyTo(PCSCase caseData) {
        if (!caseData.isPrivateLandlordCase()
            || caseData.getLegislativeCountry() != LegislativeCountry.ENGLAND
            || caseData.getClaimDueToRentArrears() != YesOrNo.NO
            || caseData.getTenancyLicenceDetails() == null
            || caseData.getTenancyLicenceDetails().combinedLicenceType() != CombinedLicenceType.ASSURED_TENANCY) {
            return;
        }
        PrivateLandlordGroundsForPossession grounds = caseData.privateLandlordClaim().getGroundsForPossession();
        if (grounds != null && choosesRentArrearsGround(grounds)) {
            moveToRentArrearsRoute(caseData, grounds);
        }
    }

    private static boolean choosesRentArrearsGround(PrivateLandlordGroundsForPossession grounds) {
        return Stream.<PrivateLandlordAssuredGroundOption>concat(
                valuesOf(grounds.getNoArrearsMandatoryGrounds()).stream(),
                valuesOf(grounds.getNoArrearsDiscretionaryGrounds()).stream())
            .anyMatch(option -> option.getGround().isRentArrears());
    }

    /**
     * The no-arrears answers are cleared to null rather than to empty sets, as the page that applies this does not
     * own them: the task list removes a key a callback clears, but does not write an empty one for another page.
     */
    private static void moveToRentArrearsRoute(PCSCase caseData, PrivateLandlordGroundsForPossession grounds) {
        Set<AssuredRentArrearsGround> rentArrearsGrounds = EnumSet.noneOf(AssuredRentArrearsGround.class);
        Set<PrivateLandlordAssuredAdditionalMandatoryGround> mandatory =
            EnumSet.noneOf(PrivateLandlordAssuredAdditionalMandatoryGround.class);
        Set<PrivateLandlordAssuredAdditionalDiscretionaryGround> discretionary =
            EnumSet.noneOf(PrivateLandlordAssuredAdditionalDiscretionaryGround.class);

        for (PrivateLandlordAssuredMandatoryGround ground : valuesOf(grounds.getNoArrearsMandatoryGrounds())) {
            if (ground.getGround().isRentArrears()) {
                rentArrearsGrounds.add(rentArrearsGroundOf(ground.getGround()));
            } else {
                mandatory.add(PrivateLandlordAssuredAdditionalMandatoryGround.valueOf(ground.name()));
            }
        }
        for (PrivateLandlordAssuredDiscretionaryGround ground : valuesOf(grounds.getNoArrearsDiscretionaryGrounds())) {
            if (ground.getGround().isRentArrears()) {
                rentArrearsGrounds.add(rentArrearsGroundOf(ground.getGround()));
            } else {
                discretionary.add(PrivateLandlordAssuredAdditionalDiscretionaryGround.valueOf(ground.name()));
            }
        }
        Set<AssuredAdditionalOtherGround> other = Set.copyOf(valuesOf(grounds.getNoArrearsOtherGround()));
        final boolean additionalGrounds = !mandatory.isEmpty() || !discretionary.isEmpty() || !other.isEmpty();

        caseData.setClaimDueToRentArrears(YesOrNo.YES);
        AssuredRentArrearsPossessionGrounds rentArrears = Optional.ofNullable(
            caseData.getAssuredRentArrearsPossessionGrounds()).orElseGet(AssuredRentArrearsPossessionGrounds::new);
        rentArrears.setRentArrearsGrounds(rentArrearsGrounds);
        caseData.setAssuredRentArrearsPossessionGrounds(rentArrears);
        caseData.setHasOtherAdditionalGrounds(YesOrNo.from(additionalGrounds));

        grounds.setAdditionalMandatoryGrounds(mandatory);
        grounds.setAdditionalDiscretionaryGrounds(discretionary);
        grounds.setAdditionalOtherGround(other);
        grounds.setAdditionalOtherGroundDescription(
            other.isEmpty() ? null : grounds.getNoArrearsOtherGroundDescription());
        grounds.setShowAssuredReasonsPage(YesOrNo.from(additionalGrounds));

        grounds.setNoArrearsMandatoryGrounds(null);
        grounds.setNoArrearsDiscretionaryGrounds(null);
        grounds.setNoArrearsOtherGround(null);
        grounds.setNoArrearsOtherGroundDescription(null);
    }

    private static AssuredRentArrearsGround rentArrearsGroundOf(PrivateLandlordAssuredGround ground) {
        return switch (ground) {
            case GROUND_8 -> AssuredRentArrearsGround.SERIOUS_RENT_ARREARS_GROUND8;
            case GROUND_10 -> AssuredRentArrearsGround.RENT_ARREARS_GROUND10;
            case GROUND_11 -> AssuredRentArrearsGround.PERSISTENT_DELAY_GROUND11;
            default -> throw new IllegalArgumentException("Not a rent arrears ground: " + ground);
        };
    }

    private static <T> Collection<T> valuesOf(Collection<T> values) {
        return values == null ? Set.of() : values;
    }
}
