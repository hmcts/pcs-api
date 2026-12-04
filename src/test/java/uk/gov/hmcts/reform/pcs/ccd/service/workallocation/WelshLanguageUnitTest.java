package uk.gov.hmcts.reform.pcs.ccd.service.workallocation;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.DefendantResponseStatus;
import uk.gov.hmcts.reform.pcs.ccd.entity.BaseCaseFlag;
import uk.gov.hmcts.reform.pcs.ccd.entity.CaseFlagEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.CasePartyFlagEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.FlagRefDataEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.DefendantResponseEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseFlagService;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Whether a case needs Welsh")
class WelshLanguageUnitTest {

    private static final String WELSH_COMMUNICATIONS = "PF0026";

    private final WelshLanguageUnit underTest =
        new WelshLanguageUnit(new CaseFlagService(null, null, null, null, null), null, null);

    @Test
    @DisplayName("an English case with no flags does not")
    void englishCaseWithNoFlags() {
        assertThat(underTest.needsWelsh(englishCase(new PartyEntity()))).isFalse();
    }

    @Test
    @DisplayName("a case with an active Welsh communications case flag does")
    void caseFlag() {
        PcsCaseEntity pcsCase = englishCase(new PartyEntity());
        pcsCase.setCaseFlags(new ArrayList<>(List.of(flag(new CaseFlagEntity(), WELSH_COMMUNICATIONS, "Active"))));

        assertThat(underTest.needsWelsh(pcsCase)).isTrue();
    }

    @Test
    @DisplayName("a case where a party has an active Welsh communications flag does")
    void partyFlag() {
        PartyEntity party = new PartyEntity();
        party.setDefendantFlags(new ArrayList<>(List.of(
            flag(new CasePartyFlagEntity(), WELSH_COMMUNICATIONS, "Active"))));

        assertThat(underTest.needsWelsh(englishCase(party))).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Requested", "Inactive", "Not approved"})
    @DisplayName("a Welsh communications flag that is not active does not count")
    void inactiveFlag(String status) {
        PartyEntity party = new PartyEntity();
        party.setDefendantFlags(new ArrayList<>(List.of(
            flag(new CasePartyFlagEntity(), WELSH_COMMUNICATIONS, status))));

        assertThat(underTest.needsWelsh(englishCase(party))).isFalse();
    }

    @Test
    @DisplayName("another active flag does not count")
    void otherFlag() {
        PartyEntity party = new PartyEntity();
        party.setDefendantFlags(new ArrayList<>(List.of(flag(new CasePartyFlagEntity(), "RA0042", "Active"))));

        assertThat(underTest.needsWelsh(englishCase(party))).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = LanguageUsed.class, names = {"WELSH", "ENGLISH_AND_WELSH"})
    @DisplayName("a case whose claim was completed in Welsh does")
    void claimInWelsh(LanguageUsed language) {
        PcsCaseEntity pcsCase = englishCase(new PartyEntity());
        pcsCase.getClaims().getFirst().setLanguageUsed(language);

        assertThat(underTest.needsWelsh(pcsCase)).isTrue();
    }

    @Test
    @DisplayName("a case with a submitted response completed in Welsh does")
    void submittedResponseInWelsh() {
        PcsCaseEntity pcsCase = englishCase(new PartyEntity());
        pcsCase.setDefendantResponses(new ArrayList<>(List.of(response(DefendantResponseStatus.SUBMITTED))));

        assertThat(underTest.needsWelsh(pcsCase)).isTrue();
    }

    @Test
    @DisplayName("a response in Welsh not yet submitted does not count")
    void draftResponseInWelsh() {
        PcsCaseEntity pcsCase = englishCase(new PartyEntity());
        pcsCase.setDefendantResponses(new ArrayList<>(List.of(response(DefendantResponseStatus.CREATED))));

        assertThat(underTest.needsWelsh(pcsCase)).isFalse();
    }

    private static PcsCaseEntity englishCase(PartyEntity party) {
        ClaimEntity claim = new ClaimEntity();
        claim.setLanguageUsed(LanguageUsed.ENGLISH);
        PcsCaseEntity pcsCase = new PcsCaseEntity();
        pcsCase.setClaims(new ArrayList<>(List.of(claim)));
        pcsCase.setParties(Set.of(party));
        return pcsCase;
    }

    private static DefendantResponseEntity response(DefendantResponseStatus status) {
        DefendantResponseEntity response = new DefendantResponseEntity();
        response.setStatus(status);
        response.setLanguageUsed(LanguageUsed.WELSH);
        return response;
    }

    private static <T extends BaseCaseFlag> T flag(T flag, String code, String status) {
        flag.setFlagRefData(FlagRefDataEntity.builder().flagCode(code).build());
        flag.setDefaultStatus(status);
        return flag;
    }
}
