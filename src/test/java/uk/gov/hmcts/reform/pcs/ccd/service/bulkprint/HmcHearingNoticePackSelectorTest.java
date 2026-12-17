package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ClaimActivityStatus;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ClaimActivityType;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.PackDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.PackDocumentRef;
import uk.gov.hmcts.reform.pcs.ccd.entity.CasePartyFlagEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimActivityLogEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.FlagRefDataEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.PlannedHearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.ClaimPartyOrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ContactPreferencesEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimActivityLogRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PlannedHearingRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseFlagService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class HmcHearingNoticePackSelectorTest {

    private static final UUID CASE_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-07T12:00:00Z");

    @Mock
    private ClaimActivityLogRepository claimActivityLogRepository;
    @Mock
    private PlannedHearingRepository plannedHearingRepository;
    @Mock
    private FeatureToggleService featureToggleService;

    private final List<ClaimActivityLogEntity> activityLog = new ArrayList<>();
    private final Map<HearingEntity, PlannedHearingEntity> plannedHearings = new IdentityHashMap<>();
    private final PartyEntity claimant = party();
    private final PartyEntity defendant = party();
    private final PartyEntity coDefendant = party();
    private ClaimEntity claim;
    private PcsCaseEntity pcsCase;
    private HmcHearingNoticePackSelector underTest;

    @BeforeEach
    void setUp() {
        lenient().when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)).thenReturn(false);
        lenient().when(claimActivityLogRepository.findAllByPcsCase_Id(CASE_ID)).thenReturn(activityLog);
        lenient().when(plannedHearingRepository.findFirstByHearingOrderByPcsPlannedHearingVersionDesc(
            any(HearingEntity.class)))
            .thenAnswer(call -> Optional.ofNullable(plannedHearings.get(call.getArgument(0))));
        underTest = new HmcHearingNoticePackSelector(claimActivityLogRepository, plannedHearingRepository,
            new SentPackDocuments(new ObjectMapper()),
            new PackSkipRules(featureToggleService, new CaseFlagService(null, null, null, null, null),
                Clock.fixed(NOW, ZoneId.of("UTC")), Duration.ofHours(24)));

        claim = ClaimEntity.builder().claimParties(new ArrayList<>(List.of(
            ClaimPartyEntity.builder().party(claimant).role(PartyRole.CLAIMANT).rank(1).build(),
            ClaimPartyEntity.builder().party(defendant).role(PartyRole.DEFENDANT).rank(1).build(),
            ClaimPartyEntity.builder().party(coDefendant).role(PartyRole.DEFENDANT).rank(2).build()))).build();
        pcsCase = PcsCaseEntity.builder().id(CASE_ID).caseReference(1234567890123456L)
            .claims(List.of(claim)).build();
    }

    @Test
    void shouldPostEachPartyTheirOwnNoticeAsASeparateLetter() {
        HearingEntity hearing = hmcHearing(1, 1);
        DocumentEntity claimantNotice = notice(hearing, claimant, "Hearing Notice 1 - Claimant.pdf", 1);
        DocumentEntity defendantNotice = notice(hearing, defendant, "Hearing Notice 1 Welsh - Defendant 1.pdf", 1);

        List<HearingNoticePackCandidate> candidates = underTest.findHearingNoticePackCandidates(pcsCase);

        assertThat(candidates).extracting(HearingNoticePackCandidate::recipient)
            .containsExactlyInAnyOrder(claimant, defendant);
        assertThat(candidates).filteredOn(candidate -> candidate.recipient() == defendant).singleElement()
            .satisfies(candidate -> {
                assertThat(candidate.role()).isEqualTo(PartyRole.DEFENDANT);
                assertThat(candidate.documents()).containsExactly(defendantNotice);
            });
        assertThat(candidates).filteredOn(candidate -> candidate.recipient() == claimant).singleElement()
            .satisfies(candidate -> {
                assertThat(candidate.role()).isEqualTo(PartyRole.CLAIMANT);
                assertThat(candidate.documents()).containsExactly(claimantNotice);
            });
    }

    @Test
    void shouldPostOnlyTheNoticesOfAWithoutNoticeHearingsSelectedParties() {
        // Generation makes notices only for the parties a without-notice hearing names; the others get none
        HearingEntity hearing = hmcHearing(1, 1);
        hearing.setIsWithoutNotice(VerticalYesNo.YES);
        DocumentEntity selectedNotice = notice(hearing, defendant, "Hearing Notice 1 - Defendant 1.pdf", 1);

        assertThat(underTest.findHearingNoticePackCandidates(pcsCase)).singleElement()
            .satisfies(candidate -> {
                assertThat(candidate.recipient()).isEqualTo(defendant);
                assertThat(candidate.documents()).containsExactly(selectedNotice);
            });
    }

    @Test
    void shouldNeverPostTheSameNoticeTwice() {
        DocumentEntity posted = notice(hmcHearing(1, 1), defendant, "Hearing Notice 1 - Defendant 1.pdf", 1);
        activityLog.add(sent(defendant, posted));

        assertThat(underTest.findHearingNoticePackCandidates(pcsCase)).isEmpty();
    }

    @Test
    void shouldPostOnlyTheNoticeForTheHearingsCurrentNoticeNumber() {
        HearingEntity hearing = hmcHearing(1, 2);
        notice(hearing, defendant, "Hearing Notice 1 - Defendant 1.pdf", 1);

        assertThat(underTest.findHearingNoticePackCandidates(pcsCase)).isEmpty();

        DocumentEntity replacement = notice(hearing, defendant, "Hearing Notice 2 - Defendant 1.pdf", 2);
        assertThat(underTest.findHearingNoticePackCandidates(pcsCase)).singleElement()
            .satisfies(candidate -> assertThat(candidate.documents()).containsExactly(replacement));
    }

    @Test
    void shouldPostTheLatestNoticeWhenANoticeNumberWasGeneratedMoreThanOnce() {
        HearingEntity hearing = hmcHearing(1, 1);
        notice(hearing, defendant, "Hearing Notice 1 - Defendant 1.pdf", 1);
        DocumentEntity regenerated = notice(hearing, defendant, "Hearing Notice 1 - Defendant 1.pdf", 2);

        assertThat(underTest.findHearingNoticePackCandidates(pcsCase)).singleElement()
            .satisfies(candidate -> assertThat(candidate.documents()).containsExactly(regenerated));
    }

    @Test
    void shouldPostTheLatestNoticeWhicheverOrderTheNoticesAreFoundIn() {
        HearingEntity hearing = hmcHearing(1, 1);
        DocumentEntity regenerated = notice(hearing, defendant, "Hearing Notice 1 - Defendant 1.pdf", 2);
        notice(hearing, defendant, "Hearing Notice 1 - Defendant 1.pdf", 1);

        assertThat(underTest.findHearingNoticePackCandidates(pcsCase)).singleElement()
            .satisfies(candidate -> assertThat(candidate.documents()).containsExactly(regenerated));
    }

    @Test
    void shouldPostNothingForAHearingThatIsNoLongerListedOrFixed() {
        HearingEntity cancelled = hmcHearing(1, 1);
        cancelled.setHmcHearingStatus("CANCELLED");
        notice(cancelled, defendant, "Hearing Notice 1 - Defendant 1.pdf", 1);
        HearingEntity draft = hmcHearing(2, 1);
        plannedHearings.get(draft).setListingStatusKey("DRAFT");
        notice(draft, defendant, "Hearing Notice 1 - Defendant 1.pdf", 1);
        HearingEntity noPlannedVersion = hmcHearing(3, 1);
        plannedHearings.remove(noPlannedVersion);
        notice(noPlannedVersion, defendant, "Hearing Notice 1 - Defendant 1.pdf", 1);

        assertThat(underTest.findHearingNoticePackCandidates(pcsCase)).isEmpty();
    }

    @Test
    void shouldLeavePcsHearingNoticesToThePcsSelector() {
        HearingEntity pcsHearing = hmcHearing(1, 1);
        pcsHearing.setHmcHearingId(null);
        notice(pcsHearing, defendant, "Hearing Notice 1 - Defendant 1.pdf", 1);

        assertThat(underTest.findHearingNoticePackCandidates(pcsCase)).isEmpty();
    }

    @Test
    void shouldPostNothingWhoseNoticeNumberCannotBeReadOrThatIsNotANoticeOfHearing() {
        HearingEntity hearing = hmcHearing(1, 1);
        notice(hearing, defendant, "Notice of hearing 1 - Defendant 1.pdf", 1);
        notice(hearing, coDefendant, null, 1);
        notice(hearing, claimant, "Hearing Notice 1 - Claimant.pdf", 1).setType(DocumentType.HEARING_CHANGE_NOTICE);
        DocumentEntity noParty = notice(hearing, defendant, "Hearing Notice 1.pdf", 1);
        noParty.setParty(null);
        DocumentEntity noHearing = notice(hearing, defendant, "Hearing Notice 1.pdf", 1);
        noHearing.setHearing(null);

        assertThat(underTest.findHearingNoticePackCandidates(pcsCase)).isEmpty();
    }

    @Test
    void shouldLeaveOutAnyPartyWithALegalRepresentativeClaimantOrDefendant() {
        HearingEntity hearing = hmcHearing(1, 1);
        represent(claimant);
        represent(defendant);
        notice(hearing, claimant, "Hearing Notice 1 - Claimant.pdf", 1);
        notice(hearing, defendant, "Hearing Notice 1 - Defendant 1.pdf", 1);
        DocumentEntity postable = notice(hearing, coDefendant, "Hearing Notice 1 - Defendant 2.pdf", 1);

        assertThat(underTest.findHearingNoticePackCandidates(pcsCase)).singleElement()
            .satisfies(candidate -> assertThat(candidate.documents()).containsExactly(postable));
    }

    @Test
    void shouldLeaveOutPartiesWhoDoNotWantPostOrAreNoLongerOnTheClaim() {
        HearingEntity hearing = hmcHearing(1, 1);
        PartyEntity noPost = addDefendant(3);
        noPost.setContactPreferences(ContactPreferencesEntity.builder().contactByPost(VerticalYesNo.NO).build());
        PartyEntity removed = addDefendant(4);
        removed.setRemoved(true);
        PartyEntity stranger = party();
        notice(hearing, noPost, "Hearing Notice 1 - Defendant 3.pdf", 1);
        notice(hearing, removed, "Hearing Notice 1 - Defendant 4.pdf", 1);
        notice(hearing, stranger, "Hearing Notice 1 - Someone.pdf", 1);
        DocumentEntity postable = notice(hearing, coDefendant, "Hearing Notice 1 - Defendant 2.pdf", 1);

        assertThat(underTest.findHearingNoticePackCandidates(pcsCase)).singleElement()
            .satisfies(candidate -> assertThat(candidate.documents()).containsExactly(postable));
    }

    @Test
    void shouldLeaveOutAPartyWhoNeedsDocumentsInAnAlternativeFormat() {
        final HearingEntity hearing = hmcHearing(1, 1);
        CasePartyFlagEntity largePrint = new CasePartyFlagEntity();
        largePrint.setDefaultStatus("Active");
        largePrint.setFlagRefData(FlagRefDataEntity.builder().flagCode("RA0010").build());
        defendant.getDefendantFlags().add(largePrint);
        notice(hearing, defendant, "Hearing Notice 1 - Defendant 1.pdf", 1);
        DocumentEntity postable = notice(hearing, coDefendant, "Hearing Notice 1 - Defendant 2.pdf", 1);

        assertThat(underTest.findHearingNoticePackCandidates(pcsCase)).singleElement()
            .satisfies(candidate -> assertThat(candidate.documents()).containsExactly(postable));
    }

    @Test
    void shouldLeaveOutClaimantsWhenTheyAreExcludedFromEveryPack() {
        lenient().when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)).thenReturn(true);
        HearingEntity hearing = hmcHearing(1, 1);
        notice(hearing, claimant, "Hearing Notice 1 - Claimant.pdf", 1);
        notice(hearing, defendant, "Hearing Notice 1 - Defendant 1.pdf", 1);

        assertThat(underTest.findHearingNoticePackCandidates(pcsCase))
            .extracting(HearingNoticePackCandidate::recipient).containsExactly(defendant);
    }

    @Test
    void shouldPostWelshNoticesRatherThanHoldThemBackForTranslation() {
        DocumentEntity welsh = notice(hmcHearing(1, 1), defendant, "Hearing Notice 1 Welsh - Defendant 1.pdf", 1);
        claim.setLanguageUsed(LanguageUsed.WELSH);

        assertThat(underTest.findHearingNoticePackCandidates(pcsCase)).singleElement()
            .satisfies(candidate -> assertThat(candidate.documents()).containsExactly(welsh));
    }

    @Test
    void shouldPostNothingForACaseWithoutAClaimOrNotices() {
        assertThat(underTest.findHearingNoticePackCandidates(pcsCase)).isEmpty();
        assertThat(underTest.findHearingNoticePackCandidates(
            PcsCaseEntity.builder().id(CASE_ID).claims(List.of()).build())).isEmpty();
    }

    private PartyEntity addDefendant(int rank) {
        PartyEntity added = party();
        claim.getClaimParties().add(
            ClaimPartyEntity.builder().party(added).role(PartyRole.DEFENDANT).rank(rank).build());
        return added;
    }

    private static void represent(PartyEntity party) {
        party.setClaimPartyOrganisationList(
            List.of(ClaimPartyOrganisationEntity.builder().active(YesOrNo.YES).build()));
    }

    private HearingEntity hmcHearing(int id, int noticeNumber) {
        HearingEntity hearing = HearingEntity.builder().id(id).hmcHearingId("200000000" + id)
            .hmcHearingStatus("LISTED").noticeNumber(noticeNumber).build();
        plannedHearings.put(hearing, PlannedHearingEntity.builder().hearing(hearing).listingStatusKey("FIXED").build());
        return hearing;
    }

    private DocumentEntity notice(HearingEntity hearing, PartyEntity party, String fileName, int createdSecond) {
        DocumentEntity notice = DocumentEntity.builder().id(UUID.randomUUID()).type(DocumentType.NOTICE_OF_HEARING)
            .party(party).hearing(hearing).fileName(fileName).submittedDate(NOW.minusSeconds(100 - createdSecond))
            .build();
        pcsCase.getDocuments().add(notice);
        return notice;
    }

    private static ClaimActivityLogEntity sent(PartyEntity party, DocumentEntity document) {
        try {
            String details = new ObjectMapper().writeValueAsString(PackDetails.sent(LetterType.HEARING_NOTICE_PACK,
                List.of(new PackDocumentRef(document.getId(), document.getType(), null, true)), UUID.randomUUID()));
            return ClaimActivityLogEntity.builder().party(party).details(details)
                .activityType(ClaimActivityType.PACK_SENT).status(ClaimActivityStatus.SUCCESS).build();
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static PartyEntity party() {
        return PartyEntity.builder().id(UUID.randomUUID()).build();
    }
}
