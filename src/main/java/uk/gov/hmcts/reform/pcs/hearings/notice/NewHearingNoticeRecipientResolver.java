package uk.gov.hmcts.reform.pcs.hearings.notice;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.entity.BaseCaseFlag;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.ClaimPartyContactDetailsEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.ClaimPartyOrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.OrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ContactPreferencesEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.view.CaseFlagsView;

import java.util.Collection;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static org.apache.commons.lang3.StringUtils.isBlank;

/**
 * Decides whether a party whose New Hearing Notice was built is also emailed it, and where the email goes. Who gets
 * a notice at all, including the without notice rules, is decided when the notice is built.
 *
 * <ul>
 *     <li>A party with an active "I need documents in an alternative format" flag gets no automatic email.</li>
 *     <li>A party is emailed when they have a legal representative, or when they (or their litigation friend)
 *     prefer contact by email. A claimant with no legal representative is emailed when they have an email
 *     address, as for every other email the claimant is sent.</li>
 *     <li>The email goes to the legal representative, else the litigation friend, else the party.</li>
 * </ul>
 */
@Slf4j
@Service
public class NewHearingNoticeRecipientResolver {

    static final String ACTIVE_STATUS = "Active";
    static final String ALTERNATIVE_FORMAT_PATH = "I need documents in an alternative format";
    static final Set<String> ALTERNATIVE_FORMAT_FLAG_CODES =
        Set.of("RA0010", "RA0011", "RA0012", "RA0013", "RA0014", "RA0015", "RA0016");

    public Optional<NewHearingNoticeRecipient> resolve(PcsCaseEntity pcsCase, UUID partyId) {
        ClaimEntity claim = pcsCase.getMainClaim();
        Optional<ClaimPartyEntity> claimParty = streamOf(claim.getClaimParties())
            .filter(candidate -> candidate.getRole() == PartyRole.CLAIMANT
                || candidate.getRole() == PartyRole.DEFENDANT)
            .filter(candidate -> candidate.getParty() != null && partyId.equals(candidate.getParty().getId()))
            .filter(candidate -> !candidate.getParty().isRemoved())
            .findFirst();
        if (claimParty.isEmpty()) {
            log.warn("New hearing notice email not sent to party {} on case {}: they are no longer a claimant or "
                         + "defendant on the case", partyId, pcsCase.getCaseReference());
            return Optional.empty();
        }
        PartyEntity party = claimParty.get().getParty();
        PartyRole role = claimParty.get().getRole();

        if (hasAlternativeFormatFlag(party)) {
            log.info("New hearing notice email not sent to party {} on case {}: they need documents in an "
                         + "alternative format", partyId, pcsCase.getCaseReference());
            return Optional.empty();
        }

        OrganisationEntity legalRep = activeLegalRep(party);
        PartyEntity litigationFriend = legalRep == null ? litigationFriendFor(claim, party) : null;
        if (!receivesEmail(party, role, legalRep, litigationFriend)) {
            log.info("New hearing notice email not sent to party {} on case {}: they are not contacted by email",
                     partyId, pcsCase.getCaseReference());
            return Optional.empty();
        }

        String email;
        if (legalRep != null) {
            email = legalRepEmail(legalRep, pcsCase);
        } else {
            email = Objects.requireNonNullElse(litigationFriend, party).getEmailAddress();
        }
        if (isBlank(email)) {
            log.warn("New hearing notice email not sent to party {} on case {}: no email address to send it to",
                     partyId, pcsCase.getCaseReference());
            return Optional.empty();
        }
        return Optional.of(new NewHearingNoticeRecipient(party, role, email));
    }

    private static boolean receivesEmail(PartyEntity party, PartyRole role, OrganisationEntity legalRep,
                                         PartyEntity litigationFriend) {
        if (legalRep != null) {
            return true;
        }
        if (litigationFriend != null) {
            return prefersEmail(litigationFriend) || prefersEmail(party);
        }
        return role == PartyRole.CLAIMANT ? !isBlank(party.getEmailAddress()) : prefersEmail(party);
    }

    private static boolean prefersEmail(PartyEntity party) {
        ContactPreferencesEntity preferences = party.getContactPreferences();
        return preferences != null
            && preferences.getContactByEmail() != null
            && preferences.getContactByEmail().toBoolean();
    }

    boolean hasAlternativeFormatFlag(PartyEntity party) {
        return streamOf(party.getDefendantFlags()).anyMatch(NewHearingNoticeRecipientResolver::isAlternativeFormat);
    }

    private static boolean isAlternativeFormat(BaseCaseFlag flag) {
        if (!ACTIVE_STATUS.equals(flag.getDefaultStatus()) || flag.getFlagRefData() == null) {
            return false;
        }
        if (ALTERNATIVE_FORMAT_FLAG_CODES.contains(flag.getFlagRefData().getFlagCode())) {
            return true;
        }
        // "Other" under "I need documents in an alternative format" has no flag code of its own.
        return CaseFlagsView.parsePaths(flag.getPaths()).stream()
            .map(ListValue::getValue)
            .anyMatch(ALTERNATIVE_FORMAT_PATH::equals);
    }

    private static OrganisationEntity activeLegalRep(PartyEntity party) {
        return streamOf(party.getClaimPartyOrganisationList())
            .filter(link -> YesOrNo.YES.equals(link.getActive()))
            .map(ClaimPartyOrganisationEntity::getOrganisation)
            .filter(Objects::nonNull)
            .findFirst()
            .orElse(null);
    }

    private static PartyEntity litigationFriendFor(ClaimEntity claim, PartyEntity party) {
        return streamOf(claim.getClaimParties())
            .filter(claimParty -> claimParty.getRole() == PartyRole.LITIGATION_FRIEND)
            .filter(claimParty -> claimParty.getActingForParty() != null
                && party.getId().equals(claimParty.getActingForParty().getId()))
            .map(ClaimPartyEntity::getParty)
            .filter(litigationFriend -> litigationFriend != null && !litigationFriend.isRemoved())
            .findFirst()
            .orElse(null);
    }

    private static String legalRepEmail(OrganisationEntity legalRep, PcsCaseEntity pcsCase) {
        return streamOf(legalRep.getClaimPartyContactDetails())
            .filter(details -> details.getPcsCase() != null
                && Objects.equals(details.getPcsCase().getId(), pcsCase.getId()))
            .map(ClaimPartyContactDetailsEntity::getEmailAddress)
            .filter(Objects::nonNull)
            .findFirst()
            .orElse(null);
    }

    private static <T> Stream<T> streamOf(Collection<T> values) {
        return values == null ? Stream.empty() : values.stream();
    }
}
