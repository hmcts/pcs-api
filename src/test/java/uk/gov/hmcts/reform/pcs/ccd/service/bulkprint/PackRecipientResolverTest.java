package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimMadeFor;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthCompletedBy;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.StatementOfTruthEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.DefendantResponseEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.form.DefenceCorrespondenceAddressResolver;
import uk.gov.hmcts.reform.pcs.ccd.service.form.RecipientAddressResolver;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.HmcHearingNoticeAddressResolver;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.HmcHearingNoticeAddressee;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PackRecipientResolverTest {

    private static final UUID CASE_ID = UUID.randomUUID();

    @Mock
    private PcsCaseRepository pcsCaseRepository;
    @Mock
    private ClaimPackSelector claimPackSelector;
    @Mock
    private DefencePackSelector defencePackSelector;
    @Mock
    private GenAppPackSelector genAppPackSelector;
    @Mock
    private HearingNoticePackSelector hearingNoticePackSelector;
    @Mock
    private HmcHearingNoticePackSelector hmcHearingNoticePackSelector;
    @Mock
    private HmcHearingNoticeAddressResolver hmcHearingNoticeAddressResolver;
    @Mock
    private RecipientAddressResolver recipientAddressResolver;
    @Mock
    private DefenceCorrespondenceAddressResolver defenceCorrespondenceAddressResolver;
    @Mock
    private AddressMapper addressMapper;

    @InjectMocks
    private PackRecipientResolver underTest;

    private final PcsCaseEntity pcsCase = PcsCaseEntity.builder().caseReference(1234567890123456L).build();
    private final PartyEntity claimant = PartyEntity.builder().id(UUID.randomUUID()).build();
    private final PartyEntity defendant = PartyEntity.builder().id(UUID.randomUUID()).build();
    private final DocumentEntity claimForm = DocumentEntity.builder().id(UUID.randomUUID()).build();
    private final DocumentEntity defenceForm = DocumentEntity.builder().id(UUID.randomUUID()).build();

    @Test
    @DisplayName("Returns no claim recipients when the case is not found")
    void shouldReturnNoClaimRecipientsWhenCaseNotFound() {
        when(pcsCaseRepository.findById(CASE_ID)).thenReturn(Optional.empty());

        assertThat(underTest.resolveClaimRecipients(CASE_ID)).isEmpty();
    }

    @Test
    @DisplayName("Resolves the claimant's name and own postal address for the claim pack")
    void shouldResolveClaimantNameAndAddress() {
        AddressEntity postalAddress = AddressEntity.builder().addressLine1("1 High Street").build();
        AddressUK addressUk = AddressUK.builder().addressLine1("1 High Street").build();
        when(pcsCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(pcsCase));
        when(claimPackSelector.findClaimPackCandidates(pcsCase))
            .thenReturn(List.of(new ClaimPackCandidate(PartyRole.CLAIMANT, claimant, List.of(claimForm))));
        when(recipientAddressResolver.resolveDisplayName(claimant)).thenReturn("Acme Ltd");
        when(recipientAddressResolver.resolvePostalAddress(claimant, PartyRole.CLAIMANT, pcsCase.getPropertyAddress()))
            .thenReturn(postalAddress);
        when(addressMapper.toAddressUK(postalAddress)).thenReturn(addressUk);

        List<ResolvedRecipient> resolved = underTest.resolveClaimRecipients(CASE_ID);

        assertThat(resolved).singleElement().satisfies(recipient -> {
            assertThat(recipient.recipient()).isEqualTo(claimant);
            assertThat(recipient.letterType()).isEqualTo(LetterType.CLAIMANT_CLAIM_PACK);
            assertThat(recipient.recipientName()).isEqualTo("Acme Ltd");
            assertThat(recipient.address()).isEqualTo(addressUk);
            assertThat(recipient.documents()).containsExactly(claimForm);
        });
    }

    @Test
    @DisplayName("Resolves a null address when the postal address cannot be resolved")
    void shouldResolveNullAddressWhenPostalAddressMissing() {
        when(pcsCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(pcsCase));
        when(claimPackSelector.findClaimPackCandidates(pcsCase))
            .thenReturn(List.of(new ClaimPackCandidate(PartyRole.CLAIMANT, claimant, List.of(claimForm))));
        when(recipientAddressResolver.resolveDisplayName(claimant)).thenReturn("Acme Ltd");
        when(recipientAddressResolver.resolvePostalAddress(claimant, PartyRole.CLAIMANT, pcsCase.getPropertyAddress()))
            .thenReturn(null);

        List<ResolvedRecipient> resolved = underTest.resolveClaimRecipients(CASE_ID);

        assertThat(resolved).singleElement().satisfies(recipient -> {
            assertThat(recipient.recipient()).isEqualTo(claimant);
            assertThat(recipient.address()).isNull();
        });
    }

    @Test
    @DisplayName("Resolves a defendant's defence pack via the correspondence address")
    void shouldResolveDefendantViaCorrespondenceAddress() {
        AddressUK addressUk = AddressUK.builder().addressLine1("42 Renters Way").build();
        when(pcsCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(pcsCase));
        when(defencePackSelector.findDefencePackCandidates(pcsCase))
            .thenReturn(List.of(new DefencePackCandidate(PartyRole.DEFENDANT, defendant, List.of(defenceForm))));
        when(recipientAddressResolver.resolveDisplayName(defendant)).thenReturn("Bob Tenant");
        when(defenceCorrespondenceAddressResolver.resolveCorrespondenceAddress(defendant, pcsCase.getPropertyAddress()))
            .thenReturn(addressUk);

        List<ResolvedRecipient> resolved = underTest.resolveDefenceRecipients(CASE_ID);

        assertThat(resolved).singleElement().satisfies(recipient -> {
            assertThat(recipient.recipient()).isEqualTo(defendant);
            assertThat(recipient.letterType()).isEqualTo(LetterType.DEFENCE_PACK);
            assertThat(recipient.recipientName()).isEqualTo("Bob Tenant");
            assertThat(recipient.address()).isEqualTo(addressUk);
        });
    }

    @Test
    @DisplayName("Posts a defence pack carrying a legal representative's defence form as DEF-01-IN1")
    void shouldUseLegalRepLetterTypeForLegalRepDefenceForm() {
        DocumentEntity lrDefenceForm = DocumentEntity.builder().id(UUID.randomUUID())
            .defendantResponse(response(StatementOfTruthCompletedBy.LEGAL_REPRESENTATIVE)).build();
        stubDefenceCandidate(List.of(lrDefenceForm));

        List<ResolvedRecipient> resolved = underTest.resolveDefenceRecipients(CASE_ID);

        assertThat(resolved).singleElement().satisfies(recipient -> {
            assertThat(recipient.letterType()).isEqualTo(LetterType.DEFENCE_PACK_LEGAL_REP);
            assertThat(recipient.letterType().getCode()).isEqualTo("DEF-01-IN1");
        });
    }

    @Test
    @DisplayName("Posts a late counterclaim from a legal representative's response as DEF-01-IN1")
    void shouldUseLegalRepLetterTypeForLegalRepCounterClaimForm() {
        PartyEntity respondingDefendant = PartyEntity.builder().id(UUID.randomUUID()).build();
        DefendantResponseEntity lrResponse = response(StatementOfTruthCompletedBy.LEGAL_REPRESENTATIVE);
        lrResponse.setParty(respondingDefendant);
        PcsCaseEntity caseWithResponse = PcsCaseEntity.builder().caseReference(1234567890123456L).build();
        caseWithResponse.getDefendantResponses().add(lrResponse);
        DocumentEntity counterClaimForm = DocumentEntity.builder().id(UUID.randomUUID())
            .counterClaim(CounterClaimEntity.builder().party(respondingDefendant).pcsCase(caseWithResponse).build())
            .build();
        stubDefenceCandidate(List.of(counterClaimForm));

        List<ResolvedRecipient> resolved = underTest.resolveDefenceRecipients(CASE_ID);

        assertThat(resolved).singleElement()
            .satisfies(recipient -> assertThat(recipient.letterType()).isEqualTo(LetterType.DEFENCE_PACK_LEGAL_REP));
    }

    @Test
    @DisplayName("Posts a pack mixing citizen and legal representative forms as DEF-01-IN1")
    void shouldUseLegalRepLetterTypeForMixedPack() {
        DocumentEntity citizenForm = DocumentEntity.builder().id(UUID.randomUUID())
            .defendantResponse(response(null)).build();
        DocumentEntity lrForm = DocumentEntity.builder().id(UUID.randomUUID())
            .defendantResponse(response(StatementOfTruthCompletedBy.LEGAL_REPRESENTATIVE)).build();
        stubDefenceCandidate(List.of(citizenForm, lrForm));

        assertThat(underTest.resolveDefenceRecipients(CASE_ID)).singleElement()
            .satisfies(recipient -> assertThat(recipient.letterType()).isEqualTo(LetterType.DEFENCE_PACK_LEGAL_REP));
    }

    @Test
    @DisplayName("Keeps DEF-01-IN0 for a citizen defence form")
    void shouldKeepDefenceLetterTypeForCitizenForm() {
        DocumentEntity citizenForm = DocumentEntity.builder().id(UUID.randomUUID())
            .defendantResponse(response(null)).build();
        stubDefenceCandidate(List.of(citizenForm));

        assertThat(underTest.resolveDefenceRecipients(CASE_ID)).singleElement()
            .satisfies(recipient -> assertThat(recipient.letterType()).isEqualTo(LetterType.DEFENCE_PACK));
    }

    @Test
    @DisplayName("Serves the counter-claim on the claimant using the claimant's own address")
    void shouldResolveClaimantForDefencePackViaOwnAddress() {
        AddressEntity postalAddress = AddressEntity.builder().addressLine1("1 Landlord Lane").build();
        AddressUK addressUk = AddressUK.builder().addressLine1("1 Landlord Lane").build();
        when(pcsCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(pcsCase));
        when(defencePackSelector.findDefencePackCandidates(pcsCase))
            .thenReturn(List.of(new DefencePackCandidate(PartyRole.CLAIMANT, claimant, List.of(defenceForm))));
        when(recipientAddressResolver.resolveDisplayName(claimant)).thenReturn("Acme Ltd");
        when(recipientAddressResolver.resolvePostalAddress(claimant, PartyRole.CLAIMANT, pcsCase.getPropertyAddress()))
            .thenReturn(postalAddress);
        when(addressMapper.toAddressUK(postalAddress)).thenReturn(addressUk);

        List<ResolvedRecipient> resolved = underTest.resolveDefenceRecipients(CASE_ID);

        assertThat(resolved).singleElement().satisfies(recipient ->
            assertThat(recipient.address()).isEqualTo(addressUk));
    }

    @Test
    @DisplayName("Resolves a gen-app pack with GEN_APP_PACK and the party's correspondence address")
    void shouldResolveGenAppRecipientWithGenAppLetterType() {
        AddressUK addressUk = AddressUK.builder().addressLine1("42 Renters Way").build();
        when(pcsCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(pcsCase));
        when(genAppPackSelector.findGenAppPackCandidates(pcsCase))
            .thenReturn(List.of(new GenAppPackCandidate(PartyRole.DEFENDANT, defendant, List.of(defenceForm))));
        when(recipientAddressResolver.resolveDisplayName(defendant)).thenReturn("Bob Tenant");
        when(defenceCorrespondenceAddressResolver.resolveCorrespondenceAddress(defendant, pcsCase.getPropertyAddress()))
            .thenReturn(addressUk);

        List<ResolvedRecipient> resolved = underTest.resolveGenAppRecipients(CASE_ID);

        assertThat(resolved).singleElement().satisfies(recipient -> {
            assertThat(recipient.recipient()).isEqualTo(defendant);
            assertThat(recipient.letterType()).isEqualTo(LetterType.GEN_APP_PACK);
            assertThat(recipient.recipientName()).isEqualTo("Bob Tenant");
            assertThat(recipient.address()).isEqualTo(addressUk);
            assertThat(recipient.documents()).containsExactly(defenceForm);
        });
    }

    @Test
    @DisplayName("Resolves a hearing notice with HEARING_NOTICE_PACK and the recipient's correspondence address")
    void shouldResolveHearingNoticeRecipients() {
        DocumentEntity notice = DocumentEntity.builder().id(UUID.randomUUID()).build();
        AddressUK defendantAddress = AddressUK.builder().addressLine1("42 Renters Way").build();
        AddressEntity claimantAddressEntity = AddressEntity.builder().addressLine1("1 Landlord Road").build();
        AddressUK claimantAddress = AddressUK.builder().addressLine1("1 Landlord Road").build();
        when(pcsCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(pcsCase));
        when(hearingNoticePackSelector.findHearingNoticePackCandidates(pcsCase)).thenReturn(List.of(
            new HearingNoticePackCandidate(PartyRole.DEFENDANT, defendant, List.of(notice)),
            new HearingNoticePackCandidate(PartyRole.CLAIMANT, claimant, List.of(notice))));
        when(recipientAddressResolver.resolveDisplayName(defendant)).thenReturn("Bob Tenant");
        when(defenceCorrespondenceAddressResolver.resolveCorrespondenceAddress(defendant, pcsCase.getPropertyAddress()))
            .thenReturn(defendantAddress);
        when(recipientAddressResolver.resolvePostalAddress(claimant, PartyRole.CLAIMANT, pcsCase.getPropertyAddress()))
            .thenReturn(claimantAddressEntity);
        when(addressMapper.toAddressUK(claimantAddressEntity)).thenReturn(claimantAddress);

        List<ResolvedRecipient> resolved = underTest.resolveHearingNoticeRecipients(CASE_ID);

        assertThat(resolved).extracting(ResolvedRecipient::letterType)
            .containsOnly(LetterType.HEARING_NOTICE_PACK);
        assertThat(LetterType.HEARING_NOTICE_PACK.getCode()).isEqualTo("HRG-00-IN0");
        assertThat(resolved).extracting(ResolvedRecipient::address).containsExactly(defendantAddress, claimantAddress);
        assertThat(resolved.getFirst().recipientName()).isEqualTo("Bob Tenant");
        assertThat(resolved.getFirst().documents()).containsExactly(notice);
        when(pcsCaseRepository.findById(CASE_ID)).thenReturn(Optional.empty());
        assertThat(underTest.resolveHearingNoticeRecipients(CASE_ID)).isEmpty();
    }

    @Test
    void shouldAddressAnHmcHearingNoticeToThePartysLitigationFriend() {
        ClaimEntity claim = ClaimEntity.builder().build();
        PcsCaseEntity hmcCase = PcsCaseEntity.builder().caseReference(1234567890123456L).claims(List.of(claim))
            .build();
        DocumentEntity notice = DocumentEntity.builder().id(UUID.randomUUID()).build();
        AddressUK friendAddress = AddressUK.builder().addressLine1("5 Friend Close").build();
        when(pcsCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(hmcCase));
        when(hmcHearingNoticePackSelector.findHearingNoticePackCandidates(hmcCase)).thenReturn(List.of(
            new HearingNoticePackCandidate(PartyRole.DEFENDANT, defendant, List.of(notice))));
        when(hmcHearingNoticeAddressResolver.resolveAddressee(hmcCase, claim, defendant, false, false))
            .thenReturn(new HmcHearingNoticeAddressee("Bob Tenant", "Lisa Friend", friendAddress, "Lisa Friend",
                null));

        List<ResolvedRecipient> resolved = underTest.resolveHmcHearingNoticeRecipients(CASE_ID);

        assertThat(resolved).singleElement().satisfies(recipient -> {
            assertThat(recipient.recipient()).isEqualTo(defendant);
            assertThat(recipient.letterType()).isEqualTo(LetterType.HEARING_NOTICE_PACK);
            assertThat(recipient.documents()).containsExactly(notice);
            assertThat(recipient.recipientName()).isEqualTo("Lisa Friend");
            assertThat(recipient.address()).isEqualTo(friendAddress);
        });
    }

    @Test
    void shouldAddressAnHmcHearingNoticeToThePartyFoundByCaseReferenceInEnglish() {
        ClaimEntity claim = ClaimEntity.builder().build();
        PcsCaseEntity hmcCase = PcsCaseEntity.builder().caseReference(1234567890123456L).claims(List.of(claim))
            .build();
        DocumentEntity notice = DocumentEntity.builder().id(UUID.randomUUID()).build();
        AddressUK claimantAddress = AddressUK.builder().addressLine1("1 Landlord Road").build();
        when(pcsCaseRepository.findByCaseReference(1234567890123456L)).thenReturn(Optional.of(hmcCase));
        when(hmcHearingNoticePackSelector.findHearingNoticePackCandidates(hmcCase)).thenReturn(List.of(
            new HearingNoticePackCandidate(PartyRole.CLAIMANT, claimant, List.of(notice))));
        when(hmcHearingNoticeAddressResolver.resolveAddressee(hmcCase, claim, claimant, true, false))
            .thenReturn(new HmcHearingNoticeAddressee("Tom Landlord", null, claimantAddress, "Tom Landlord",
                null));

        List<ResolvedRecipient> resolved = underTest.resolveHmcHearingNoticeRecipients(1234567890123456L);

        assertThat(resolved).singleElement().satisfies(recipient -> {
            assertThat(recipient.recipientName()).isEqualTo("Tom Landlord");
            assertThat(recipient.address()).isEqualTo(claimantAddress);
        });
        // The address page is the same for English and Welsh notices
        verify(hmcHearingNoticeAddressResolver).resolveAddressee(hmcCase, claim, claimant, true, false);
    }

    @Test
    void shouldReturnNoHmcHearingNoticeRecipientsWhenTheCaseIsNotFound() {
        when(pcsCaseRepository.findById(CASE_ID)).thenReturn(Optional.empty());
        when(pcsCaseRepository.findByCaseReference(1234567890123456L)).thenReturn(Optional.empty());

        assertThat(underTest.resolveHmcHearingNoticeRecipients(CASE_ID)).isEmpty();
        assertThat(underTest.resolveHmcHearingNoticeRecipients(1234567890123456L)).isEmpty();
    }

    @Test
    @DisplayName("Returns no gen-app recipients when the case is not found")
    void shouldReturnNoGenAppRecipientsWhenCaseNotFound() {
        when(pcsCaseRepository.findById(CASE_ID)).thenReturn(Optional.empty());

        assertThat(underTest.resolveGenAppRecipients(CASE_ID)).isEmpty();
    }

    @Test
    @DisplayName("Posts a Wales defendant's claim pack as CPD-01-IN4 with its documents in order")
    void shouldSendTheWelshDefendantClaimPackOnAWalesCase() {
        DocumentEntity englishPin = DocumentEntity.builder().id(UUID.randomUUID()).build();
        DocumentEntity welshPin = DocumentEntity.builder().id(UUID.randomUUID()).build();
        PcsCaseEntity walesCase = caseIn(LegislativeCountry.WALES);
        stubClaimCandidate(walesCase,
            new ClaimPackCandidate(PartyRole.DEFENDANT, defendant, List.of(englishPin, welshPin, claimForm), true));

        List<ResolvedRecipient> resolved = underTest.resolveClaimRecipients(CASE_ID);

        assertThat(resolved).singleElement().satisfies(recipient -> {
            assertThat(recipient.letterType()).isEqualTo(LetterType.DEFENDANT_CLAIM_PACK_WELSH);
            assertThat(recipient.letterType().getCode()).isEqualTo("CPD-01-IN4");
            assertThat(recipient.documents()).containsExactly(englishPin, welshPin, claimForm);
        });
    }

    @ParameterizedTest
    @NullSource
    @EnumSource(LegislativeCountry.class)
    @DisplayName("Posts a defendant's English-only claim pack as CPD-01-IN1, on a Wales case too")
    void shouldSendTheEnglishDefendantClaimPack(LegislativeCountry country) {
        DocumentEntity englishPin = DocumentEntity.builder().id(UUID.randomUUID()).build();
        PcsCaseEntity otherCase = caseIn(country);
        stubClaimCandidate(otherCase,
            new ClaimPackCandidate(PartyRole.DEFENDANT, defendant, List.of(englishPin, claimForm)));

        List<ResolvedRecipient> resolved = underTest.resolveClaimRecipients(CASE_ID);

        assertThat(resolved).singleElement().satisfies(recipient -> {
            assertThat(recipient.letterType()).isEqualTo(LetterType.DEFENDANT_CLAIM_PACK);
            assertThat(recipient.letterType().getCode()).isEqualTo("CPD-01-IN1");
            assertThat(recipient.documents()).containsExactly(englishPin, claimForm);
        });
    }

    @Test
    @DisplayName("Addresses a client claimant's coversheet to the firm when its name is stored")
    void shouldUseTheFirmNameForAClientClaimantCoversheet() {
        ClaimEntity claim = ClaimEntity.builder()
            .claimMadeFor(ClaimMadeFor.A_CLIENT)
            .legalRepOrganisationName("Smith & Co Solicitors")
            .claimParties(List.of(
                ClaimPartyEntity.builder().party(claimant).role(PartyRole.CLAIMANT).rank(1).build()))
            .build();
        PcsCaseEntity clientCase = PcsCaseEntity.builder()
            .caseReference(1234567890123456L).claims(new ArrayList<>(List.of(claim))).build();
        when(pcsCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(clientCase));
        when(claimPackSelector.findClaimPackCandidates(clientCase))
            .thenReturn(List.of(new ClaimPackCandidate(PartyRole.CLAIMANT, claimant, List.of(claimForm))));
        when(recipientAddressResolver.resolveDisplayName(claimant)).thenReturn("Jo Smith");

        assertThat(underTest.resolveClaimRecipients(CASE_ID)).singleElement()
            .satisfies(recipient -> assertThat(recipient.recipientName()).isEqualTo("Smith & Co Solicitors"));
    }

    @Test
    @DisplayName("Keeps CPC-01-IN0 for the claimant's claim pack on a Wales case")
    void shouldKeepTheClaimantClaimPackOnAWalesCase() {
        PcsCaseEntity walesCase = caseIn(LegislativeCountry.WALES);
        stubClaimCandidate(walesCase, new ClaimPackCandidate(PartyRole.CLAIMANT, claimant, List.of(claimForm)));

        List<ResolvedRecipient> resolved = underTest.resolveClaimRecipients(CASE_ID);

        assertThat(resolved).singleElement().satisfies(recipient -> {
            assertThat(recipient.letterType()).isEqualTo(LetterType.CLAIMANT_CLAIM_PACK);
            assertThat(recipient.letterType().getCode()).isEqualTo("CPC-01-IN0");
            assertThat(recipient.documents()).containsExactly(claimForm);
        });
    }

    private static PcsCaseEntity caseIn(LegislativeCountry country) {
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().caseReference(1234567890123456L).build();
        pcsCaseEntity.setLegislativeCountry(country);
        return pcsCaseEntity;
    }

    private void stubClaimCandidate(PcsCaseEntity pcsCaseEntity, ClaimPackCandidate candidate) {
        AddressEntity postalAddress = AddressEntity.builder().addressLine1("1 High Street").build();
        AddressUK addressUk = AddressUK.builder().addressLine1("1 High Street").build();
        PartyEntity party = candidate.party();
        when(pcsCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(pcsCaseEntity));
        when(claimPackSelector.findClaimPackCandidates(pcsCaseEntity)).thenReturn(List.of(candidate));
        when(recipientAddressResolver.resolveDisplayName(party)).thenReturn("Recipient Name");
        when(recipientAddressResolver.resolvePostalAddress(party, candidate.recipientType(),
                                                           pcsCaseEntity.getPropertyAddress()))
            .thenReturn(postalAddress);
        when(addressMapper.toAddressUK(postalAddress)).thenReturn(addressUk);
    }

    private void stubDefenceCandidate(List<DocumentEntity> documents) {
        when(pcsCaseRepository.findById(CASE_ID)).thenReturn(Optional.of(pcsCase));
        when(defencePackSelector.findDefencePackCandidates(pcsCase))
            .thenReturn(List.of(new DefencePackCandidate(PartyRole.DEFENDANT, defendant, documents)));
    }

    private static DefendantResponseEntity response(StatementOfTruthCompletedBy completedBy) {
        return DefendantResponseEntity.builder()
            .statementOfTruth(StatementOfTruthEntity.builder().completedBy(completedBy).build())
            .build();
    }
}
