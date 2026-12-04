package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ClaimActivityStatus;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ClaimActivityType;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.PackDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.PackDocumentRef;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.DefendantResponseStatus;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthCompletedBy;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimActivityLogEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.ClaimPartyOrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.StatementOfTruthEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ContactPreferencesEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.DefendantResponseEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimActivityLogRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseFlagService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DefencePackSelectorTest {

    private static final UUID CASE_ID = UUID.randomUUID();
    private static final long CASE_REF = 1234567890123456L;

    @Mock
    private ClaimActivityLogRepository claimActivityLogRepository;

    @Mock
    private FeatureToggleService featureToggleService;

    @Spy
    private SentPackDocuments sentPackDocuments = new SentPackDocuments(new ObjectMapper());

    private DefencePackSelector underTest;

    @BeforeEach
    void setUp() {
        lenient().when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)).thenReturn(false);
        lenient().when(featureToggleService.isEnabled(FeatureFlag.BULK_PRINT_2)).thenReturn(false);
        underTest = new DefencePackSelector(
            claimActivityLogRepository,
            sentPackDocuments,
            featureToggleService,
            new PackSkipRules(featureToggleService, new CaseFlagService(null, null, null, null, null),
                Clock.fixed(Instant.parse("2026-10-29T12:00:00Z"), ZoneOffset.UTC), Duration.ofHours(24)));
    }

    private final PartyEntity claimant = party();
    private final PartyEntity defendant = party();
    private final PartyEntity coDefendant = party();
    private final DocumentEntity defenceForm = defenceForm(defendant);
    private final DocumentEntity counterClaim = counterClaim(defendant);

    @Test
    @DisplayName("Returns nothing when there is no defence form")
    void shouldReturnNothingWhenNoDefenceForm() {
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(List.of());

        assertThat(underTest.findDefencePackCandidates(caseWith(List.of(), claimant, defendant))).isEmpty();
    }

    @Test
    @DisplayName("When the rollout flag is off, sends the counterclaim to all parties even without a defence form")
    void shouldSendCounterClaimToAllPartiesWhenRolloutFlagOff() {
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(false);
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(List.of());

        List<DefencePackCandidate> result =
            underTest.findDefencePackCandidates(caseWith(List.of(counterClaim), claimant, defendant));

        assertThat(result).hasSize(2);
        assertThat(candidateFor(result, claimant).documents()).containsExactly(counterClaim);
        assertThat(candidateFor(result, defendant).documents()).containsExactly(counterClaim);
    }

    @Test
    @DisplayName("When the rollout flag is off, serves the defence form on every party, including a co-defendant")
    void shouldServeDefenceOnAllPartiesWhenRolloutFlagOff() {
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(List.of());
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(false);

        List<DefencePackCandidate> result = underTest.findDefencePackCandidates(
            caseWith(List.of(defenceForm), claimant, defendant, coDefendant));

        assertThat(result).hasSize(3);
        assertThat(candidateFor(result, defendant).role()).isEqualTo(PartyRole.DEFENDANT);
        assertThat(candidateFor(result, defendant).documents()).containsExactly(defenceForm);
        assertThat(candidateFor(result, claimant).role()).isEqualTo(PartyRole.CLAIMANT);
        assertThat(candidateFor(result, claimant).documents()).containsExactly(defenceForm);
        assertThat(candidateFor(result, coDefendant).documents()).containsExactly(defenceForm);
    }

    @Test
    @DisplayName("Excludes removed parties from defence pack recipients")
    void shouldExcludeRemovedPartiesFromDefencePackRecipients() {
        coDefendant.setRemoved(true);
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(List.of());
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(false);

        List<DefencePackCandidate> result = underTest.findDefencePackCandidates(
            caseWith(List.of(defenceForm), claimant, defendant, coDefendant));

        assertThat(result).extracting(candidate -> candidate.recipient().getId())
            .containsExactly(claimant.getId(), defendant.getId());
    }

    @Test
    @DisplayName("When the rollout flag is off, bundles defence and counter-claim for defendant and claimant")
    void shouldBundleDefenceAndCounterClaimForAllPartiesWhenRolloutFlagOff() {
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(false);
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(List.of());

        List<DefencePackCandidate> result = underTest.findDefencePackCandidates(
            caseWith(List.of(defenceForm, counterClaim), claimant, defendant));

        assertThat(result).hasSize(2);
        assertThat(candidateFor(result, defendant).documents()).containsExactly(defenceForm, counterClaim);
        assertThat(candidateFor(result, claimant).documents()).containsExactly(defenceForm, counterClaim);
    }

    @Test
    @DisplayName("When the rollout flag is off, serves defence and counter-claim on every party")
    void shouldServeDefenceAndCounterClaimOnAllPartiesWhenRolloutFlagOff() {
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(false);
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(List.of());

        List<DefencePackCandidate> result = underTest.findDefencePackCandidates(
            caseWith(List.of(defenceForm, counterClaim), claimant, defendant, coDefendant));

        assertThat(result).hasSize(3);
        assertThat(candidateFor(result, defendant).documents()).containsExactly(defenceForm, counterClaim);
        assertThat(candidateFor(result, claimant).documents()).containsExactly(defenceForm, counterClaim);
        assertThat(candidateFor(result, coDefendant).documents()).containsExactly(defenceForm, counterClaim);
        assertThat(candidateFor(result, coDefendant).role()).isEqualTo(PartyRole.DEFENDANT);
    }

    @Test
    @DisplayName("Sends a defence-only pack only to postal defendants and never to the claimant")
    void shouldSendDefenceOnlyToPostalDefendants() {
        PartyEntity postalClaimant = partyWithPostPreference(VerticalYesNo.YES);
        PartyEntity postalDefendant = partyWithPostPreference(VerticalYesNo.YES);
        PartyEntity nonPostalDefendant = partyWithPostPreference(VerticalYesNo.NO);
        DocumentEntity postalDefence = defenceForm(postalDefendant);
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(true);
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(List.of());

        List<DefencePackCandidate> result = underTest.findDefencePackCandidates(
            caseWith(List.of(postalDefence), postalClaimant, postalDefendant, nonPostalDefendant));

        assertThat(result).singleElement().satisfies(candidate -> {
            assertThat(candidate.recipient()).isEqualTo(postalDefendant);
            assertThat(candidate.role()).isEqualTo(PartyRole.DEFENDANT);
            assertThat(candidate.documents()).containsExactly(postalDefence);
        });
    }

    @Test
    @DisplayName("Defaults to post when preferences are missing or contactByPost is null; excludes explicit No")
    void shouldDefaultToPostUnlessExplicitlyOptedOut() {
        PartyEntity postalDefendant = partyWithPostPreference(VerticalYesNo.YES);
        PartyEntity nonPostalDefendant = partyWithPostPreference(VerticalYesNo.NO);
        PartyEntity missingPreferencesDefendant = party();
        PartyEntity nullPostPreferenceDefendant = partyWithPostPreference(null);
        DocumentEntity postalDefence = defenceForm(postalDefendant);
        DocumentEntity missingPreferencesDefence = defenceForm(missingPreferencesDefendant);
        DocumentEntity nullPostPreferenceDefence = defenceForm(nullPostPreferenceDefendant);
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(true);
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(List.of());

        List<DefencePackCandidate> result = underTest.findDefencePackCandidates(
            caseWith(
                List.of(postalDefence, missingPreferencesDefence, nullPostPreferenceDefence),
                claimant,
                postalDefendant,
                nonPostalDefendant,
                missingPreferencesDefendant,
                nullPostPreferenceDefendant));

        assertThat(result).extracting(candidate -> candidate.recipient().getId())
            .containsExactlyInAnyOrder(
                postalDefendant.getId(),
                missingPreferencesDefendant.getId(),
                nullPostPreferenceDefendant.getId());
    }

    @Test
    @DisplayName("Bundles defence and issued counterclaim only for postal defendants")
    void shouldBundleDefenceAndCounterClaimForPostalDefendants() {
        PartyEntity postalClaimant = partyWithPostPreference(VerticalYesNo.YES);
        PartyEntity postalDefendant = partyWithPostPreference(VerticalYesNo.YES);
        DocumentEntity postalDefence = defenceForm(postalDefendant);
        DocumentEntity postalCounterClaim = counterClaim(postalDefendant);
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(true);
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(List.of());

        List<DefencePackCandidate> result = underTest.findDefencePackCandidates(
            caseWith(List.of(postalDefence, postalCounterClaim), postalClaimant, postalDefendant));

        assertThat(result).singleElement().satisfies(candidate -> {
            assertThat(candidate.recipient()).isEqualTo(postalDefendant);
            assertThat(candidate.documents()).containsExactly(postalDefence, postalCounterClaim);
        });
    }

    @Test
    @DisplayName("Sends a counterclaim before its defence is generated only to postal defendants")
    void shouldSendCounterClaimOnlyToPostalDefendants() {
        PartyEntity postalClaimant = partyWithPostPreference(VerticalYesNo.YES);
        PartyEntity respondingDefendant = partyWithPostPreference(VerticalYesNo.YES);
        PartyEntity postalCoDefendant = partyWithPostPreference(VerticalYesNo.YES);
        DocumentEntity issuedCounterClaim = counterClaim(respondingDefendant);
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(true);
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(List.of());

        List<DefencePackCandidate> result = underTest.findDefencePackCandidates(
            caseWith(List.of(issuedCounterClaim), postalClaimant, respondingDefendant, postalCoDefendant));

        assertThat(result).hasSize(2);
        assertThat(candidateFor(result, respondingDefendant).documents()).containsExactly(issuedCounterClaim);
        assertThat(candidateFor(result, postalCoDefendant).documents()).containsExactly(issuedCounterClaim);
    }

    @Test
    @DisplayName("Serves late counterclaims to every postal co-defendant without resending defences")
    void shouldSendOnlyLateCounterClaimToPostalCoDefendants() {
        PartyEntity respondingDefendant = partyWithPostPreference(VerticalYesNo.YES);
        assertLateCounterClaimGoesToPostalDefendants(counterClaim(respondingDefendant));
    }

    @Test
    @DisplayName("Sends a late counterclaim that is linked only through the counterclaim")
    void shouldSendLateCounterClaimLinkedOnlyThroughCounterClaim() {
        PartyEntity respondingDefendant = partyWithPostPreference(VerticalYesNo.YES);
        assertLateCounterClaimGoesToPostalDefendants(counterClaimLinkedOnly(respondingDefendant));
    }

    @Test
    @DisplayName("When the rollout flag is off, sends only the unsent counter-claim after defence was posted")
    void shouldSendOnlyUnsentCounterClaimLaterWhenRolloutFlagOff() {
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(false);
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(List.of(
            sent(defendant, defenceForm), sent(claimant, defenceForm)));

        List<DefencePackCandidate> result = underTest.findDefencePackCandidates(
            caseWith(List.of(defenceForm, counterClaim), claimant, defendant));

        assertThat(result).hasSize(2);
        assertThat(candidateFor(result, defendant).documents()).containsExactly(counterClaim);
        assertThat(candidateFor(result, claimant).documents()).containsExactly(counterClaim);
    }

    @Test
    @DisplayName("When the rollout flag is off, returns nothing once every party has every document")
    void shouldReturnNothingWhenAllSentWhenRolloutFlagOff() {
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(false);
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(List.of(
            sent(defendant, defenceForm), sent(claimant, defenceForm),
            sent(defendant, counterClaim), sent(claimant, counterClaim)));

        assertThat(underTest.findDefencePackCandidates(
            caseWith(List.of(defenceForm, counterClaim), claimant, defendant))).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = LanguageUsed.class, names = {"WELSH", "ENGLISH_AND_WELSH"})
    @DisplayName("Does not send defence packs when a submitted defence requires translation")
    void shouldSkipDefencePackWhenSubmittedDefenceNeedsTranslation(LanguageUsed languageUsed) {
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(true);
        PartyEntity postalDefendant = partyWithPostPreference(VerticalYesNo.YES);
        PartyEntity postalCoDefendant = partyWithPostPreference(VerticalYesNo.YES);
        DocumentEntity postalDefence = defenceForm(postalDefendant);
        PcsCaseEntity pcsCase = caseWith(List.of(postalDefence), claimant, postalDefendant, postalCoDefendant);
        pcsCase.setDefendantResponses(List.of(submittedDefence(postalDefendant, languageUsed)));

        assertThat(underTest.findDefencePackCandidates(pcsCase)).isEmpty();
    }

    @Test
    @DisplayName("Does not send defence packs when an issued counterclaim requires translation")
    void shouldSkipDefencePackWhenIssuedCounterClaimNeedsTranslation() {
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(true);
        PartyEntity postalDefendant = partyWithPostPreference(VerticalYesNo.YES);
        DocumentEntity postalDefence = defenceForm(postalDefendant);
        DocumentEntity postalCounterClaim = counterClaim(postalDefendant);
        PcsCaseEntity pcsCase = caseWith(List.of(postalDefence, postalCounterClaim), claimant, postalDefendant);
        pcsCase.setDefendantResponses(List.of(submittedDefence(postalDefendant, LanguageUsed.WELSH)));
        pcsCase.setCounterClaims(List.of(issuedCounterClaim(postalDefendant, LanguageUsed.WELSH, null)));

        assertThat(underTest.findDefencePackCandidates(pcsCase)).isEmpty();
    }

    @Test
    @DisplayName("Still sends defence packs when a pending-review counterclaim has only an HWF reference")
    void shouldStillSendDefencePackWhenPendingReviewCounterClaimHasOnlyHwf() {
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(true);
        PartyEntity postalDefendant = partyWithPostPreference(VerticalYesNo.YES);
        DocumentEntity postalDefence = defenceForm(postalDefendant);
        DocumentEntity postalCounterClaim = counterClaim(postalDefendant);
        PcsCaseEntity pcsCase = caseWith(List.of(postalDefence, postalCounterClaim), claimant, postalDefendant);
        pcsCase.setDefendantResponses(List.of(submittedDefence(postalDefendant, LanguageUsed.ENGLISH)));
        pcsCase.setCounterClaims(List.of(CounterClaimEntity.builder()
            .party(postalDefendant)
            .status(CounterClaimState.PENDING_REVIEW)
            .languageUsed(LanguageUsed.ENGLISH)
            .hwfReferenceNumber("HWF-123")
            .build()));

        assertThat(underTest.findDefencePackCandidates(pcsCase)).isNotEmpty();
    }

    @Test
    @DisplayName("Still sends defence packs when an issued counterclaim has only an HWF reference "
        + "(HDPI-9007: HWF alone does not hold the defence pack for RTAC Pro)")
    void shouldStillSendDefencePackWhenIssuedCounterClaimHasOnlyHwf() {
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(true);
        PartyEntity postalDefendant = partyWithPostPreference(VerticalYesNo.YES);
        DocumentEntity postalDefence = defenceForm(postalDefendant);
        DocumentEntity postalCounterClaim = counterClaim(postalDefendant);
        PcsCaseEntity pcsCase = caseWith(List.of(postalDefence, postalCounterClaim), claimant, postalDefendant);
        pcsCase.setDefendantResponses(List.of(submittedDefence(postalDefendant, LanguageUsed.ENGLISH)));
        pcsCase.setCounterClaims(List.of(issuedCounterClaim(postalDefendant, LanguageUsed.ENGLISH, "HWF-123")));

        assertThat(underTest.findDefencePackCandidates(pcsCase)).isNotEmpty();
    }

    @Test
    @DisplayName("Does not send defence packs when translation and issued-counterclaim HWF both apply")
    void shouldSkipDefencePackWhenTranslationAndHwf() {
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(true);
        PartyEntity postalDefendant = partyWithPostPreference(VerticalYesNo.YES);
        DocumentEntity postalDefence = defenceForm(postalDefendant);
        DocumentEntity postalCounterClaim = counterClaim(postalDefendant);
        PcsCaseEntity pcsCase = caseWith(List.of(postalDefence, postalCounterClaim), claimant, postalDefendant);
        pcsCase.setDefendantResponses(List.of(submittedDefence(postalDefendant, LanguageUsed.WELSH)));
        pcsCase.setCounterClaims(List.of(issuedCounterClaim(postalDefendant, LanguageUsed.WELSH, "HWF-123")));

        assertThat(underTest.findDefencePackCandidates(pcsCase)).isEmpty();
    }

    @Test
    @DisplayName("Still sends an English postal defence with no HWF when the rollout flag is on")
    void shouldStillSendEnglishDefenceWithoutHwfWhenRolloutFlagOn() {
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(true);
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(List.of());
        PartyEntity postalDefendant = partyWithPostPreference(VerticalYesNo.YES);
        DocumentEntity postalDefence = defenceForm(postalDefendant);
        PcsCaseEntity pcsCase = caseWith(List.of(postalDefence), claimant, postalDefendant);
        pcsCase.setDefendantResponses(List.of(submittedDefence(postalDefendant, LanguageUsed.ENGLISH)));

        assertThat(underTest.findDefencePackCandidates(pcsCase)).isNotEmpty();
    }

    @Test
    @DisplayName("Sends a Welsh defence to all parties when the rollout flag is off")
    void shouldSendWelshDefenceWhenRolloutFlagOff() {
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(false);
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(List.of());
        PcsCaseEntity pcsCase = caseWith(List.of(defenceForm), claimant, defendant);
        pcsCase.setDefendantResponses(List.of(submittedDefence(defendant, LanguageUsed.WELSH)));

        assertThat(underTest.findDefencePackCandidates(pcsCase)).hasSize(2);
    }

    @Test
    @DisplayName("Skips every defence candidate, including an English postal co-defendant")
    void shouldSkipAllDefenceCandidatesIncludingEnglishCoDefendant() {
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(true);
        PartyEntity postalDefendant = partyWithPostPreference(VerticalYesNo.YES);
        PartyEntity englishCoDefendant = partyWithPostPreference(VerticalYesNo.YES);
        DocumentEntity postalDefence = defenceForm(postalDefendant);
        PcsCaseEntity pcsCase = caseWith(List.of(postalDefence), claimant, postalDefendant, englishCoDefendant);
        pcsCase.setDefendantResponses(List.of(
            submittedDefence(postalDefendant, LanguageUsed.WELSH),
            submittedDefence(englishCoDefendant, LanguageUsed.ENGLISH)));

        assertThat(underTest.findDefencePackCandidates(pcsCase)).isEmpty();
    }

    @Test
    @DisplayName("AC01: legal rep defence and counterclaim go to postal co-defendants, not the represented defendant")
    void shouldSendLegalRepDefenceAndCounterClaimToCoDefendantsOnly() {
        PartyEntity representedDefendant = party();
        PartyEntity postalCoDefendant = partyWithPostPreference(VerticalYesNo.YES);
        PcsCaseEntity pcsCase = caseWith(List.of(), claimant, representedDefendant, postalCoDefendant);
        DocumentEntity lrDefence = legalRepDefenceForm(pcsCase, representedDefendant);
        DocumentEntity lrCounterClaim = legalRepCounterClaim(pcsCase, representedDefendant);
        pcsCase.setDocuments(List.of(lrDefence, lrCounterClaim));
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(true);
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(List.of());

        List<DefencePackCandidate> result = underTest.findDefencePackCandidates(pcsCase);

        assertThat(result).singleElement().satisfies(candidate -> {
            assertThat(candidate.recipient()).isEqualTo(postalCoDefendant);
            assertThat(candidate.documents()).containsExactly(lrDefence, lrCounterClaim);
        });
    }

    @Test
    @DisplayName("AC02: legal rep defence without a generated counterclaim goes to postal co-defendants only")
    void shouldSendLegalRepDefenceOnlyToCoDefendants() {
        PartyEntity representedDefendant = partyWithPostPreference(VerticalYesNo.YES);
        PartyEntity postalCoDefendant = partyWithPostPreference(VerticalYesNo.YES);
        PartyEntity nonPostalCoDefendant = partyWithPostPreference(VerticalYesNo.NO);
        PcsCaseEntity pcsCase =
            caseWith(List.of(), claimant, representedDefendant, postalCoDefendant, nonPostalCoDefendant);
        DocumentEntity lrDefence = legalRepDefenceForm(pcsCase, representedDefendant);
        pcsCase.setDocuments(List.of(lrDefence));
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(true);
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(List.of());

        List<DefencePackCandidate> result = underTest.findDefencePackCandidates(pcsCase);

        assertThat(result).singleElement().satisfies(candidate -> {
            assertThat(candidate.recipient()).isEqualTo(postalCoDefendant);
            assertThat(candidate.documents()).containsExactly(lrDefence);
        });
    }

    @Test
    @DisplayName("AC03: a late legal rep counterclaim goes alone to co-defendants already sent the defence")
    void shouldSendLateLegalRepCounterClaimOnlyToCoDefendants() {
        PartyEntity representedDefendant = party();
        PartyEntity postalCoDefendant = partyWithPostPreference(VerticalYesNo.YES);
        PcsCaseEntity pcsCase = caseWith(List.of(), claimant, representedDefendant, postalCoDefendant);
        DocumentEntity lrDefence = legalRepDefenceForm(pcsCase, representedDefendant);
        DocumentEntity lrCounterClaim = legalRepCounterClaim(pcsCase, representedDefendant);
        pcsCase.setDocuments(List.of(lrDefence, lrCounterClaim));
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(true);
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID))
            .thenReturn(List.of(sent(postalCoDefendant, lrDefence)));

        List<DefencePackCandidate> result = underTest.findDefencePackCandidates(pcsCase);

        assertThat(result).singleElement().satisfies(candidate -> {
            assertThat(candidate.recipient()).isEqualTo(postalCoDefendant);
            assertThat(candidate.documents()).containsExactly(lrCounterClaim);
        });
    }

    @Test
    @DisplayName("HDPI-9007 row 9: sends the LR defence pack to postal co-defendants when the counterclaim is "
        + "pending with an HWF reference and no translation")
    void shouldSendDefencePackWhenCounterClaimPendingWithHwfAndNoTranslation() {
        PartyEntity representedDefendant = representedParty(YesOrNo.YES);
        PartyEntity postalCoDefendant = partyWithPostPreference(VerticalYesNo.YES);
        PcsCaseEntity pcsCase = caseWith(List.of(), claimant, representedDefendant, postalCoDefendant);
        DocumentEntity lrDefence = legalRepDefenceForm(pcsCase, representedDefendant);
        DocumentEntity lrCounterClaim = legalRepCounterClaim(pcsCase, representedDefendant);
        pcsCase.setDocuments(List.of(lrDefence, lrCounterClaim));
        pcsCase.setDefendantResponses(List.of(submittedDefence(representedDefendant, LanguageUsed.ENGLISH)));
        pcsCase.setCounterClaims(List.of(CounterClaimEntity.builder()
            .party(representedDefendant)
            .status(CounterClaimState.PENDING_COUNTER_CLAIM_ISSUED)
            .languageUsed(LanguageUsed.ENGLISH)
            .hwfReferenceNumber("HWF-123")
            .build()));
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(true);
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(List.of());

        List<DefencePackCandidate> result = underTest.findDefencePackCandidates(pcsCase);

        assertThat(result).singleElement().satisfies(candidate -> {
            assertThat(candidate.recipient()).isEqualTo(postalCoDefendant);
            assertThat(candidate.role()).isEqualTo(PartyRole.DEFENDANT);
            assertThat(candidate.documents()).containsExactlyInAnyOrder(lrDefence, lrCounterClaim);
        });
    }

    @Test
    @DisplayName("Never sends the defence pack to the claimant, even when the only defendant is represented")
    void shouldNotSendDefencePackToClaimantWhenOnlyDefendantRepresented() {
        PartyEntity representedDefendant = representedParty(YesOrNo.YES);
        PcsCaseEntity pcsCase = caseWith(List.of(), claimant, representedDefendant);
        DocumentEntity lrDefence = legalRepDefenceForm(pcsCase, representedDefendant);
        pcsCase.setDocuments(List.of(lrDefence));
        pcsCase.setDefendantResponses(List.of(submittedDefence(representedDefendant, LanguageUsed.ENGLISH)));
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(true);
        lenient().when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(List.of());

        assertThat(underTest.findDefencePackCandidates(pcsCase)).isEmpty();
    }

    @Test
    @DisplayName("Still sends a citizen's defence to the citizen alongside a legal rep defence for a co-defendant")
    void shouldKeepCitizenOwnCopyWhenCoDefendantRespondedByLegalRep() {
        PartyEntity citizenDefendant = partyWithPostPreference(VerticalYesNo.YES);
        PartyEntity representedDefendant = party();
        PcsCaseEntity pcsCase = caseWith(List.of(), claimant, citizenDefendant, representedDefendant);
        DocumentEntity citizenDefence = defenceForm(citizenDefendant);
        DocumentEntity lrDefence = legalRepDefenceForm(pcsCase, representedDefendant);
        pcsCase.setDocuments(List.of(citizenDefence, lrDefence));
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(true);
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(List.of());

        List<DefencePackCandidate> result = underTest.findDefencePackCandidates(pcsCase);

        assertThat(result).hasSize(2);
        assertThat(candidateFor(result, citizenDefendant).documents()).containsExactly(citizenDefence, lrDefence);
        assertThat(candidateFor(result, representedDefendant).documents()).containsExactly(citizenDefence);
    }

    @Test
    @DisplayName("Does not post a legal rep defence to a co-defendant who has their own legal representative")
    void shouldNotPostToRepresentedCoDefendant() {
        PartyEntity respondingDefendant = party();
        PartyEntity representedCoDefendant = representedParty(YesOrNo.YES);
        PartyEntity citizenCoDefendant = partyWithPostPreference(VerticalYesNo.YES);
        PcsCaseEntity pcsCase =
            caseWith(List.of(), claimant, respondingDefendant, representedCoDefendant, citizenCoDefendant);
        DocumentEntity lrDefence = legalRepDefenceForm(pcsCase, respondingDefendant);
        pcsCase.setDocuments(List.of(lrDefence));
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(true);
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(List.of());

        List<DefencePackCandidate> result = underTest.findDefencePackCandidates(pcsCase);

        assertThat(result).singleElement().satisfies(candidate -> {
            assertThat(candidate.recipient()).isEqualTo(citizenCoDefendant);
            assertThat(candidate.documents()).containsExactly(lrDefence);
        });
    }

    @Test
    @DisplayName("Posts both legal rep defences only to the unrepresented citizen when two defendants are represented")
    void shouldPostOnlyToCitizenWhenTwoDefendantsAreRepresented() {
        PartyEntity firstRepresented = representedParty(YesOrNo.YES);
        PartyEntity secondRepresented = representedParty(YesOrNo.YES);
        PartyEntity citizen = partyWithPostPreference(VerticalYesNo.YES);
        PcsCaseEntity pcsCase = caseWith(List.of(), claimant, firstRepresented, secondRepresented, citizen);
        DocumentEntity firstDefence = legalRepDefenceForm(pcsCase, firstRepresented);
        DocumentEntity secondDefence = legalRepDefenceForm(pcsCase, secondRepresented);
        DocumentEntity citizenDefence = defenceForm(citizen);
        pcsCase.setDocuments(List.of(firstDefence, secondDefence, citizenDefence));
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(true);
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(List.of());

        List<DefencePackCandidate> result = underTest.findDefencePackCandidates(pcsCase);

        assertThat(result).singleElement().satisfies(candidate -> {
            assertThat(candidate.recipient()).isEqualTo(citizen);
            assertThat(candidate.documents()).containsExactlyInAnyOrder(firstDefence, secondDefence, citizenDefence);
        });
    }

    @Test
    @DisplayName("Posts to a defendant whose legal representative is no longer active")
    void shouldPostToDefendantWithInactiveLegalRepresentative() {
        PartyEntity respondingDefendant = party();
        PartyEntity formerlyRepresented = representedParty(YesOrNo.NO);
        PcsCaseEntity pcsCase = caseWith(List.of(), claimant, respondingDefendant, formerlyRepresented);
        DocumentEntity lrDefence = legalRepDefenceForm(pcsCase, respondingDefendant);
        pcsCase.setDocuments(List.of(lrDefence));
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(true);
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(List.of());

        List<DefencePackCandidate> result = underTest.findDefencePackCandidates(pcsCase);

        assertThat(result).singleElement()
            .satisfies(candidate -> assertThat(candidate.recipient()).isEqualTo(formerlyRepresented));
    }

    @Test
    @DisplayName("Puts defence and counterclaim uploads after their own forms")
    void shouldPlaceUploadsAfterTheirForms() {
        enableBulkPrint2();
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(true);
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(List.of());
        DefendantResponseEntity response = DefendantResponseEntity.builder().id(1).party(defendant).build();
        DocumentEntity form = responseForm(response);
        DocumentEntity laterDefence = defenceUpload(response, "2026-10-02T10:00:00Z");
        DocumentEntity earlierDefence = defenceUpload(response, "2026-10-01T10:00:00Z");
        CounterClaimEntity counterClaimEntity = CounterClaimEntity.builder()
            .id(UUID.randomUUID()).party(defendant).build();
        DocumentEntity counterClaimForm = counterClaimForm(counterClaimEntity);
        DocumentEntity counterClaimUpload = counterClaimUpload(counterClaimEntity, "2026-10-03T10:00:00Z");

        List<DefencePackCandidate> result = underTest.findDefencePackCandidates(caseWith(
            List.of(laterDefence, form, counterClaimUpload, counterClaimForm, earlierDefence), claimant, defendant));

        assertThat(result).singleElement().satisfies(candidate ->
            assertThat(candidate.documents()).containsExactly(
                form, earlierDefence, laterDefence, counterClaimForm, counterClaimUpload));
    }

    @Test
    @DisplayName("Sends defence uploads without a counterclaim when only the defence form is present")
    void shouldSendDefenceUploadsWhenThereIsNoCounterclaim() {
        enableBulkPrint2();
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(true);
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(List.of());
        DefendantResponseEntity response = DefendantResponseEntity.builder().id(1).party(defendant).build();
        DocumentEntity form = responseForm(response);
        DocumentEntity upload = defenceUpload(response, "2026-10-01T10:00:00Z");

        List<DefencePackCandidate> result = underTest.findDefencePackCandidates(
            caseWith(List.of(form, upload), claimant, defendant));

        assertThat(result).singleElement().satisfies(candidate ->
            assertThat(candidate.documents()).containsExactly(form, upload));
    }

    @Test
    @DisplayName("Sends only the counterclaim and its uploads when the defence form was already sent")
    void shouldSendCounterclaimUploadsWithoutTheDefenceOnceTheDefenceWasSent() {
        enableBulkPrint2();
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(true);
        DefendantResponseEntity response = DefendantResponseEntity.builder().id(1).party(defendant).build();
        DocumentEntity form = responseForm(response);
        DocumentEntity defenceUpload = defenceUpload(response, "2026-10-01T10:00:00Z");
        CounterClaimEntity counterClaimEntity = CounterClaimEntity.builder()
            .id(UUID.randomUUID()).party(defendant).build();
        DocumentEntity counterClaimForm = counterClaimForm(counterClaimEntity);
        DocumentEntity counterClaimUpload = counterClaimUpload(counterClaimEntity, "2026-10-03T10:00:00Z");
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(List.of(sent(defendant, form)));

        List<DefencePackCandidate> result = underTest.findDefencePackCandidates(caseWith(
            List.of(form, defenceUpload, counterClaimForm, counterClaimUpload), claimant, defendant));

        assertThat(result).singleElement().satisfies(candidate ->
            assertThat(candidate.documents()).containsExactly(counterClaimForm, counterClaimUpload));
    }

    @Test
    @DisplayName("Leaves out uploads linked to the counterclaim after its form was generated")
    void shouldLeaveOutUploadsLinkedToTheCounterclaimAfterTheFormWasGenerated() {
        enableBulkPrint2();
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(true);
        DefendantResponseEntity response = DefendantResponseEntity.builder().id(1).party(defendant).build();
        DocumentEntity form = responseForm(response);
        CounterClaimEntity counterClaimEntity = CounterClaimEntity.builder()
            .id(UUID.randomUUID()).party(defendant).build();
        DocumentEntity counterClaimForm = counterClaimForm(counterClaimEntity);
        counterClaimForm.setSubmittedDate(Instant.parse("2026-10-03T10:05:00Z"));
        DocumentEntity journeyUpload = counterClaimUpload(counterClaimEntity, "2026-10-03T10:00:00Z");
        DocumentEntity laterUpload = counterClaimUpload(counterClaimEntity, "2026-10-04T10:00:00Z");
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(List.of(sent(defendant, form)));

        List<DefencePackCandidate> result = underTest.findDefencePackCandidates(caseWith(
            List.of(form, counterClaimForm, journeyUpload, laterUpload), claimant, defendant));

        assertThat(result).singleElement().satisfies(candidate ->
            assertThat(candidate.documents()).containsExactly(counterClaimForm, journeyUpload));
    }

    @Test
    @DisplayName("Leaves defence and counterclaim uploads out when bulk print 2 is off")
    void shouldLeaveUploadsOutWhenBulkPrint2IsOff() {
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(true);
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(List.of());
        DefendantResponseEntity response = DefendantResponseEntity.builder().id(1).party(defendant).build();
        DocumentEntity form = responseForm(response);
        CounterClaimEntity counterClaimEntity = CounterClaimEntity.builder()
            .id(UUID.randomUUID()).party(defendant).build();
        DocumentEntity counterClaimForm = counterClaimForm(counterClaimEntity);

        List<DefencePackCandidate> result = underTest.findDefencePackCandidates(caseWith(List.of(
            form, defenceUpload(response, "2026-10-01T10:00:00Z"),
            counterClaimForm, counterClaimUpload(counterClaimEntity, "2026-10-02T10:00:00Z")),
            claimant, defendant));

        assertThat(result).singleElement().satisfies(candidate ->
            assertThat(candidate.documents()).containsExactly(form, counterClaimForm));
    }

    private void enableBulkPrint2() {
        lenient().when(featureToggleService.isEnabled(FeatureFlag.BULK_PRINT_2)).thenReturn(true);
    }

    private DocumentEntity responseForm(DefendantResponseEntity response) {
        return DocumentEntity.builder()
            .id(UUID.randomUUID())
            .type(DocumentType.DEFENDANT_RESPONSE)
            .defendantResponse(response)
            .build();
    }

    private DocumentEntity defenceUpload(DefendantResponseEntity response, String submittedAt) {
        return DocumentEntity.builder()
            .id(UUID.randomUUID())
            .defendantResponse(response)
            .submittedDate(Instant.parse(submittedAt))
            .build();
    }

    private DocumentEntity counterClaimForm(CounterClaimEntity counterClaimEntity) {
        return DocumentEntity.builder()
            .id(UUID.randomUUID())
            .type(DocumentType.COUNTERCLAIM)
            .party(counterClaimEntity.getParty())
            .counterClaim(counterClaimEntity)
            .submittedDate(Instant.parse("2026-10-03T10:05:00Z"))
            .build();
    }

    private DocumentEntity counterClaimUpload(CounterClaimEntity counterClaimEntity, String submittedAt) {
        return DocumentEntity.builder()
            .id(UUID.randomUUID())
            .type(DocumentType.DOCUMENTS_SUPPORTING_A_COUNTERCLAIM)
            .counterClaim(counterClaimEntity)
            .submittedDate(Instant.parse(submittedAt))
            .build();
    }

    private DefendantResponseEntity submittedDefence(PartyEntity party, LanguageUsed languageUsed) {
        return DefendantResponseEntity.builder()
            .party(party)
            .status(DefendantResponseStatus.SUBMITTED)
            .languageUsed(languageUsed)
            .build();
    }

    private CounterClaimEntity issuedCounterClaim(PartyEntity party, LanguageUsed languageUsed,
                                                  String hwfReferenceNumber) {
        return CounterClaimEntity.builder()
            .party(party)
            .status(CounterClaimState.COUNTER_CLAIM_ISSUED)
            .languageUsed(languageUsed)
            .hwfReferenceNumber(hwfReferenceNumber)
            .build();
    }

    private DefencePackCandidate candidateFor(List<DefencePackCandidate> result, PartyEntity recipient) {
        return result.stream()
            .filter(candidate -> candidate.recipient().getId().equals(recipient.getId()))
            .findFirst()
            .orElseThrow(() -> new AssertionError("no candidate for recipient " + recipient.getId()));
    }

    private PcsCaseEntity caseWith(List<DocumentEntity> documents, PartyEntity claimantParty,
                                   PartyEntity... defendantParties) {
        List<ClaimPartyEntity> claimParties = new ArrayList<>();
        claimParties.add(ClaimPartyEntity.builder().party(claimantParty).role(PartyRole.CLAIMANT).rank(1).build());
        int rank = 1;
        for (PartyEntity defendantParty : defendantParties) {
            claimParties.add(
                ClaimPartyEntity.builder().party(defendantParty).role(PartyRole.DEFENDANT).rank(rank++).build());
        }
        ClaimEntity claim = ClaimEntity.builder().claimParties(claimParties).build();
        return PcsCaseEntity.builder()
            .id(CASE_ID).caseReference(CASE_REF).claims(List.of(claim)).documents(documents).build();
    }

    private ClaimActivityLogEntity sent(PartyEntity party, DocumentEntity document) {
        try {
            String details = new ObjectMapper().writeValueAsString(PackDetails.sent(
                LetterType.DEFENCE_PACK,
                List.of(new PackDocumentRef(document.getId(), document.getType(), null, false)),
                UUID.randomUUID()));
            return ClaimActivityLogEntity.builder()
                .party(party).details(details)
                .activityType(ClaimActivityType.PACK_SENT).status(ClaimActivityStatus.SUCCESS).build();
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private DocumentEntity defenceForm(PartyEntity owner) {
        return DocumentEntity.builder()
            .id(UUID.randomUUID())
            .type(DocumentType.DEFENDANT_RESPONSE)
            .defendantResponse(DefendantResponseEntity.builder().party(owner).build())
            .build();
    }

    private void assertLateCounterClaimGoesToPostalDefendants(DocumentEntity issuedCounterClaim) {
        PartyEntity respondingDefendant = issuedCounterClaim.getParty() != null
            ? issuedCounterClaim.getParty()
            : issuedCounterClaim.getCounterClaim().getParty();
        PartyEntity postalCoDefendant = partyWithPostPreference(VerticalYesNo.YES);
        DocumentEntity response = defenceForm(respondingDefendant);
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)).thenReturn(true);
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(
            List.of(sent(respondingDefendant, response), sent(postalCoDefendant, response)));

        List<DefencePackCandidate> result = underTest.findDefencePackCandidates(
            caseWith(List.of(response, issuedCounterClaim), claimant, respondingDefendant, postalCoDefendant));

        assertThat(result).hasSize(2);
        assertThat(candidateFor(result, respondingDefendant).documents()).containsExactly(issuedCounterClaim);
        assertThat(candidateFor(result, postalCoDefendant).documents()).containsExactly(issuedCounterClaim);
    }

    private DocumentEntity counterClaim(PartyEntity owner) {
        return DocumentEntity.builder()
            .id(UUID.randomUUID()).type(DocumentType.COUNTERCLAIM).party(owner).build();
    }

    private DocumentEntity counterClaimLinkedOnly(PartyEntity owner) {
        return DocumentEntity.builder()
            .id(UUID.randomUUID())
            .type(DocumentType.COUNTERCLAIM)
            .counterClaim(CounterClaimEntity.builder().party(owner).build())
            .build();
    }

    private DocumentEntity legalRepDefenceForm(PcsCaseEntity pcsCase, PartyEntity owner) {
        return DocumentEntity.builder()
            .id(UUID.randomUUID())
            .type(DocumentType.DEFENDANT_RESPONSE)
            .defendantResponse(legalRepResponse(pcsCase, owner))
            .build();
    }

    private DocumentEntity legalRepCounterClaim(PcsCaseEntity pcsCase, PartyEntity owner) {
        legalRepResponse(pcsCase, owner);
        return DocumentEntity.builder()
            .id(UUID.randomUUID())
            .type(DocumentType.COUNTERCLAIM)
            .party(owner)
            .counterClaim(CounterClaimEntity.builder().party(owner).pcsCase(pcsCase).build())
            .build();
    }

    private DefendantResponseEntity legalRepResponse(PcsCaseEntity pcsCase, PartyEntity owner) {
        return pcsCase.getDefendantResponses().stream()
            .filter(response -> response.getParty().getId().equals(owner.getId()))
            .findFirst()
            .orElseGet(() -> {
                DefendantResponseEntity response = DefendantResponseEntity.builder()
                    .party(owner)
                    .statementOfTruth(StatementOfTruthEntity.builder()
                        .completedBy(StatementOfTruthCompletedBy.LEGAL_REPRESENTATIVE).build())
                    .build();
                pcsCase.getDefendantResponses().add(response);
                return response;
            });
    }

    private PartyEntity representedParty(YesOrNo active) {
        PartyEntity party = partyWithPostPreference(VerticalYesNo.YES);
        party.getClaimPartyOrganisationList().add(ClaimPartyOrganisationEntity.builder().active(active).build());
        return party;
    }

    private PartyEntity party() {
        return PartyEntity.builder().id(UUID.randomUUID()).build();
    }

    private PartyEntity partyWithPostPreference(VerticalYesNo contactByPost) {
        return PartyEntity.builder()
            .id(UUID.randomUUID())
            .contactPreferences(ContactPreferencesEntity.builder().contactByPost(contactByPost).build())
            .build();
    }
}
