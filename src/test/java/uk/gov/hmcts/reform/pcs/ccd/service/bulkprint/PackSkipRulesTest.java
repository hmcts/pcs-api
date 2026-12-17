package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppState;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.DefendantResponseStatus;
import uk.gov.hmcts.reform.pcs.ccd.entity.BaseCaseFlag;
import uk.gov.hmcts.reform.pcs.ccd.entity.CaseFlagEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.CasePartyFlagEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.FlagRefDataEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.HelpWithFeesEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.DefendantResponseEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseFlagService;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PackSkipRulesTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 29, 12, 0);
    private static final Clock UTC_CLOCK = Clock.fixed(NOW.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);

    @Mock
    private FeatureToggleService featureToggleService;

    private PackSkipRules underTest;

    @BeforeEach
    void setUp() {
        underTest = new PackSkipRules(
            featureToggleService, new CaseFlagService(null, null, null, null, null), UTC_CLOCK, Duration.ofHours(24));
    }

    @ParameterizedTest
    @EnumSource(value = LanguageUsed.class, names = {"WELSH", "ENGLISH_AND_WELSH"})
    @DisplayName("Skips the claim pack when the claim requires translation")
    void shouldSkipClaimPackWhenTranslationRequired(LanguageUsed languageUsed) {
        ClaimEntity claim = ClaimEntity.builder().languageUsed(languageUsed).genAppExpected(VerticalYesNo.NO).build();
        PcsCaseEntity pcsCase = caseWith(claim);

        assertThat(underTest.shouldSkipClaimPack(pcsCase, claim)).isTrue();
    }

    @Test
    @DisplayName("Skips the claim pack when a gen app is expected and no translation is required")
    void shouldSkipClaimPackWhenGenAppExpected() {
        ClaimEntity claim = ClaimEntity.builder()
            .languageUsed(LanguageUsed.ENGLISH)
            .genAppExpected(VerticalYesNo.YES)
            .build();
        PcsCaseEntity pcsCase = caseWith(claim);

        assertThat(underTest.shouldSkipClaimPack(pcsCase, claim)).isTrue();
    }

    @Test
    @DisplayName("Skips the claim pack when translation is required and a gen app is expected")
    void shouldSkipClaimPackWhenTranslationAndGenAppExpected() {
        ClaimEntity claim = ClaimEntity.builder()
            .languageUsed(LanguageUsed.WELSH)
            .genAppExpected(VerticalYesNo.YES)
            .build();
        PcsCaseEntity pcsCase = caseWith(claim);

        assertThat(underTest.shouldSkipClaimPack(pcsCase, claim)).isTrue();
    }

    @Test
    @DisplayName("Does not skip an English claim with no expected gen app")
    void shouldNotSkipEnglishClaimWithNoGenAppExpected() {
        ClaimEntity claim = ClaimEntity.builder()
            .languageUsed(LanguageUsed.ENGLISH)
            .genAppExpected(VerticalYesNo.NO)
            .build();
        PcsCaseEntity pcsCase = caseWith(claim);

        assertThat(underTest.shouldSkipClaimPack(pcsCase, claim)).isFalse();
    }

    @Test
    @DisplayName("Skips the claim pack when an Active PF0026 case flag is present")
    void shouldSkipClaimPackWhenActiveCaseFlag() {
        ClaimEntity claim = ClaimEntity.builder().languageUsed(LanguageUsed.ENGLISH).build();
        PcsCaseEntity pcsCase = caseWith(claim);
        pcsCase.setCaseFlags(List.of(welshCaseFlag("Active")));

        assertThat(underTest.shouldSkipClaimPack(pcsCase, claim)).isTrue();
    }

    @Test
    @DisplayName("Skips a Wales claim pack when an Active PF0026 case flag is present")
    void shouldSkipAWalesClaimPackWithAnActiveCaseFlag() {
        ClaimEntity claim = ClaimEntity.builder().languageUsed(LanguageUsed.ENGLISH).build();
        PcsCaseEntity pcsCase = caseWith(claim);
        pcsCase.setLegislativeCountry(LegislativeCountry.WALES);
        pcsCase.setCaseFlags(List.of(welshCaseFlag("Active")));

        assertThat(underTest.shouldSkipClaimPack(pcsCase, claim)).isTrue();
    }

    @Test
    @DisplayName("Skips a Wales claim pack when a gen app is expected")
    void shouldSkipAWalesClaimPackWhenAGenAppIsExpected() {
        ClaimEntity claim = ClaimEntity.builder()
            .languageUsed(LanguageUsed.ENGLISH)
            .genAppExpected(VerticalYesNo.YES)
            .build();
        PcsCaseEntity pcsCase = caseWith(claim);
        pcsCase.setLegislativeCountry(LegislativeCountry.WALES);

        assertThat(underTest.shouldSkipClaimPack(pcsCase, claim)).isTrue();
    }

    @Test
    @DisplayName("Does not skip a Wales claim in English with no flag and no expected gen app")
    void shouldNotSkipAWalesEnglishClaimWithNoFlagOrGenApp() {
        ClaimEntity claim = ClaimEntity.builder()
            .languageUsed(LanguageUsed.ENGLISH)
            .genAppExpected(VerticalYesNo.NO)
            .build();
        PcsCaseEntity pcsCase = caseWith(claim);
        pcsCase.setLegislativeCountry(LegislativeCountry.WALES);

        assertThat(underTest.shouldSkipClaimPack(pcsCase, claim)).isFalse();
    }

    @Test
    @DisplayName("Skips the claim pack when an Active PF0026 party flag is present")
    void shouldSkipClaimPackWhenActivePartyFlag() {
        PartyEntity claimant = partyWithFlag(welshPartyFlag("Active"));
        ClaimEntity claim = ClaimEntity.builder()
            .languageUsed(LanguageUsed.ENGLISH)
            .claimParties(List.of(claimParty(claimant, PartyRole.CLAIMANT)))
            .build();
        PcsCaseEntity pcsCase = caseWith(claim);

        assertThat(underTest.shouldSkipClaimPack(pcsCase, claim)).isTrue();
    }

    @Test
    @DisplayName("Does not skip the claim pack for an inactive or missing PF0026 flag")
    void shouldNotSkipClaimPackWhenFlagInactiveOrMissing() {
        PartyEntity claimant = partyWithFlag(welshPartyFlag("Inactive"));
        ClaimEntity claim = ClaimEntity.builder()
            .languageUsed(LanguageUsed.ENGLISH)
            .claimParties(List.of(claimParty(claimant, PartyRole.CLAIMANT)))
            .build();
        PcsCaseEntity pcsCase = caseWith(claim);
        pcsCase.setCaseFlags(List.of(welshCaseFlag("Inactive")));

        assertThat(underTest.shouldSkipClaimPack(pcsCase, claim)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = LanguageUsed.class, names = {"WELSH", "ENGLISH_AND_WELSH"})
    @DisplayName("Skips the defence pack when a submitted defence requires translation")
    void shouldSkipDefencePackWhenSubmittedDefenceNeedsTranslation(LanguageUsed languageUsed) {
        PcsCaseEntity pcsCase = PcsCaseEntity.builder()
            .id(UUID.randomUUID())
            .claims(List.of(ClaimEntity.builder().build()))
            .defendantResponses(List.of(submittedDefence(languageUsed)))
            .build();

        assertThat(underTest.shouldSkipDefencePack(pcsCase)).isTrue();
    }

    @Test
    @DisplayName("Skips the defence pack when an issued counterclaim requires translation")
    void shouldSkipDefencePackWhenIssuedCounterClaimNeedsTranslation() {
        PcsCaseEntity pcsCase = PcsCaseEntity.builder()
            .id(UUID.randomUUID())
            .claims(List.of(ClaimEntity.builder().build()))
            .defendantResponses(List.of(submittedDefence(LanguageUsed.WELSH)))
            .counterClaims(List.of(issuedCounterClaim(LanguageUsed.WELSH, null)))
            .build();

        assertThat(underTest.shouldSkipDefencePack(pcsCase)).isTrue();
    }

    @Test
    @DisplayName("Does not skip the defence pack when an issued counterclaim has only an HWF reference "
        + "and no translation (HDPI-9007: HWF alone does not hold the defence pack for RTAC Pro)")
    void shouldNotSkipDefencePackWhenIssuedCounterClaimHasOnlyHwf() {
        PcsCaseEntity pcsCase = PcsCaseEntity.builder()
            .id(UUID.randomUUID())
            .claims(List.of(ClaimEntity.builder().build()))
            .defendantResponses(List.of(submittedDefence(LanguageUsed.ENGLISH)))
            .counterClaims(List.of(issuedCounterClaim(LanguageUsed.ENGLISH, "HWF-123")))
            .build();

        assertThat(underTest.shouldSkipDefencePack(pcsCase)).isFalse();
    }

    @Test
    @DisplayName("Skips the defence pack when translation is required, even when an issued counterclaim has HWF")
    void shouldSkipDefencePackWhenTranslationAndHwf() {
        PcsCaseEntity pcsCase = PcsCaseEntity.builder()
            .id(UUID.randomUUID())
            .claims(List.of(ClaimEntity.builder().build()))
            .defendantResponses(List.of(submittedDefence(LanguageUsed.WELSH)))
            .counterClaims(List.of(issuedCounterClaim(LanguageUsed.WELSH, "HWF-123")))
            .build();

        assertThat(underTest.shouldSkipDefencePack(pcsCase)).isTrue();
    }

    @Test
    @DisplayName("Does not skip an English submitted defence with no issued-counterclaim HWF")
    void shouldNotSkipEnglishDefenceWithoutHwf() {
        PcsCaseEntity pcsCase = PcsCaseEntity.builder()
            .id(UUID.randomUUID())
            .claims(List.of(ClaimEntity.builder().build()))
            .defendantResponses(List.of(submittedDefence(LanguageUsed.ENGLISH)))
            .counterClaims(List.of(issuedCounterClaim(LanguageUsed.ENGLISH, null)))
            .build();

        assertThat(underTest.shouldSkipDefencePack(pcsCase)).isFalse();
    }

    @Test
    @DisplayName("Does not skip a draft defence that would need translation once submitted")
    void shouldNotSkipCreatedDefenceNeedingTranslation() {
        DefendantResponseEntity draft = DefendantResponseEntity.builder()
            .status(DefendantResponseStatus.CREATED)
            .languageUsed(LanguageUsed.WELSH)
            .build();
        PcsCaseEntity pcsCase = PcsCaseEntity.builder()
            .id(UUID.randomUUID())
            .claims(List.of(ClaimEntity.builder().build()))
            .defendantResponses(List.of(draft))
            .build();

        assertThat(underTest.shouldSkipDefencePack(pcsCase)).isFalse();
    }

    @Test
    @DisplayName("Does not skip the defence pack when a pending-review counterclaim has only an HWF reference")
    void shouldNotSkipDefencePackWhenPendingReviewCounterClaimHasOnlyHwf() {
        CounterClaimEntity pendingReview = CounterClaimEntity.builder()
            .status(CounterClaimState.PENDING_REVIEW)
            .languageUsed(LanguageUsed.ENGLISH)
            .hwfReferenceNumber("HWF-123")
            .build();
        PcsCaseEntity pcsCase = PcsCaseEntity.builder()
            .id(UUID.randomUUID())
            .claims(List.of(ClaimEntity.builder().build()))
            .defendantResponses(List.of(submittedDefence(LanguageUsed.ENGLISH)))
            .counterClaims(List.of(pendingReview))
            .build();

        assertThat(underTest.shouldSkipDefencePack(pcsCase)).isFalse();
    }

    @Test
    @DisplayName("Does not skip the defence pack when a counterclaim awaiting its HWF decision has only HWF")
    void shouldNotSkipPendingCounterClaimWithOnlyHwf() {
        CounterClaimEntity pending = CounterClaimEntity.builder()
            .status(CounterClaimState.PENDING_COUNTER_CLAIM_ISSUED)
            .languageUsed(LanguageUsed.ENGLISH)
            .hwfReferenceNumber("HWF-123")
            .build();
        PcsCaseEntity pcsCase = PcsCaseEntity.builder()
            .id(UUID.randomUUID())
            .claims(List.of(ClaimEntity.builder().build()))
            .defendantResponses(List.of(submittedDefence(LanguageUsed.ENGLISH)))
            .counterClaims(List.of(pending))
            .build();

        assertThat(underTest.shouldSkipDefencePack(pcsCase)).isFalse();
    }

    @Test
    @DisplayName("Skips the defence pack when a counterclaim awaiting its HWF decision needs translation")
    void shouldSkipPendingCounterClaimNeedingTranslation() {
        CounterClaimEntity pending = CounterClaimEntity.builder()
            .status(CounterClaimState.PENDING_COUNTER_CLAIM_ISSUED)
            .languageUsed(LanguageUsed.WELSH)
            .build();
        PcsCaseEntity pcsCase = PcsCaseEntity.builder()
            .id(UUID.randomUUID())
            .claims(List.of(ClaimEntity.builder().build()))
            .defendantResponses(List.of(submittedDefence(LanguageUsed.ENGLISH)))
            .counterClaims(List.of(pending))
            .build();

        assertThat(underTest.shouldSkipDefencePack(pcsCase)).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = LanguageUsed.class, names = {"WELSH", "ENGLISH_AND_WELSH"})
    @DisplayName("Skips a gen-app pack when the application requires translation and has no HWF")
    void shouldSkipGenAppPackWhenTranslationRequired(LanguageUsed languageUsed) {
        PcsCaseEntity pcsCase = PcsCaseEntity.builder().id(UUID.randomUUID()).build();
        GenAppEntity genApp = GenAppEntity.builder().languageUsed(languageUsed).build();

        assertThat(underTest.shouldSkipGenAppPack(pcsCase, genApp)).isTrue();
    }

    @Test
    @DisplayName("Skips a gen-app pack when translation is required even if HWF is provided")
    void shouldSkipGenAppPackWhenTranslationAndHwf() {
        PcsCaseEntity pcsCase = PcsCaseEntity.builder().id(UUID.randomUUID()).build();
        GenAppEntity genApp = GenAppEntity.builder()
            .languageUsed(LanguageUsed.WELSH)
            .helpWithFeesEntity(HelpWithFeesEntity.builder().hwfReference("HWF-123").build())
            .build();

        assertThat(underTest.shouldSkipGenAppPack(pcsCase, genApp)).isTrue();
    }

    @Test
    @DisplayName("Does not skip an English gen app that has HWF")
    void shouldNotSkipEnglishGenAppWithHwf() {
        PcsCaseEntity pcsCase = PcsCaseEntity.builder().id(UUID.randomUUID()).build();
        GenAppEntity genApp = GenAppEntity.builder()
            .languageUsed(LanguageUsed.ENGLISH)
            .helpWithFeesEntity(HelpWithFeesEntity.builder().hwfReference("HWF-123").build())
            .build();

        assertThat(underTest.shouldSkipGenAppPack(pcsCase, genApp)).isFalse();
    }

    @Test
    @DisplayName("Skips a gen-app pack when an Active PF0026 flag is present")
    void shouldSkipGenAppPackWhenActiveTranslationFlag() {
        PcsCaseEntity pcsCase = PcsCaseEntity.builder()
            .id(UUID.randomUUID())
            .caseFlags(List.of(welshCaseFlag("Active")))
            .build();
        GenAppEntity genApp = GenAppEntity.builder().languageUsed(LanguageUsed.ENGLISH).build();

        assertThat(underTest.shouldSkipGenAppPack(pcsCase, genApp)).isTrue();
    }

    @Test
    @DisplayName("Skips the claim pack when a gen app is expected and the claim was issued under 24 hours ago")
    void shouldSkipClaimPackWhenGenAppExpectedWithinHoldPeriod() {
        enableRelease14();
        ClaimEntity claim = englishClaimExpectingGenApp(NOW.minusHours(23));
        PcsCaseEntity pcsCase = caseWith(claim);

        assertThat(underTest.shouldSkipClaimPack(pcsCase, claim)).isTrue();
    }

    @Test
    @DisplayName("Releases the claim pack when a gen app is expected and 24 hours have passed since issue")
    void shouldNotSkipClaimPackWhenGenAppHoldPeriodExpired() {
        enableRelease14();
        ClaimEntity claim = englishClaimExpectingGenApp(NOW.minusHours(24));
        claim.setClaimParties(List.of(claimParty(PartyEntity.builder().id(UUID.randomUUID()).build(),
            PartyRole.CLAIMANT)));
        PcsCaseEntity pcsCase = caseWith(claim);

        assertThat(underTest.shouldSkipClaimPack(pcsCase, claim)).isFalse();
    }

    @Test
    @DisplayName("Still skips the claim pack for translation after the gen app hold period has expired")
    void shouldSkipClaimPackWhenTranslationRequiredAfterGenAppHoldPeriodExpired() {
        ClaimEntity claim = ClaimEntity.builder()
            .languageUsed(LanguageUsed.WELSH)
            .genAppExpected(VerticalYesNo.YES)
            .claimIssuedDate(NOW.minusHours(25))
            .build();
        PcsCaseEntity pcsCase = caseWith(claim);

        assertThat(underTest.shouldSkipClaimPack(pcsCase, claim)).isTrue();
    }

    @Test
    @DisplayName("Keeps holding the claim pack after 24 hours when release 1.4 is off")
    void shouldSkipClaimPackAfterGenAppHoldPeriodWhenRelease14Off() {
        ClaimEntity claim = englishClaimExpectingGenApp(NOW.minusHours(24));
        PcsCaseEntity pcsCase = caseWith(claim);

        assertThat(underTest.shouldSkipClaimPack(pcsCase, claim)).isTrue();
    }

    @Test
    @DisplayName("Keeps holding the claim pack after 24 hours when the claimant has an issued gen app")
    void shouldSkipClaimPackAfterGenAppHoldPeriodWhenClaimantGenAppIssued() {
        enableRelease14();
        ClaimEntity claim = englishClaimExpectingGenApp(NOW.minusHours(24));
        PcsCaseEntity pcsCase =
            caseWithGenApp(claim, PartyRole.CLAIMANT, GenAppState.GEN_APP_ISSUED, NOW.minusHours(1));

        assertThat(underTest.shouldSkipClaimPack(pcsCase, claim)).isTrue();
    }

    @Test
    @DisplayName("Releases the claim pack after 24 hours when the claimant gen app is not yet issued")
    void shouldNotSkipClaimPackAfterGenAppHoldPeriodWhenClaimantGenAppPending() {
        enableRelease14();
        ClaimEntity claim = englishClaimExpectingGenApp(NOW.minusHours(24));
        PcsCaseEntity pcsCase =
            caseWithGenApp(claim, PartyRole.CLAIMANT, GenAppState.PENDING_GEN_APP_ISSUED, NOW.minusHours(1));

        assertThat(underTest.shouldSkipClaimPack(pcsCase, claim)).isFalse();
    }

    @Test
    @DisplayName("Releases the claim pack when the claimant gen app was submitted after the 24 hour hold ended")
    void shouldNotSkipClaimPackWhenClaimantGenAppSubmittedAfterHoldPeriod() {
        enableRelease14();
        ClaimEntity claim = englishClaimExpectingGenApp(NOW.minusHours(25));
        PcsCaseEntity pcsCase =
            caseWithGenApp(claim, PartyRole.CLAIMANT, GenAppState.GEN_APP_ISSUED, NOW.minusMinutes(30));

        assertThat(underTest.shouldSkipClaimPack(pcsCase, claim)).isFalse();
    }

    @Test
    @DisplayName("Releases the claim pack after 24 hours when only other claimants or defendants have issued gen apps")
    void shouldNotSkipClaimPackAfterGenAppHoldPeriodWhenOnlyOtherPartiesHaveIssuedGenApps() {
        enableRelease14();
        PartyEntity claimCreator = PartyEntity.builder().id(UUID.randomUUID()).build();
        PartyEntity secondClaimant = PartyEntity.builder().id(UUID.randomUUID()).build();
        PartyEntity defendant = PartyEntity.builder().id(UUID.randomUUID()).build();
        ClaimEntity claim = englishClaimExpectingGenApp(NOW.minusHours(24));
        claim.setClaimParties(List.of(
            claimParty(claimCreator, PartyRole.CLAIMANT),
            ClaimPartyEntity.builder().party(secondClaimant).role(PartyRole.CLAIMANT).rank(2).build(),
            claimParty(defendant, PartyRole.DEFENDANT)));
        PcsCaseEntity pcsCase = PcsCaseEntity.builder()
            .id(UUID.randomUUID())
            .claims(List.of(claim))
            .genApps(Set.of(
                GenAppEntity.builder().party(secondClaimant).state(GenAppState.GEN_APP_ISSUED).build(),
                GenAppEntity.builder().party(defendant).state(GenAppState.GEN_APP_ISSUED).build()))
            .build();

        assertThat(underTest.shouldSkipClaimPack(pcsCase, claim)).isFalse();
    }

    @Test
    @DisplayName("Throws IllegalStateException when checking the gen app hold for a claim with no claimants")
    void shouldThrowExceptionWhenClaimHasNoClaimants() {
        enableRelease14();
        ClaimEntity claim = englishClaimExpectingGenApp(NOW.minusHours(24));
        PcsCaseEntity pcsCase = caseWith(claim);

        assertThatThrownBy(() -> underTest.shouldSkipClaimPack(pcsCase, claim))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageStartingWith("No claimants found for claim");
    }

    @ParameterizedTest
    @ValueSource(strings = {"RA0010", "RA0011", "RA0012", "RA0013", "RA0014", "RA0015", "RA0016"})
    void shouldSkipTheHmcHearingNoticePackForAPartyNeedingAnAlternativeFormat(String flagCode) {
        PartyEntity party = partyWithFlag(partyFlag("Active", flagCode, null));

        assertThat(underTest.shouldSkipHmcHearingNoticePack(caseWith(ClaimEntity.builder().build()), party))
            .isTrue();
    }

    @Test
    void shouldSkipTheHmcHearingNoticePackForAnOtherAlternativeFormatWithNoCodeOfItsOwn() {
        PartyEntity party = partyWithFlag(partyFlag("Active", "OT0001",
            "1:Reasonable adjustment_2:I need documents in an alternative format"));

        assertThat(underTest.shouldSkipHmcHearingNoticePack(caseWith(ClaimEntity.builder().build()), party))
            .isTrue();
    }

    @Test
    void shouldNotSkipTheHmcHearingNoticePackForAnAlternativeFormatFlagThatIsNotActive() {
        PartyEntity requested = partyWithFlag(partyFlag("Requested", "RA0010", null));
        PartyEntity inactive = partyWithFlag(partyFlag("Inactive", "RA0010", null));
        PcsCaseEntity pcsCase = caseWith(ClaimEntity.builder().build());

        assertThat(underTest.shouldSkipHmcHearingNoticePack(pcsCase, requested)).isFalse();
        assertThat(underTest.shouldSkipHmcHearingNoticePack(pcsCase, inactive)).isFalse();
    }

    @Test
    void shouldNotSkipTheHmcHearingNoticePackForOtherFlagsOrNoFlags() {
        PartyEntity otherAdjustment = partyWithFlag(partyFlag("Active", "RA0042",
            "1:Reasonable adjustment_2:I need help communicating and understanding"));
        PartyEntity welsh = partyWithFlag(welshPartyFlag("Active"));
        PartyEntity noRefData = partyWithFlag(partyFlag("Active", null, null));
        PartyEntity noFlags = PartyEntity.builder().id(UUID.randomUUID()).build();
        PcsCaseEntity pcsCase = caseWith(ClaimEntity.builder().build());

        assertThat(underTest.shouldSkipHmcHearingNoticePack(pcsCase, otherAdjustment)).isFalse();
        assertThat(underTest.shouldSkipHmcHearingNoticePack(pcsCase, welsh)).isFalse();
        assertThat(underTest.shouldSkipHmcHearingNoticePack(pcsCase, noRefData)).isFalse();
        assertThat(underTest.shouldSkipHmcHearingNoticePack(pcsCase, noFlags)).isFalse();
    }

    private CasePartyFlagEntity partyFlag(String status, String flagCode, String paths) {
        CasePartyFlagEntity flag = new CasePartyFlagEntity();
        flag.setDefaultStatus(status);
        flag.setPaths(paths);
        if (flagCode != null) {
            flag.setFlagRefData(FlagRefDataEntity.builder().flagCode(flagCode).build());
        }
        return flag;
    }

    private void enableRelease14() {
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)).thenReturn(true);
    }

    private PcsCaseEntity caseWith(ClaimEntity claim) {
        return PcsCaseEntity.builder().id(UUID.randomUUID()).claims(List.of(claim)).build();
    }

    private PcsCaseEntity welshCaseWithExpectedGenAppAndHwf() {
        ClaimEntity claim = ClaimEntity.builder()
            .languageUsed(LanguageUsed.WELSH)
            .genAppExpected(VerticalYesNo.YES)
            .build();
        return PcsCaseEntity.builder()
            .id(UUID.randomUUID())
            .claims(List.of(claim))
            .caseFlags(List.of(welshCaseFlag("Active")))
            .defendantResponses(List.of(submittedDefence(LanguageUsed.WELSH)))
            .counterClaims(List.of(issuedCounterClaim(LanguageUsed.WELSH, "HWF-123")))
            .build();
    }

    private GenAppEntity welshGenApp() {
        return GenAppEntity.builder().languageUsed(LanguageUsed.WELSH).build();
    }

    private DefendantResponseEntity submittedDefence(LanguageUsed languageUsed) {
        return DefendantResponseEntity.builder()
            .status(DefendantResponseStatus.SUBMITTED)
            .languageUsed(languageUsed)
            .build();
    }

    private CounterClaimEntity issuedCounterClaim(LanguageUsed languageUsed, String hwfReferenceNumber) {
        return CounterClaimEntity.builder()
            .status(CounterClaimState.COUNTER_CLAIM_ISSUED)
            .languageUsed(languageUsed)
            .hwfReferenceNumber(hwfReferenceNumber)
            .build();
    }

    private PartyEntity partyWithFlag(CasePartyFlagEntity flag) {
        PartyEntity party = PartyEntity.builder().id(UUID.randomUUID()).build();
        party.getDefendantFlags().add(flag);
        return party;
    }

    private ClaimPartyEntity claimParty(PartyEntity party, PartyRole role) {
        return ClaimPartyEntity.builder().party(party).role(role).rank(1).build();
    }

    private CaseFlagEntity welshCaseFlag(String status) {
        CaseFlagEntity flag = new CaseFlagEntity();
        applyWelshFlag(flag, status);
        return flag;
    }

    private CasePartyFlagEntity welshPartyFlag(String status) {
        CasePartyFlagEntity flag = new CasePartyFlagEntity();
        applyWelshFlag(flag, status);
        return flag;
    }

    private void applyWelshFlag(BaseCaseFlag flag, String status) {
        flag.setDefaultStatus(status);
        flag.setFlagRefData(FlagRefDataEntity.builder()
            .flagCode("PF0026")
            .build());
    }

    private PcsCaseEntity caseWithGenApp(ClaimEntity claim, PartyRole applicantRole, GenAppState state,
                                         LocalDateTime submittedDate) {
        PartyEntity applicant = PartyEntity.builder().id(UUID.randomUUID()).build();
        claim.setClaimParties(List.of(claimParty(applicant, applicantRole)));
        GenAppEntity genApp = GenAppEntity.builder()
            .party(applicant)
            .state(state)
            .applicationSubmittedDate(submittedDate)
            .build();
        return PcsCaseEntity.builder()
            .id(UUID.randomUUID())
            .claims(List.of(claim))
            .genApps(Set.of(genApp))
            .build();
    }

    private ClaimEntity englishClaimExpectingGenApp(LocalDateTime claimIssuedDate) {
        return ClaimEntity.builder()
            .languageUsed(LanguageUsed.ENGLISH)
            .genAppExpected(VerticalYesNo.YES)
            .claimIssuedDate(claimIssuedDate)
            .build();
    }
}
