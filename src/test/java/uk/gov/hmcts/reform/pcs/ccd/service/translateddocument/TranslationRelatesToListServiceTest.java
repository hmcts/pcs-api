package uk.gov.hmcts.reform.pcs.ccd.service.translateddocument;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslationRelatesToKind;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppState;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.DefendantResponseEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TranslationRelatesToListServiceTest {

    private static final LocalDateTime CLAIM_ISSUED = LocalDateTime.of(2026, 1, 20, 10, 0);
    private static final UUID DEFENDANT_ID = UUID.randomUUID();
    private static final UUID CLAIMANT_ID = UUID.randomUUID();

    @Mock
    private PartyService partyService;

    private TranslationRelatesToListService underTest;

    @BeforeEach
    void setUp() {
        underTest = new TranslationRelatesToListService(partyService);
    }

    @Test
    void shouldListMainClaimFirstAndOtherLastWhenNothingElseSubmitted() {
        PcsCaseEntity pcsCase = caseWithMainClaim(mainClaim(CLAIM_ISSUED, null));

        DynamicStringList list = underTest.buildRelatesToList(pcsCase);

        assertThat(list.getValue()).isNull();
        assertThat(list.getListItems())
            .extracting(DynamicStringListElement::getCode, DynamicStringListElement::getLabel)
            .containsExactly(
                tuple("MAIN_CLAIM", "Main claim - submitted 20 January 2026"),
                tuple("OTHER", "Other")
            );
    }

    @Test
    void shouldUseSubmittedDateForMainClaimWhenNotYetIssued() {
        PcsCaseEntity pcsCase = caseWithMainClaim(mainClaim(null, LocalDateTime.of(2026, 1, 5, 9, 0)));

        List<String> labels = labels(underTest.buildRelatesToList(pcsCase));

        assertThat(labels.getFirst()).isEqualTo("Main claim - submitted 5 January 2026");
    }

    @Test
    void shouldListSubmissionsOldestFirstBetweenMainClaimAndOther() {
        ClaimEntity mainClaim = mainClaim(CLAIM_ISSUED, null);
        PcsCaseEntity pcsCase = caseWithMainClaim(mainClaim);

        GenAppEntity genApp = GenAppEntity.builder()
            .id(UUID.randomUUID())
            .rank(1)
            .state(GenAppState.GEN_APP_ISSUED)
            .party(PartyEntity.builder().id(CLAIMANT_ID).build())
            .applicationSubmittedDate(LocalDateTime.of(2026, 3, 2, 12, 0))
            .build();
        pcsCase.setGenApps(new HashSet<>(Set.of(genApp)));

        PartyEntity defendant = PartyEntity.builder().id(DEFENDANT_ID).build();
        CounterClaimEntity counterClaim = CounterClaimEntity.builder()
            .id(UUID.randomUUID())
            .rank(1)
            .status(CounterClaimState.COUNTER_CLAIM_ISSUED)
            .claimSubmittedDate(LocalDateTime.of(2026, 2, 1, 12, 0))
            .claimIssuedDate(LocalDateTime.of(2026, 2, 10, 12, 0))
            .party(defendant)
            .build();
        pcsCase.setCounterClaims(new ArrayList<>(List.of(counterClaim)));

        DefendantResponseEntity response = DefendantResponseEntity.builder()
            .id(7)
            .party(defendant)
            .responseSubmittedDate(LocalDateTime.of(2026, 2, 1, 9, 0))
            .build();
        pcsCase.setDefendantResponses(new ArrayList<>(List.of(response)));
        when(partyService.getPartyLabel(mainClaim, DEFENDANT_ID)).thenReturn("Defendant 1");
        when(partyService.getPartyLabel(mainClaim, CLAIMANT_ID)).thenReturn("Claimant 1");

        DynamicStringList list = underTest.buildRelatesToList(pcsCase);

        assertThat(labels(list)).containsExactly(
            "Main claim - submitted 20 January 2026",
            "Defence - Defendant 1 - submitted 1 February 2026",
            "Counterclaim CC1 - Defendant 1 - submitted 10 February 2026",
            "General Application GA1 - Claimant 1 - submitted 2 March 2026",
            "Other"
        );
        assertThat(list.getListItems())
            .extracting(DynamicStringListElement::getCode)
            .containsExactly(
                "MAIN_CLAIM",
                "RESPONSE:7",
                "COUNTERCLAIM:" + counterClaim.getId(),
                "GEN_APP:" + genApp.getId(),
                "OTHER"
            );
    }

    @Test
    void shouldLeaveOutCounterclaimsNotIssued() {
        PcsCaseEntity pcsCase = caseWithMainClaim(mainClaim(CLAIM_ISSUED, null));
        pcsCase.setCounterClaims(new ArrayList<>(List.of(CounterClaimEntity.builder()
            .id(UUID.randomUUID())
            .rank(1)
            .status(CounterClaimState.PENDING_REVIEW)
            .claimSubmittedDate(LocalDateTime.of(2026, 2, 1, 12, 0))
            .build())));

        assertThat(labels(underTest.buildRelatesToList(pcsCase)))
            .containsExactly("Main claim - submitted 20 January 2026", "Other");
    }

    @Test
    void shouldLeaveOutUnsubmittedGenAppsAndResponses() {
        PcsCaseEntity pcsCase = caseWithMainClaim(mainClaim(CLAIM_ISSUED, null));
        pcsCase.setGenApps(new HashSet<>(Set.of(GenAppEntity.builder().id(UUID.randomUUID()).rank(1).build())));
        pcsCase.setDefendantResponses(new ArrayList<>(List.of(DefendantResponseEntity.builder().id(1).build())));

        assertThat(labels(underTest.buildRelatesToList(pcsCase)))
            .containsExactly("Main claim - submitted 20 January 2026", "Other");
    }

    @Test
    void shouldLeaveOutGenAppsNotIssued() {
        PcsCaseEntity pcsCase = caseWithMainClaim(mainClaim(CLAIM_ISSUED, null));
        pcsCase.setGenApps(new HashSet<>(Set.of(GenAppEntity.builder()
            .id(UUID.randomUUID())
            .rank(1)
            .state(GenAppState.PENDING_GEN_APP_ISSUED)
            .applicationSubmittedDate(LocalDateTime.of(2026, 3, 2, 12, 0))
            .build())));

        assertThat(labels(underTest.buildRelatesToList(pcsCase)))
            .containsExactly("Main claim - submitted 20 January 2026", "Other");
    }

    @Test
    void shouldShowDatesInUkTime() {
        // 23:30 UTC on 30 June is 00:30 BST on 1 July
        PcsCaseEntity pcsCase = caseWithMainClaim(mainClaim(LocalDateTime.of(2026, 6, 30, 23, 30), null));

        assertThat(labels(underTest.buildRelatesToList(pcsCase)).getFirst())
            .isEqualTo("Main claim - submitted 1 July 2026");
    }

    private static ClaimEntity mainClaim(LocalDateTime issued, LocalDateTime submitted) {
        return ClaimEntity.builder()
            .claimIssuedDate(issued)
            .claimSubmittedDate(submitted)
            .build();
    }

    private static PcsCaseEntity caseWithMainClaim(ClaimEntity mainClaim) {
        PcsCaseEntity pcsCase = PcsCaseEntity.builder().build();
        pcsCase.setClaims(new ArrayList<>(List.of(mainClaim)));
        return pcsCase;
    }

    private static List<String> labels(DynamicStringList list) {
        return list.getListItems().stream().map(DynamicStringListElement::getLabel).toList();
    }

    @ParameterizedTest
    @CsvSource(nullValues = "null", value = {
        "MAIN_CLAIM, MAIN_CLAIM",
        "GEN_APP:7a1b, GEN_APP",
        "COUNTERCLAIM:7a1b, COUNTERCLAIM",
        "RESPONSE:7a1b, RESPONSE",
        "OTHER, OTHER",
        "SOMETHING_ELSE, null",
        "null, null"
    })
    void shouldWorkOutTheKindFromTheCode(String code, TranslationRelatesToKind expected) {
        assertThat(TranslationRelatesToListService.kindOf(code)).isEqualTo(expected);
    }
}
