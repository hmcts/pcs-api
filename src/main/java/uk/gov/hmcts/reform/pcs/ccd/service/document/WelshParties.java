package uk.gov.hmcts.reform.pcs.ccd.service.document;

import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseFlagService;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/** Who on a case has asked for communications in Welsh, which their documents are then translated into. */
public final class WelshParties {

    private WelshParties() {
    }

    /** Whether the case, or a party on it other than the one given, has asked for Welsh. */
    public static boolean othersWantWelsh(PcsCaseEntity pcsCase, PartyEntity party) {
        return streamOf(pcsCase.getCaseFlags()).anyMatch(CaseFlagService::isActiveWelshCommunications)
            || of(pcsCase).stream().anyMatch(other -> party == null || !other.getId().equals(party.getId()));
    }

    /** The parties on the case who have asked for Welsh. */
    public static List<PartyEntity> of(PcsCaseEntity pcsCase) {
        Stream<PartyEntity> claimParties = streamOf(pcsCase.getClaims())
            .map(ClaimEntity::getClaimParties)
            .flatMap(WelshParties::streamOf)
            .map(ClaimPartyEntity::getParty);
        return Stream.concat(streamOf(pcsCase.getParties()), claimParties)
            .filter(Objects::nonNull)
            .distinct()
            .filter(party -> streamOf(party.getDefendantFlags())
                .anyMatch(CaseFlagService::isActiveWelshCommunications))
            .toList();
    }

    private static <T> Stream<T> streamOf(Collection<T> items) {
        return items == null ? Stream.empty() : items.stream();
    }
}
