package uk.gov.hmcts.reform.pcs.ccd.service.ground;

import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredRentArrearsGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredRentArrearsPossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGroundOption;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGroundReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGroundReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundEntity;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The grounds of a legal representative's claim for a private landlord's assured or regulated tenancy, filed under
 * the private landlord categories and codes a citizen's claim uses, so the claim form and tabs read one encoding.
 */
@Service
public class PrivateLandlordClaimGroundService {

    public List<ClaimGroundEntity> assuredGrounds(PCSCase pcsCase) {
        PrivateLandlordGroundsForPossession grounds = groundsOf(pcsCase);
        Set<PrivateLandlordAssuredGround> chosen = EnumSet.noneOf(PrivateLandlordAssuredGround.class);
        String otherGroundDescription;

        if (pcsCase.getClaimDueToRentArrears() == YesOrNo.YES) {
            AssuredRentArrearsPossessionGrounds rentArrearsGrounds = pcsCase.getAssuredRentArrearsPossessionGrounds();
            if (rentArrearsGrounds != null) {
                valuesOf(rentArrearsGrounds.getRentArrearsGrounds()).stream()
                    .map(PrivateLandlordClaimGroundService::toGround)
                    .forEach(chosen::add);
            }
            boolean additionalGrounds = pcsCase.getHasOtherAdditionalGrounds() == YesOrNo.YES;
            if (additionalGrounds) {
                addAll(chosen, grounds.getAdditionalMandatoryGrounds(), grounds.getAdditionalDiscretionaryGrounds());
                if (!CollectionUtils.isEmpty(grounds.getAdditionalOtherGround())) {
                    chosen.add(PrivateLandlordAssuredGround.OTHER);
                }
            }
            otherGroundDescription = grounds.getAdditionalOtherGroundDescription();
        } else {
            addAll(chosen, grounds.getNoArrearsMandatoryGrounds(), grounds.getNoArrearsDiscretionaryGrounds());
            if (!CollectionUtils.isEmpty(grounds.getNoArrearsOtherGround())) {
                chosen.add(PrivateLandlordAssuredGround.OTHER);
            }
            otherGroundDescription = grounds.getNoArrearsOtherGroundDescription();
        }

        PrivateLandlordAssuredGroundReasons reasons =
            Optional.ofNullable(pcsCase.privateLandlordClaim().getAssuredGroundReasons())
                .orElseGet(PrivateLandlordAssuredGroundReasons::new);
        return chosen.stream()
            .map(ground -> ClaimGroundEntity.builder()
                .category(ground.getCategory())
                .code(ground.name())
                .reason(ground.isRentArrears() ? null : reasons.reasonFor(ground))
                .description(ground == PrivateLandlordAssuredGround.OTHER ? otherGroundDescription : null)
                .isRentArrears(ground.isRentArrears())
                .build())
            .toList();
    }

    /**
     * Ground 1 is a rent arrears ground only when the claimant said they are owed rent, as on a citizen's claim.
     */
    public List<ClaimGroundEntity> regulatedGrounds(PCSCase pcsCase) {
        PrivateLandlordGroundsForPossession grounds = groundsOf(pcsCase);
        PrivateLandlordRegulatedGroundReasons reasons =
            Optional.ofNullable(pcsCase.privateLandlordClaim().getRegulatedGroundReasons())
                .orElseGet(PrivateLandlordRegulatedGroundReasons::new);
        boolean owedRent = grounds.getRegulatedOwedRent() == VerticalYesNo.YES;

        Set<PrivateLandlordRegulatedGround> chosen = EnumSet.noneOf(PrivateLandlordRegulatedGround.class);
        Stream.concat(
                valuesOf(grounds.getRegulatedMandatoryGrounds()).stream()
                    .map(PrivateLandlordRegulatedMandatoryGround::getGround),
                valuesOf(grounds.getRegulatedDiscretionaryGrounds()).stream()
                    .map(PrivateLandlordRegulatedDiscretionaryGround::getGround))
            .filter(Objects::nonNull)
            .forEach(chosen::add);

        List<ClaimGroundEntity> entities = new ArrayList<>();
        chosen.forEach(ground -> entities.add(
            ClaimGroundEntity.builder()
                .category(ground.getCategory())
                .code(ground.name())
                .reason(reasons.reasonFor(ground))
                .isRentArrears(owedRent && ground == PrivateLandlordRegulatedGround.REGULATED_GROUND_1)
                .build()));
        if (grounds.hasRegulatedOthers()) {
            entities.add(othersGround(grounds.getRegulatedOtherGroundDescription()));
        }
        return entities;
    }

    /**
     * The "Others" ground of a private landlord's regulated tenancy or Wales claim, kept apart from its own grounds
     * as a citizen's claim keeps it.
     */
    public static ClaimGroundEntity othersGround(String description) {
        return ClaimGroundEntity.builder()
            .category(PrivateLandlordAssuredGround.OTHER.getCategory())
            .code(PrivateLandlordAssuredGround.OTHER.name())
            .description(description)
            .isRentArrears(false)
            .build();
    }

    private static PrivateLandlordAssuredGround toGround(AssuredRentArrearsGround ground) {
        return switch (ground) {
            case SERIOUS_RENT_ARREARS_GROUND8 -> PrivateLandlordAssuredGround.GROUND_8;
            case RENT_ARREARS_GROUND10 -> PrivateLandlordAssuredGround.GROUND_10;
            case PERSISTENT_DELAY_GROUND11 -> PrivateLandlordAssuredGround.GROUND_11;
        };
    }

    private static void addAll(Set<PrivateLandlordAssuredGround> chosen,
                               Collection<? extends PrivateLandlordAssuredGroundOption> mandatory,
                               Collection<? extends PrivateLandlordAssuredGroundOption> discretionary) {
        Stream.concat(valuesOf(mandatory).stream(), valuesOf(discretionary).stream())
            .map(PrivateLandlordAssuredGroundOption::getGround)
            .forEach(chosen::add);
    }

    private static <T> Collection<T> valuesOf(Collection<T> values) {
        return values == null ? List.of() : values;
    }

    private static PrivateLandlordGroundsForPossession groundsOf(PCSCase pcsCase) {
        return Optional.ofNullable(pcsCase.privateLandlordClaim().getGroundsForPossession())
            .orElseGet(PrivateLandlordGroundsForPossession::new);
    }

}
