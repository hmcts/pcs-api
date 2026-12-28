package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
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
import uk.gov.hmcts.reform.pcs.ccd.page.CommonPageContent;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.util.PossessionGroundsValidationUtil;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.ClaimRoutingFlags;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.ENGLAND;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.NEVER_SHOW;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.and;
import static uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord.PrivateLandlordPageContent.ASSURED_TENANCY;
import static uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord.PrivateLandlordPageContent.GROUNDS_INFO;
import static uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord.PrivateLandlordPageContent.PLEASE_SELECT_AT_LEAST_ONE_GROUND;

/**
 * The private landlord's assured tenancy grounds when the claim is not for rent arrears. The rent arrears grounds
 * are offered here too, and need no reason; choosing one makes the claim one for rent arrears.
 */
@Component
@AllArgsConstructor
public class PrivateLandlordAssuredNoArrearsGroundsPage implements CcdPageConfiguration {

    public static final String PAGE_ID = "privateLandlordAssuredNoArrearsGrounds";

    private final PossessionGroundsValidationUtil possessionGroundsValidationUtil;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page(PAGE_ID, this::midEvent)
            .pageLabel("What are your grounds for possession?")
            .showCondition(and("claimDueToRentArrears=\"No\"", ASSURED_TENANCY, ENGLAND))
            .label(PAGE_ID + "-info", GROUNDS_INFO)
            .complex(PCSCase::getPrivateLandlordClaim)
            .complex(PrivateLandlordClaim::getGroundsForPossession)
                .readonly(PrivateLandlordGroundsForPossession::getShowAssuredReasonsPage, NEVER_SHOW, true)
                .optional(PrivateLandlordGroundsForPossession::getNoArrearsMandatoryGrounds)
                .optional(PrivateLandlordGroundsForPossession::getNoArrearsDiscretionaryGrounds)
                .optional(PrivateLandlordGroundsForPossession::getNoArrearsOtherGround)
                .mandatory(PrivateLandlordGroundsForPossession::getNoArrearsOtherGroundDescription,
                           "plGrounds_NoArrearsOtherGroundCONTAINS\"OTHER\"")
            .done()
            .done()
            .label(PAGE_ID + "-saveAndReturn", CommonPageContent.SAVE_AND_RETURN);
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> detailsBefore) {
        PCSCase caseData = details.getData();
        PrivateLandlordGroundsForPossession grounds = caseData.privateLandlordClaim().getGroundsForPossession();

        if (grounds == null || !PossessionGroundsValidationUtil.hasAtLeastOneGround(
            grounds.getNoArrearsMandatoryGrounds(), grounds.getNoArrearsDiscretionaryGrounds(),
            grounds.getNoArrearsOtherGround())) {
            return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
                .errorMessageOverride(PLEASE_SELECT_AT_LEAST_ONE_GROUND)
                .build();
        }

        AboutToStartOrSubmitResponse<PCSCase, State> response =
            possessionGroundsValidationUtil.validateOtherGroundDescription(
                caseData, grounds.getNoArrearsOtherGroundDescription());
        if (response.getErrorMessageOverride() != null) {
            return response;
        }

        if (choosesRentArrearsGround(grounds)) {
            moveToRentArrearsRoute(caseData, grounds);
        } else {
            grounds.setShowAssuredReasonsPage(
                YesOrNo.from(ClaimRoutingFlags.showsPrivateLandlordNoArrearsReasonsPage(grounds)));
        }
        return response;
    }

    private static boolean choosesRentArrearsGround(PrivateLandlordGroundsForPossession grounds) {
        return Stream.<PrivateLandlordAssuredGroundOption>concat(
                valuesOf(grounds.getNoArrearsMandatoryGrounds()).stream(),
                valuesOf(grounds.getNoArrearsDiscretionaryGrounds()).stream())
            .anyMatch(option -> option.getGround().isRentArrears());
    }

    /**
     * A rent arrears ground chosen here makes the claim one for rent arrears, as the citizen journey does: "Do your
     * grounds for possession include rent arrears?" becomes Yes, the rent arrears grounds are the ones chosen, and
     * the other grounds become additional grounds, whose reasons are kept as they are shared by both routes.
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

        grounds.setNoArrearsMandatoryGrounds(Set.of());
        grounds.setNoArrearsDiscretionaryGrounds(Set.of());
        grounds.setNoArrearsOtherGround(Set.of());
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
