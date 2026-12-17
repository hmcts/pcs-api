package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ClaimActivityStatus;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ClaimActivityType;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.PackDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.PackDocumentRef;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppState;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.DefendantResponseStatus;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimActivityLogEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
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
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HeldPackFinderTest {

    private static final UUID CASE_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-14T12:00:00Z");

    @Mock
    private ClaimActivityLogRepository claimActivityLogRepository;

    @Mock
    private FeatureToggleService featureToggleService;

    @Spy
    private SentPackDocuments sentPackDocuments = new SentPackDocuments(new ObjectMapper());

    private HeldPackFinder underTest;

    private final PartyEntity claimant = party();
    private final PartyEntity defendant = party();

    @BeforeEach
    void setUp() {
        lenient().when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)).thenReturn(false);
        lenient().when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(List.of());

        PackSkipRules packSkipRules = new PackSkipRules(
            featureToggleService, new CaseFlagService(null, null, null, null, null),
            Clock.fixed(NOW, ZoneOffset.UTC), Duration.ofHours(24));
        GenAppPackSelector genAppPackSelector =
            new GenAppPackSelector(claimActivityLogRepository, sentPackDocuments, packSkipRules);
        underTest = new HeldPackFinder(claimActivityLogRepository, sentPackDocuments, packSkipRules,
                                       genAppPackSelector, featureToggleService);
    }

    @Test
    @DisplayName("Lists nothing for a case with no claim")
    void shouldFindNothingWithoutClaim() {
        PcsCaseEntity pcsCase = PcsCaseEntity.builder().id(CASE_ID).claims(List.of()).build();

        assertThat(underTest.findHeldPacks(pcsCase)).isEmpty();
    }

    @Test
    @DisplayName("Lists nothing before the claim is issued, even when it needs translation")
    void shouldFindNothingBeforeClaimIssued() {
        ClaimEntity claim = claim(LanguageUsed.WELSH, claimForm());
        claim.setClaimIssuedDate(null);

        assertThat(underTest.findHeldPacks(caseWith(claim))).isEmpty();
    }

    @Test
    @DisplayName("Lists the claim form while the claim pack is held for translation")
    void shouldListClaimFormHeldForTranslation() {
        DocumentEntity claimForm = claimForm();

        List<HeldPack> heldPacks = underTest.findHeldPacks(caseWith(claim(LanguageUsed.WELSH, claimForm)));

        assertThat(heldPacks).containsExactly(new HeldDocument(HeldPackType.CLAIM, claimForm));
    }

    @Test
    @DisplayName("Lists the claim form while the claim pack is held for an expected gen app")
    void shouldListClaimFormHeldForExpectedGenApp() {
        DocumentEntity claimForm = claimForm();
        ClaimEntity claim = claim(LanguageUsed.ENGLISH, claimForm);
        claim.setGenAppExpected(VerticalYesNo.YES);

        assertThat(underTest.findHeldPacks(caseWith(claim)))
            .containsExactly(new HeldDocument(HeldPackType.CLAIM, claimForm));
    }

    @Test
    @DisplayName("Lists nothing, and reads no send history, when no pack is held")
    void shouldFindNothingWhenNoPackHeld() {
        assertThat(underTest.findHeldPacks(caseWith(claim(LanguageUsed.ENGLISH, claimForm())))).isEmpty();

        verify(claimActivityLogRepository, never()).findAllByPcsCase_Id(any());
    }

    @Test
    @DisplayName("Leaves out a document already posted to someone")
    void shouldLeaveOutDocumentAlreadySent() {
        DocumentEntity claimForm = claimForm();
        when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID))
            .thenReturn(List.of(sent(defendant, claimForm)));

        assertThat(underTest.findHeldPacks(caseWith(claim(LanguageUsed.WELSH, claimForm)))).isEmpty();
    }

    @Test
    @DisplayName("Lists each defence form and issued counterclaim while the defence pack is held for translation")
    void shouldListDefenceFormsAndIssuedCounterClaimsHeldForTranslation() {
        DefendantResponseEntity response = DefendantResponseEntity.builder()
            .status(DefendantResponseStatus.SUBMITTED).languageUsed(LanguageUsed.WELSH).build();
        CounterClaimEntity issuedCounterClaim = counterClaim(CounterClaimState.COUNTER_CLAIM_ISSUED);
        CounterClaimEntity pendingCounterClaim = counterClaim(CounterClaimState.PENDING_COUNTER_CLAIM_ISSUED);
        DocumentEntity defenceForm = document(DocumentType.DEFENDANT_RESPONSE, CaseFileCategory.STATEMENTS_OF_CASE, 1);
        defenceForm.setDefendantResponse(response);
        DocumentEntity issuedCounterClaimForm =
            document(DocumentType.COUNTERCLAIM, CaseFileCategory.STATEMENTS_OF_CASE, 2);
        issuedCounterClaimForm.setCounterClaim(issuedCounterClaim);
        DocumentEntity pendingCounterClaimForm =
            document(DocumentType.COUNTERCLAIM, CaseFileCategory.STATEMENTS_OF_CASE, 3);
        pendingCounterClaimForm.setCounterClaim(pendingCounterClaim);

        PcsCaseEntity pcsCase = caseWith(claim(LanguageUsed.ENGLISH, claimForm()));
        pcsCase.setDefendantResponses(List.of(response));
        pcsCase.setCounterClaims(List.of(issuedCounterClaim, pendingCounterClaim));
        pcsCase.setDocuments(List.of(defenceForm, issuedCounterClaimForm, pendingCounterClaimForm));

        assertThat(underTest.findHeldPacks(pcsCase)).containsExactly(
            new HeldDocument(HeldPackType.RESPONSE, defenceForm),
            new HeldDocument(HeldPackType.COUNTERCLAIM, issuedCounterClaimForm));
    }

    @Test
    @DisplayName("Lists no defence form while the defence pack is not held")
    void shouldNotListDefenceFormWhenDefencePackNotHeld() {
        DefendantResponseEntity response = DefendantResponseEntity.builder()
            .status(DefendantResponseStatus.SUBMITTED).languageUsed(LanguageUsed.ENGLISH).build();
        DocumentEntity defenceForm = document(DocumentType.DEFENDANT_RESPONSE, CaseFileCategory.STATEMENTS_OF_CASE, 1);
        defenceForm.setDefendantResponse(response);

        PcsCaseEntity pcsCase = caseWith(claim(LanguageUsed.ENGLISH, claimForm()));
        pcsCase.setDefendantResponses(List.of(response));
        pcsCase.setDocuments(List.of(defenceForm));

        assertThat(underTest.findHeldPacks(pcsCase)).isEmpty();
    }

    @Test
    @DisplayName("Lists an issued without-notice gen app, which is never posted")
    void shouldListIssuedWithoutNoticeGenApp() {
        DocumentEntity genAppForm = document(DocumentType.GENERAL_APPLICATION, CaseFileCategory.APPLICATIONS, 1);
        GenAppEntity genApp = genApp(claimant, VerticalYesNo.YES, LanguageUsed.ENGLISH, genAppForm);

        PcsCaseEntity pcsCase = caseWith(claim(LanguageUsed.ENGLISH, claimForm()), genApp);

        assertThat(underTest.findHeldPacks(pcsCase))
            .containsExactly(new HeldDocument(HeldPackType.GEN_APP, genAppForm));
    }

    @Test
    @DisplayName("Lists a defendant's with-notice gen app held for translation, but not one that will be posted")
    void shouldListDefendantGenAppOnlyWhenHeldForTranslation() {
        DocumentEntity welshForm = document(DocumentType.GENERAL_APPLICATION, CaseFileCategory.APPLICATIONS, 1);
        DocumentEntity englishForm = document(DocumentType.GENERAL_APPLICATION, CaseFileCategory.APPLICATIONS, 2);
        GenAppEntity welshGenApp = genApp(defendant, VerticalYesNo.NO, LanguageUsed.WELSH, welshForm);
        GenAppEntity englishGenApp = genApp(defendant, VerticalYesNo.NO, LanguageUsed.ENGLISH, englishForm);

        PcsCaseEntity pcsCase = caseWith(claim(LanguageUsed.ENGLISH, claimForm()), welshGenApp, englishGenApp);

        assertThat(underTest.findHeldPacks(pcsCase)).containsExactly(new HeldDocument(HeldPackType.GEN_APP, welshForm));
    }

    @Test
    @DisplayName("Lists the claim and a claimant's with-notice gen app made within the hold for an expected gen app")
    void shouldListClaimAndClaimantGenAppMadeWithinExpectedGenAppHold() {
        DocumentEntity claimForm = claimForm();
        ClaimEntity claim = claim(LanguageUsed.ENGLISH, claimForm);
        claim.setGenAppExpected(VerticalYesNo.YES);
        DocumentEntity genAppForm = document(DocumentType.GENERAL_APPLICATION, CaseFileCategory.APPLICATIONS, 1);
        GenAppEntity genApp = genApp(claimant, VerticalYesNo.NO, LanguageUsed.ENGLISH, genAppForm);
        genApp.setApplicationSubmittedDate(claim.getClaimIssuedDate().plusHours(2));

        assertThat(underTest.findHeldPacks(caseWith(claim, genApp))).containsExactly(
            new HeldDocument(HeldPackType.CLAIM, claimForm),
            new HeldDocument(HeldPackType.GEN_APP, genAppForm));
    }

    @Test
    @DisplayName("Does not list a claimant's English with-notice gen app made after the hold for an expected gen app")
    void shouldNotListClaimantGenAppMadeAfterExpectedGenAppHold() {
        DocumentEntity claimForm = claimForm();
        ClaimEntity claim = claim(LanguageUsed.ENGLISH, claimForm);
        claim.setGenAppExpected(VerticalYesNo.YES);
        GenAppEntity genApp = genApp(claimant, VerticalYesNo.NO, LanguageUsed.ENGLISH,
                                     document(DocumentType.GENERAL_APPLICATION, CaseFileCategory.APPLICATIONS, 1));
        genApp.setApplicationSubmittedDate(claim.getClaimIssuedDate().plusHours(25));

        assertThat(underTest.findHeldPacks(caseWith(claim, genApp)))
            .containsExactly(new HeldDocument(HeldPackType.CLAIM, claimForm));
    }

    @Test
    @DisplayName("Lists a claimant's with-notice gen app that needs translation, but not an English one")
    void shouldListClaimantGenAppOnlyWhenItNeedsTranslation() {
        DocumentEntity welshForm = document(DocumentType.GENERAL_APPLICATION, CaseFileCategory.APPLICATIONS, 1);
        DocumentEntity englishForm = document(DocumentType.GENERAL_APPLICATION, CaseFileCategory.APPLICATIONS, 2);
        GenAppEntity welshGenApp = genApp(claimant, VerticalYesNo.NO, LanguageUsed.WELSH, welshForm);
        GenAppEntity englishGenApp = genApp(claimant, VerticalYesNo.NO, LanguageUsed.ENGLISH, englishForm);

        PcsCaseEntity pcsCase = caseWith(claim(LanguageUsed.ENGLISH, claimForm()), welshGenApp, englishGenApp);

        assertThat(underTest.findHeldPacks(pcsCase))
            .containsExactly(new HeldDocument(HeldPackType.GEN_APP, welshForm));
    }

    @Test
    @DisplayName("Does not list a pending gen app")
    void shouldNotListPendingGenApp() {
        DocumentEntity genAppForm = document(DocumentType.GENERAL_APPLICATION, CaseFileCategory.APPLICATIONS, 1);
        GenAppEntity genApp = genApp(claimant, VerticalYesNo.YES, LanguageUsed.ENGLISH, genAppForm);
        genApp.setState(GenAppState.PENDING_GEN_APP_ISSUED);

        assertThat(underTest.findHeldPacks(caseWith(claim(LanguageUsed.ENGLISH, claimForm()), genApp))).isEmpty();
    }

    @Test
    @DisplayName("Lists a pending counterclaim with a Help with Fees reference, though it has no form yet")
    void shouldListPendingCounterClaimWithHelpWithFees() {
        PcsCaseEntity pcsCase = caseWith(claim(LanguageUsed.ENGLISH, claimForm()));
        CounterClaimEntity counterClaim = pendingCounterClaim(pcsCase, "HWF-A1B-2C3");
        pcsCase.setCounterClaims(List.of(counterClaim));

        assertThat(underTest.findHeldPacks(pcsCase)).containsExactly(
            new HeldCounterClaim(counterClaim, "Counterclaim - Defendant 1.pdf"));
    }

    @Test
    @DisplayName("Names a pending counterclaim's form by its rank once release 1.4 names forms that way")
    void shouldNamePendingCounterClaimFormByRankWithRelease14() {
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)).thenReturn(true);
        PcsCaseEntity pcsCase = caseWith(claim(LanguageUsed.ENGLISH, claimForm()));
        CounterClaimEntity first = pendingCounterClaim(pcsCase, "HWF-A1B-2C3");
        first.setRank(1);
        CounterClaimEntity second = pendingCounterClaim(pcsCase, "HWF-D4E-5F6");
        second.setRank(2);
        pcsCase.setCounterClaims(List.of(first, second));

        assertThat(underTest.findHeldPacks(pcsCase)).extracting(HeldPack::label).containsExactly(
            "Counterclaim CC1 - Defendant 1.pdf (Help with Fees)",
            "Counterclaim CC2 - Defendant 1.pdf (Help with Fees)");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = " ")
    @DisplayName("Does not list a pending counterclaim waiting for its fee to be paid")
    void shouldNotListPendingCounterClaimAwaitingPayment(String hwfReference) {
        PcsCaseEntity pcsCase = caseWith(claim(LanguageUsed.ENGLISH, claimForm()));
        pcsCase.setCounterClaims(List.of(pendingCounterClaim(pcsCase, hwfReference)));

        assertThat(underTest.findHeldPacks(pcsCase)).isEmpty();
    }

    @Test
    @DisplayName("Does not list an issued counterclaim for its Help with Fees reference alone")
    void shouldNotListIssuedCounterClaimForHelpWithFeesAlone() {
        PcsCaseEntity pcsCase = caseWith(claim(LanguageUsed.ENGLISH, claimForm()));
        CounterClaimEntity counterClaim = pendingCounterClaim(pcsCase, "HWF-A1B-2C3");
        counterClaim.setStatus(CounterClaimState.COUNTER_CLAIM_ISSUED);
        pcsCase.setCounterClaims(List.of(counterClaim));

        assertThat(underTest.findHeldPacks(pcsCase)).isEmpty();
    }

    @Test
    @DisplayName("Lists a pending Help with Fees counterclaim with the statements of case, by date submitted")
    void shouldListPendingCounterClaimWithStatementsOfCase() {
        DocumentEntity claimForm = claimForm();
        DocumentEntity genAppForm = document(DocumentType.GENERAL_APPLICATION, CaseFileCategory.APPLICATIONS, 1);
        GenAppEntity genApp = genApp(claimant, VerticalYesNo.YES, LanguageUsed.ENGLISH, genAppForm);
        PcsCaseEntity pcsCase = caseWith(claim(LanguageUsed.WELSH, claimForm), genApp);
        CounterClaimEntity counterClaim = pendingCounterClaim(pcsCase, "HWF-A1B-2C3");
        pcsCase.setCounterClaims(List.of(counterClaim));

        assertThat(underTest.findHeldPacks(pcsCase)).containsExactly(
            new HeldDocument(HeldPackType.CLAIM, claimForm),
            new HeldCounterClaim(counterClaim, "Counterclaim - Defendant 1.pdf"),
            new HeldDocument(HeldPackType.GEN_APP, genAppForm));
    }

    @Test
    @DisplayName("Lists documents in Case File View order: by category, then by date")
    void shouldListInCaseFileViewOrder() {
        DocumentEntity claimForm = claimForm();
        DocumentEntity earlierGenAppForm =
            document(DocumentType.GENERAL_APPLICATION, CaseFileCategory.APPLICATIONS, 1);
        DocumentEntity laterGenAppForm = document(DocumentType.GENERAL_APPLICATION, CaseFileCategory.APPLICATIONS, 2);
        GenAppEntity laterGenApp = genApp(claimant, VerticalYesNo.YES, LanguageUsed.ENGLISH, laterGenAppForm);
        GenAppEntity earlierGenApp = genApp(claimant, VerticalYesNo.YES, LanguageUsed.ENGLISH, earlierGenAppForm);

        PcsCaseEntity pcsCase = caseWith(claim(LanguageUsed.WELSH, claimForm), laterGenApp, earlierGenApp);

        assertThat(underTest.findHeldPacks(pcsCase)).containsExactly(
            new HeldDocument(HeldPackType.CLAIM, claimForm),
            new HeldDocument(HeldPackType.GEN_APP, earlierGenAppForm),
            new HeldDocument(HeldPackType.GEN_APP, laterGenAppForm));
    }

    private PcsCaseEntity caseWith(ClaimEntity claim, GenAppEntity... genApps) {
        return PcsCaseEntity.builder()
            .id(CASE_ID)
            .claims(List.of(claim))
            .genApps(new LinkedHashSet<>(List.of(genApps)))
            .documents(new ArrayList<>())
            .defendantResponses(new ArrayList<>())
            .counterClaims(new ArrayList<>())
            .build();
    }

    private ClaimEntity claim(LanguageUsed languageUsed, DocumentEntity claimForm) {
        List<ClaimPartyEntity> claimParties = List.of(
            ClaimPartyEntity.builder().party(claimant).role(PartyRole.CLAIMANT).rank(1).build(),
            ClaimPartyEntity.builder().party(defendant).role(PartyRole.DEFENDANT).rank(1).build());
        return ClaimEntity.builder()
            .claimParties(claimParties)
            .languageUsed(languageUsed)
            .genAppExpected(VerticalYesNo.NO)
            .claimIssuedDate(LocalDateTime.ofInstant(NOW, ZoneOffset.UTC).minusDays(2))
            .claimFormDocument(claimForm)
            .build();
    }

    private GenAppEntity genApp(PartyEntity applicant, VerticalYesNo withoutNotice, LanguageUsed languageUsed,
                                DocumentEntity submissionDocument) {
        return GenAppEntity.builder()
            .id(UUID.randomUUID())
            .state(GenAppState.GEN_APP_ISSUED)
            .withoutNotice(withoutNotice)
            .languageUsed(languageUsed)
            .party(applicant)
            .submissionDocument(submissionDocument)
            .build();
    }

    private CounterClaimEntity counterClaim(CounterClaimState status) {
        return CounterClaimEntity.builder().status(status).languageUsed(LanguageUsed.ENGLISH).build();
    }

    private CounterClaimEntity pendingCounterClaim(PcsCaseEntity pcsCase, String hwfReference) {
        return CounterClaimEntity.builder()
            .id(UUID.randomUUID())
            .pcsCase(pcsCase)
            .party(defendant)
            .status(CounterClaimState.PENDING_COUNTER_CLAIM_ISSUED)
            .languageUsed(LanguageUsed.ENGLISH)
            .hwfReferenceNumber(hwfReference)
            .claimSubmittedDate(LocalDateTime.ofInstant(NOW, ZoneOffset.UTC).minusDays(5))
            .build();
    }

    private DocumentEntity claimForm() {
        return document(DocumentType.CLAIM, CaseFileCategory.STATEMENTS_OF_CASE, 0);
    }

    private DocumentEntity document(DocumentType type, CaseFileCategory category, int daysAfterIssue) {
        return DocumentEntity.builder()
            .id(UUID.randomUUID())
            .type(type)
            .categoryId(category.getId())
            .fileName(type.name() + "-" + daysAfterIssue + ".pdf")
            .submittedDate(NOW.minus(Duration.ofDays(10 - daysAfterIssue)))
            .build();
    }

    private ClaimActivityLogEntity sent(PartyEntity party, DocumentEntity document) {
        try {
            String details = new ObjectMapper().writeValueAsString(PackDetails.sent(
                LetterType.DEFENDANT_CLAIM_PACK,
                List.of(new PackDocumentRef(document.getId(), document.getType(), null, false)),
                UUID.randomUUID()));
            return ClaimActivityLogEntity.builder()
                .party(party).details(details)
                .activityType(ClaimActivityType.PACK_SENT).status(ClaimActivityStatus.SUCCESS).build();
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private PartyEntity party() {
        return PartyEntity.builder().id(UUID.randomUUID()).build();
    }
}
