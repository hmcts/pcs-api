package uk.gov.hmcts.reform.pcs.hearings.notice;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.reform.pcs.hearings.notice.NewHearingNoticeTestData.caseWithClaim;
import static uk.gov.hmcts.reform.pcs.hearings.notice.NewHearingNoticeTestData.flag;
import static uk.gov.hmcts.reform.pcs.hearings.notice.NewHearingNoticeTestData.person;
import static uk.gov.hmcts.reform.pcs.hearings.notice.NewHearingNoticeTestData.representBy;

class NewHearingNoticeRecipientResolverTest {

    private final NewHearingNoticeRecipientResolver resolver = new NewHearingNoticeRecipientResolver();
    private PcsCaseEntity pcsCase;
    private ClaimEntity claim;

    @BeforeEach
    void setUp() {
        pcsCase = caseWithClaim();
        claim = pcsCase.getMainClaim();
    }

    @Test
    void shouldEmailADefendantWhoPrefersEmail() {
        PartyEntity defendant = addParty(person("Dan", "Defendant", "dan@example.com", true), PartyRole.DEFENDANT);

        assertThat(resolver.resolve(pcsCase, defendant.getId()))
            .contains(new NewHearingNoticeRecipient(defendant, PartyRole.DEFENDANT, "dan@example.com"));
    }

    @Test
    void shouldEmailAnUnrepresentedClaimantWhoHasAnEmailAddress() {
        PartyEntity claimant = addParty(person("Claire", "Claimant", "claire@example.com", false), PartyRole.CLAIMANT);

        assertThat(resolver.resolve(pcsCase, claimant.getId()).map(NewHearingNoticeRecipient::email))
            .contains("claire@example.com");
    }

    @ParameterizedTest
    @ValueSource(strings = {"RA0010", "RA0011", "RA0012", "RA0013", "RA0014", "RA0015", "RA0016"})
    void shouldNotEmailAPartyWhoNeedsDocumentsInAnAlternativeFormat(String flagCode) {
        PartyEntity defendant = addParty(person("Dan", "Defendant", "dan@example.com", true), PartyRole.DEFENDANT);
        flag(defendant, flagCode, "Active", null);

        assertThat(resolver.resolve(pcsCase, defendant.getId())).isEmpty();
    }

    @Test
    void shouldNotEmailAPartyWithAnOtherAlternativeFormatFlag() {
        PartyEntity defendant = addParty(person("Dan", "Defendant", "dan@example.com", true), PartyRole.DEFENDANT);
        flag(defendant, "OT0001", "Active",
             "RA0001:Reasonable adjustment_RA0009:I need documents in an alternative format");

        assertThat(resolver.resolve(pcsCase, defendant.getId())).isEmpty();
    }

    @Test
    void shouldEmailAPartyWhoseAlternativeFormatFlagIsNotActive() {
        PartyEntity defendant = addParty(person("Dan", "Defendant", "dan@example.com", true), PartyRole.DEFENDANT);
        flag(defendant, "RA0013", "Inactive", null);
        flag(defendant, "RA0013", "Requested", null);

        assertThat(resolver.resolve(pcsCase, defendant.getId())).isPresent();
    }

    @Test
    void shouldNotEmailAnUnrepresentedDefendantWhoDoesNotPreferEmail() {
        PartyEntity defendant = addParty(person("Dan", "Defendant", "dan@example.com", false), PartyRole.DEFENDANT);

        assertThat(resolver.resolve(pcsCase, defendant.getId())).isEmpty();
    }

    @Test
    void shouldEmailTheLegalRepresentativeOfARepresentedParty() {
        PartyEntity defendant = addParty(person("Dan", "Defendant", "dan@example.com", false), PartyRole.DEFENDANT);
        representBy(pcsCase, defendant, "Law Firm LLP", "lr@lawfirm.example", "REF-1");

        assertThat(resolver.resolve(pcsCase, defendant.getId()).map(NewHearingNoticeRecipient::email))
            .contains("lr@lawfirm.example");
    }

    @Test
    void shouldEmailTheLitigationFriendOfAPartyWhoHasOne() {
        PartyEntity defendant = addParty(person("Dan", "Defendant", "dan@example.com", false), PartyRole.DEFENDANT);
        claim.addParty(person("Fran", "Friend", "fran@example.com", true), PartyRole.LITIGATION_FRIEND, defendant);

        Optional<NewHearingNoticeRecipient> recipient = resolver.resolve(pcsCase, defendant.getId());

        assertThat(recipient).contains(new NewHearingNoticeRecipient(defendant, PartyRole.DEFENDANT,
                                                                     "fran@example.com"));
    }

    @Test
    void shouldNotEmailAPartyWithNoEmailAddressToSendTo() {
        PartyEntity defendant = addParty(person("Dan", "Defendant", null, true), PartyRole.DEFENDANT);
        representBy(pcsCase, defendant, "Law Firm LLP", null, null);

        assertThat(resolver.resolve(pcsCase, defendant.getId())).isEmpty();
    }

    @Test
    void shouldNotEmailAPartyRemovedSinceTheNoticeWasBuilt() {
        PartyEntity defendant = addParty(person("Dan", "Defendant", "dan@example.com", true), PartyRole.DEFENDANT);
        defendant.setRemoved(true);

        assertThat(resolver.resolve(pcsCase, defendant.getId())).isEmpty();
    }

    @Test
    void shouldNotEmailAPartyNotOnTheCase() {
        assertThat(resolver.resolve(pcsCase, UUID.randomUUID())).isEmpty();
    }

    private PartyEntity addParty(PartyEntity party, PartyRole role) {
        claim.addParty(party, role);
        return party;
    }
}
