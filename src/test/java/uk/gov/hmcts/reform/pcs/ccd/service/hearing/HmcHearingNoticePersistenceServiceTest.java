package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ActivityDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.HearingNoticeIssuedDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.CasePartyFlagEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingNoticePartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingRequirementsEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.PlannedHearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.PlannedHearingScheduleEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.ClaimPartyContactDetailsEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.ClaimPartyOrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.OrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.model.HmcHearingNoticeTaskData;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimActivityLogRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.HearingRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.HearingRequirementsRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PlannedHearingRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.legalrepresentative.ClaimPartyContactDetailsRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseFlagService;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseReferenceFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimActivityLogService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentNameService;
import uk.gov.hmcts.reform.pcs.ccd.service.form.DefenceCorrespondenceAddressResolver;
import uk.gov.hmcts.reform.pcs.ccd.service.form.RecipientAddressResolver;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.document.model.hearingnotice.HmcHearingNoticeDay;
import uk.gov.hmcts.reform.pcs.document.model.hearingnotice.HmcHearingNoticePayload;
import uk.gov.hmcts.reform.pcs.location.model.CourtVenue;
import uk.gov.hmcts.reform.pcs.location.service.LocationReferenceService;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.config.ClockConfiguration.UK_ZONE_ID;

@ExtendWith(MockitoExtension.class)
class HmcHearingNoticePersistenceServiceTest {

    private static final long CASE_REFERENCE = 1234567890123456L;
    private static final UUID CASE_ID = UUID.fromString("5b9e5c1e-0d5a-4c7f-9a1e-3f2b8c6d7e01");
    private static final String HMC_HEARING_ID = "2000000123";
    private static final int REQUEST_VERSION = 2;
    private static final String HEARING_TYPE_KEY = "AAA3-FPH";
    private static final String CARDIFF_EPIMS = "20262";
    private static final String NEWPORT_EPIMS = "101959";
    private static final UUID DOCUMENT_ID = UUID.fromString("0f0e0d0c-0000-1111-2222-333344445555");
    private static final HmcHearingNoticeTaskData TASK = HmcHearingNoticeTaskData.builder()
        .caseReference(CASE_REFERENCE).hmcHearingId(HMC_HEARING_ID).requestVersion(REQUEST_VERSION).build();
    // 7 December 2026, 10am UK time
    private static final Clock UK_CLOCK = Clock.fixed(Instant.parse("2026-12-07T10:00:00Z"), UK_ZONE_ID);

    @Mock
    private HearingRepository hearingRepository;
    @Mock
    private HearingRequirementsRepository hearingRequirementsRepository;
    @Mock
    private PlannedHearingRepository plannedHearingRepository;
    @Mock
    private ClaimPartyContactDetailsRepository claimPartyContactDetailsRepository;
    @Mock
    private LocationReferenceService locationReferenceService;
    @Mock
    private DocumentImportService documentImportService;
    @Mock
    private DocumentNameService documentNameService;
    @Mock
    private ClaimActivityLogService claimActivityLogService;
    @Mock
    private ClaimActivityLogRepository claimActivityLogRepository;
    @Mock
    private CaseFlagService caseFlagService;
    @Mock
    private DefenceCorrespondenceAddressResolver defenceCorrespondenceAddressResolver;
    @Mock
    private AddressMapper addressMapper;

    private HmcHearingNoticePersistenceService underTest;

    private final PartyEntity claimant = party("Tom", "Landlord");
    private final PartyEntity defendant1 = party("Ann", "Tenant");
    private final PartyEntity defendant2 = party("Bob", "Tenant");
    private final AddressUK claimantAddress = AddressUK.builder().addressLine1("1 Landlord Lane")
        .postTown("Cardiff").postCode("CF10 1AA").build();
    private final AddressUK defendantAddress = AddressUK.builder().addressLine1("2 Renters Way")
        .addressLine2("Flat 3").postTown("Cardiff").county("South Glamorgan").postCode("CF10 2BB").build();
    private final List<ClaimPartyEntity> claimParties = new ArrayList<>();
    private PcsCaseEntity pcsCase;
    private ClaimEntity claim;
    private HearingEntity hearing;
    private HearingRequirementsEntity requirements;
    private PlannedHearingEntity plannedHearing;

    @BeforeEach
    void setUp() {
        RecipientAddressResolver recipientAddressResolver = new RecipientAddressResolver();
        HmcHearingNoticeAddressResolver addressResolver = new HmcHearingNoticeAddressResolver(
            claimPartyContactDetailsRepository, recipientAddressResolver, defenceCorrespondenceAddressResolver,
            addressMapper);
        underTest = new HmcHearingNoticePersistenceService(hearingRepository, hearingRequirementsRepository,
            plannedHearingRepository, locationReferenceService, documentImportService, documentNameService,
            claimActivityLogService, claimActivityLogRepository, caseFlagService, new CaseReferenceFormatter(),
            recipientAddressResolver, addressResolver, new DurationFormatter(), UK_CLOCK);

        claimParties.add(claimParty(claimant, PartyRole.CLAIMANT, 1));
        claimParties.add(claimParty(defendant1, PartyRole.DEFENDANT, 1));
        claim = ClaimEntity.builder().claimParties(claimParties).build();
        AddressEntity claimantAddressEntity = AddressEntity.builder().addressLine1("1 Landlord Lane").build();
        claimant.setAddress(claimantAddressEntity);
        pcsCase = PcsCaseEntity.builder().id(CASE_ID).caseReference(CASE_REFERENCE).claims(List.of(claim))
            .documents(new ArrayList<>()).build();
        hearing = HearingEntity.builder().pcsCase(pcsCase).hmcHearingId(HMC_HEARING_ID).hmcHearingStatus("LISTED")
            .build();
        requirements = HearingRequirementsEntity.builder().hearing(hearing).hmcHearingRequestVersion(REQUEST_VERSION)
            .hearingTypeKey(HEARING_TYPE_KEY).hearingPriorityKey("Standard")
            .hearingChannelKeys(List.of("INTER")).build();
        plannedHearing = PlannedHearingEntity.builder().hearing(hearing).listingStatusKey("FIXED").build();
        plannedHearing.addDays(List.of(
            // 1 July 2026, 9am-10:15am UTC: 10am-11:15am BST
            day(LocalDateTime.of(2026, 7, 1, 9, 0), 75, CARDIFF_EPIMS),
            day(LocalDateTime.of(2026, 7, 2, 13, 30), 120, NEWPORT_EPIMS)));

        lenient().when(hearingRepository.findByHmcHearingId(HMC_HEARING_ID)).thenReturn(Optional.of(hearing));
        lenient().when(hearingRequirementsRepository.findFirstByHearingOrderByHmcHearingRequestVersionDesc(hearing))
            .thenReturn(Optional.of(requirements));
        lenient().when(plannedHearingRepository.findFirstByHearingOrderByPcsPlannedHearingVersionDesc(hearing))
            .thenReturn(Optional.of(plannedHearing));
        lenient().when(hearingRepository.findHearingTypeLabel(HEARING_TYPE_KEY))
            .thenReturn(Optional.of("First Possession Hearing"));
        lenient().when(hearingRepository.findHearingChannelLabel("INTER")).thenReturn(Optional.of("In Person"));
        List<CourtVenue> venues = List.of(
            venue(CARDIFF_EPIMS, "Cardiff Civil and Family Justice Centre", "Cardiff CJC", "2 Park Street",
                "CF10 1ET"),
            venue(NEWPORT_EPIMS, "Newport (South Wales) County Court", "Newport CC", "Clarence House",
                "NP19 7AA"));
        lenient().when(locationReferenceService.getCourtVenues(anyList())).thenReturn(venues);
        lenient().when(documentNameService.appendPartyPostfix(anyString(), eq(claim), any()))
            .thenAnswer(invocation -> invocation.getArgument(0) + " - " + label(invocation.getArgument(2)));
        lenient().when(addressMapper.toAddressUK(claimantAddressEntity)).thenReturn(claimantAddress);
        lenient().when(defenceCorrespondenceAddressResolver.resolveCorrespondenceAddress(any(), any()))
            .thenReturn(defendantAddress);
        lenient().when(documentImportService.addDocumentToCase(any(PcsCaseEntity.class), any(), any()))
            .thenAnswer(invocation -> DocumentEntity.builder().id(UUID.randomUUID())
                .fileName(invocation.getArgument(1)).build());
    }

    @Test
    void shouldBuildANoticeForEveryClaimantAndDefendantUnderTheCasesFirstNoticeNumber() {
        List<HmcHearingNoticeRenderContext> contexts = underTest.buildNoticeContexts(TASK);

        assertThat(contexts).extracting(HmcHearingNoticeRenderContext::partyId)
            .containsExactly(claimant.getId(), defendant1.getId());
        assertThat(contexts).extracting(HmcHearingNoticeRenderContext::filename)
            .containsExactly("Hearing Notice 1 - Claimant 1", "Hearing Notice 1 - Defendant 1");
        assertThat(contexts).extracting(HmcHearingNoticeRenderContext::noticeNumber).containsOnly(1);
        assertThat(contexts).extracting(HmcHearingNoticeRenderContext::templateId)
            .containsOnly(HearingNoticeDocumentGenerator.HMC_TEMPLATE_ID);
    }

    @Test
    void shouldTakeTheNoticeNumberAfterTheCasesLatest() {
        when(hearingRepository.findLatestNoticeNumber(pcsCase)).thenReturn(3);

        List<HmcHearingNoticeRenderContext> contexts = underTest.buildNoticeContexts(TASK);

        assertThat(contexts.getFirst().filename()).isEqualTo("Hearing Notice 4 - Claimant 1");
        assertThat(contexts.getFirst().noticeNumber()).isEqualTo(4);
    }

    @Test
    void shouldFillTheCaseAndHearingDetails() {
        HmcHearingNoticePayload payload = underTest.buildNoticeContexts(TASK).getFirst().payload();

        assertThat(payload.getCourtHeading()).isEqualTo("Court");
        assertThat(payload.getCourtShortName()).isEqualTo("Cardiff CJC");
        assertThat(payload.getCaseReference()).isEqualTo("1234-5678-9012-3456");
        assertThat(payload.getClaimantName()).isEqualTo("Tom Landlord");
        assertThat(payload.getDefendantName()).isEqualTo("Ann Tenant");
        assertThat(payload.getIssueDate()).isEqualTo("7 December 2026");
        assertThat(payload.getHearingType()).isEqualTo("First Possession Hearing");
        assertThat(payload.getHearingChannel()).isEqualTo("In Person");
    }

    @Test
    void shouldShowEachHearingDayInUkTimeWithItsOwnDurationAndCourt() {
        List<HmcHearingNoticeDay> days = underTest.buildNoticeContexts(TASK).getFirst().payload().getHearingDays();

        assertThat(days).containsExactly(
            HmcHearingNoticeDay.builder().hearingDate("1 July 2026").hearingTime("10am")
                .hearingDuration("1 hour 15 minutes").courtName("Cardiff Civil and Family Justice Centre")
                .courtAddress("2 Park Street, CF10 1ET").build(),
            HmcHearingNoticeDay.builder().hearingDate("2 July 2026").hearingTime("2:30pm")
                .hearingDuration("2 hours").courtName("Newport (South Wales) County Court")
                .courtAddress("Clarence House, NP19 7AA").build());
    }

    @Test
    void shouldTakeTheShortCourtNameFromTheEarliestDay() {
        plannedHearing.getSchedule().clear();
        plannedHearing.addDays(List.of(
            day(LocalDateTime.of(2026, 7, 2, 9, 0), 60, NEWPORT_EPIMS),
            day(LocalDateTime.of(2026, 7, 3, 9, 0), 60, CARDIFF_EPIMS)));

        assertThat(underTest.buildNoticeContexts(TASK).getFirst().payload().getCourtShortName())
            .isEqualTo("Newport CC");
    }

    @Test
    void shouldShowAHearingWithMoreThanOneChannelAsHybrid() {
        requirements.setHearingChannelKeys(List.of("INTER", "VID"));

        assertThat(underTest.buildNoticeContexts(TASK).getFirst().payload().getHearingChannel())
            .isEqualTo("Hybrid");
        verify(hearingRepository, never()).findHearingChannelLabel(any());
    }

    @Test
    void shouldNameTheFirstDefendantAndOthersWhenThereIsMoreThanOne() {
        claimParties.add(claimParty(defendant2, PartyRole.DEFENDANT, 2));

        List<HmcHearingNoticeRenderContext> contexts = underTest.buildNoticeContexts(TASK);

        assertThat(contexts).hasSize(3);
        assertThat(contexts.getFirst().payload().getDefendantName()).isEqualTo("Ann Tenant and Others");
        assertThat(contexts.getLast().filename()).isEqualTo("Hearing Notice 1 - Defendant 2");
    }

    @Test
    void shouldWriteToAnIndividualByNameAtTheirAddress() {
        HmcHearingNoticePayload payload = underTest.buildNoticeContexts(TASK).getLast().payload();

        assertThat(payload.getRecipientName()).isEqualTo("Ann Tenant");
        assertThat(payload.getSalutationName()).isEqualTo("Ann Tenant");
        assertThat(payload.isHasLitigationFriend()).isFalse();
        assertThat(payload.getLitigationFriendName()).isNull();
        assertThat(payload.getReference()).isNullOrEmpty();
        assertThat(payload.getRecipientAddressLine1()).isEqualTo("2 Renters Way");
        assertThat(payload.getRecipientAddressLine2()).isEqualTo("Flat 3");
        assertThat(payload.isHasAddressLine2()).isTrue();
        assertThat(payload.isHasAddressLine3()).isFalse();
        assertThat(payload.getRecipientPostTown()).isEqualTo("Cardiff");
        assertThat(payload.getRecipientCounty()).isEqualTo("South Glamorgan");
        assertThat(payload.isHasCounty()).isTrue();
        assertThat(payload.getRecipientPostcode()).isEqualTo("CF10 2BB");
    }

    @Test
    void shouldWriteToAnOrganisationByItsName() {
        claimant.setFirstName(null);
        claimant.setLastName(null);
        claimant.setOrgName("Housing Association Ltd");

        HmcHearingNoticePayload payload = underTest.buildNoticeContexts(TASK).getFirst().payload();

        assertThat(payload.getRecipientName()).isEqualTo("Housing Association Ltd");
        assertThat(payload.getClaimantName()).isEqualTo("Housing Association Ltd");
        assertThat(payload.getRecipientAddressLine1()).isEqualTo("1 Landlord Lane");
    }

    @Test
    void shouldWriteToAPartysLegalRepresentativeWithTheirReference() {
        OrganisationEntity legalRep = OrganisationEntity.builder().organisationId("ORG1")
            .organisationName("Possession Solicitors LLP").build();
        defendant1.getClaimPartyOrganisationList().add(ClaimPartyOrganisationEntity.builder()
            .party(defendant1).organisation(legalRep).active(YesOrNo.YES).build());
        AddressEntity legalRepAddressEntity = AddressEntity.builder().addressLine1("10 Law Street").build();
        AddressUK legalRepAddress = AddressUK.builder().addressLine1("10 Law Street").postTown("Swansea").build();
        when(addressMapper.toAddressUK(legalRepAddressEntity)).thenReturn(legalRepAddress);
        when(claimPartyContactDetailsRepository
                 .findFirstByOrganisationOrganisationIdAndPcsCaseCaseReferenceOrderByIdDesc("ORG1", CASE_REFERENCE))
            .thenReturn(Optional.of(ClaimPartyContactDetailsEntity.builder().contactReference("LR-REF-42")
                .address(legalRepAddressEntity).build()));

        HmcHearingNoticePayload payload = underTest.buildNoticeContexts(TASK).getLast().payload();

        assertThat(payload.getRecipientName()).isEqualTo("Possession Solicitors LLP");
        assertThat(payload.getSalutationName()).isEqualTo("Possession Solicitors LLP");
        assertThat(payload.getRecipientAddressLine1()).isEqualTo("10 Law Street");
        assertThat(payload.getReference()).isEqualTo("LR-REF-42");
        assertThat(payload.getDefendantName()).isEqualTo("Ann Tenant");
    }

    @Test
    void shouldIgnoreALegalRepresentativeWhoNoLongerActs() {
        defendant1.getClaimPartyOrganisationList().add(ClaimPartyOrganisationEntity.builder()
            .party(defendant1).organisation(OrganisationEntity.builder().organisationName("Old Firm").build())
            .active(YesOrNo.NO).build());

        HmcHearingNoticePayload payload = underTest.buildNoticeContexts(TASK).getLast().payload();

        assertThat(payload.getRecipientName()).isEqualTo("Ann Tenant");
        verifyNoInteractions(claimPartyContactDetailsRepository);
    }

    @Test
    void shouldWriteToAPartysLitigationFriendByWayOfThem() {
        PartyEntity litigationFriend = party("Lisa", "Friend");
        AddressEntity friendAddressEntity = AddressEntity.builder().addressLine1("5 Friend Close").build();
        litigationFriend.setAddress(friendAddressEntity);
        when(addressMapper.toAddressUK(friendAddressEntity))
            .thenReturn(AddressUK.builder().addressLine1("5 Friend Close").build());
        claimParties.add(ClaimPartyEntity.builder().party(litigationFriend).role(PartyRole.LITIGATION_FRIEND)
            .rank(1).actingForParty(defendant1).build());

        List<HmcHearingNoticeRenderContext> contexts = underTest.buildNoticeContexts(TASK);
        HmcHearingNoticePayload payload = contexts.getLast().payload();

        assertThat(contexts).hasSize(2);
        assertThat(payload.getRecipientName()).isEqualTo("Ann Tenant");
        assertThat(payload.getSalutationName()).isEqualTo("Lisa Friend");
        assertThat(payload.isHasLitigationFriend()).isTrue();
        assertThat(payload.getLitigationFriendName()).isEqualTo("Lisa Friend");
        assertThat(payload.getRecipientAddressLine1()).isEqualTo("5 Friend Close");
    }

    @Test
    void shouldShowADefendantWhoseNameIsNotKnownAsPersonsUnknown() {
        defendant1.setFirstName(null);
        defendant1.setLastName(null);
        defendant1.setNameKnown(VerticalYesNo.NO);

        HmcHearingNoticePayload payload = underTest.buildNoticeContexts(TASK).getFirst().payload();

        assertThat(payload.getDefendantName()).isEqualTo("Persons unknown");
    }

    @Test
    void shouldWriteToARecipientWhoseNameIsNotKnownAsTheOccupier() {
        defendant1.setFirstName(null);
        defendant1.setLastName(null);
        defendant1.setNameKnown(VerticalYesNo.NO);

        HmcHearingNoticePayload payload = defendantPayload();

        assertThat(payload.getRecipientName()).isEqualTo("The occupier");
        assertThat(payload.getSalutationName()).isEqualTo("The occupier");
        assertThat(payload.getDefendantName()).isEqualTo("Persons unknown");
    }

    @Test
    void shouldShowADefendantWhoseNameIsNotKnownAsUnigolionAnhysbysOnTheWelshNotice() {
        defendant1.setFirstName(null);
        defendant1.setLastName(null);
        defendant1.setNameKnown(VerticalYesNo.NO);
        flagWelsh(defendant1);
        claimParties.add(claimParty(defendant2, PartyRole.DEFENDANT, 2));

        List<HmcHearingNoticeRenderContext> contexts = underTest.buildNoticeContexts(TASK);
        HmcHearingNoticePayload welsh = welshPayload();
        HmcHearingNoticePayload english = contexts.stream()
            .filter(context -> HearingNoticeDocumentGenerator.HMC_TEMPLATE_ID.equals(context.templateId()))
            .findFirst()
            .orElseThrow()
            .payload();

        assertThat(welsh.getDefendantName()).isEqualTo("Unigolion anhysbys ac Eraill");
        assertThat(welsh.getRecipientName()).isEqualTo("Y meddiannydd");
        assertThat(welsh.getSalutationName()).isEqualTo("Y meddiannydd");
        assertThat(english.getDefendantName()).isEqualTo("Persons unknown and Others");
    }

    @Test
    void shouldSendTheFieldNamesTheTemplateUses() {
        HmcHearingNoticePayload payload = underTest.buildNoticeContexts(TASK).getFirst().payload();

        JsonNode json = new ObjectMapper().valueToTree(payload);

        assertThat(json.fieldNames()).toIterable().contains("recipientName", "recipientAddressLine1",
            "recipientPostTown", "recipientCounty", "recipientPostcode", "hasAddressLine2", "hasCounty",
            "courtHeading", "courtShortName", "caseReference", "claimantName", "defendantName", "issueDate",
            "salutationName", "hearingType", "hearingChannel", "hearingDays", "hasLitigationFriend");
        assertThat(json.get("hearingDays").get(0).fieldNames()).toIterable().containsExactlyInAnyOrder(
            "hearingDate", "hearingTime", "hearingDuration", "courtName", "courtAddress");
    }

    @Test
    void shouldSendTheWelshNoticeOnlyToARecipientWithTheWelshCommunicationsFlag() {
        flagWelsh(defendant1);

        List<HmcHearingNoticeRenderContext> contexts = underTest.buildNoticeContexts(TASK);

        assertThat(contexts).extracting(HmcHearingNoticeRenderContext::partyId)
            .containsExactly(claimant.getId(), defendant1.getId());
        assertThat(contexts).extracting(HmcHearingNoticeRenderContext::templateId).containsExactly(
            HearingNoticeDocumentGenerator.HMC_TEMPLATE_ID, HearingNoticeDocumentGenerator.HMC_WELSH_TEMPLATE_ID);
        assertThat(contexts).extracting(HmcHearingNoticeRenderContext::filename)
            .containsExactly("Hearing Notice 1 - Claimant 1", "Hearing Notice 1 Welsh - Defendant 1");
        assertThat(contexts.getFirst().payload().getHearingChannel()).isEqualTo("In Person");
    }

    @Test
    void shouldFillTheWelshNoticeWithTheWelshValues() {
        flagWelsh(defendant1);
        claimParties.add(claimParty(defendant2, PartyRole.DEFENDANT, 2));
        List<CourtVenue> welshVenues = List.of(
            welshVenue(CARDIFF_EPIMS, "Canolfan Cyfiawnder Sifil a Theulu Caerdydd", "Caerdydd", "2 Stryd y Parc",
                "CF10 1ET"),
            welshVenue(NEWPORT_EPIMS, "Llys Sirol Casnewydd", "Casnewydd", "Tŷ Clarence", "NP19 7AA"));
        when(locationReferenceService.getCourtVenues(anyList())).thenReturn(welshVenues);
        when(hearingRepository.findWelshHearingTypeLabel(HEARING_TYPE_KEY))
            .thenReturn(Optional.of("Gwrandawiad Meddiant Cyntaf"));
        when(hearingRepository.findWelshHearingChannelLabel("INTER")).thenReturn(Optional.of("Yn Bersonol"));

        HmcHearingNoticePayload payload = welshPayload();

        assertThat(payload.getCourtHeading()).isEqualTo("Llys");
        assertThat(payload.getCourtShortName()).isEqualTo("Caerdydd");
        assertThat(payload.getDefendantName()).isEqualTo("Ann Tenant ac Eraill");
        assertThat(payload.getIssueDate()).isEqualTo("7 Rhagfyr 2026");
        assertThat(payload.getHearingType()).isEqualTo("Gwrandawiad Meddiant Cyntaf");
        assertThat(payload.getHearingChannel()).isEqualTo("Yn Bersonol");
        assertThat(payload.getHearingDays()).containsExactly(
            HmcHearingNoticeDay.builder().hearingDate("1 Gorffennaf 2026").hearingTime("10am")
                .hearingDuration("1 awr 15 munudau").courtName("Canolfan Cyfiawnder Sifil a Theulu Caerdydd")
                .courtAddress("2 Stryd y Parc, CF10 1ET").build(),
            HmcHearingNoticeDay.builder().hearingDate("2 Gorffennaf 2026").hearingTime("2:30pm")
                .hearingDuration("2 oriau").courtName("Llys Sirol Casnewydd")
                .courtAddress("Tŷ Clarence, NP19 7AA").build());
    }

    @Test
    void shouldShowTheEnglishValueOnTheWelshNoticeWhereThereIsNoWelshValue() {
        flagWelsh(defendant1);

        HmcHearingNoticePayload payload = welshPayload();

        assertThat(payload.getCourtShortName()).isEqualTo("Cardiff CJC");
        assertThat(payload.getHearingType()).isEqualTo("First Possession Hearing");
        assertThat(payload.getHearingChannel()).isEqualTo("In Person");
        assertThat(payload.getHearingDays().getFirst().getCourtName())
            .isEqualTo("Cardiff Civil and Family Justice Centre");
        assertThat(payload.getHearingDays().getFirst().getCourtAddress()).isEqualTo("2 Park Street, CF10 1ET");
    }

    @Test
    void shouldShowAHybridHearingAsCymysgOnTheWelshNotice() {
        flagWelsh(defendant1);
        requirements.setHearingChannelKeys(List.of("INTER", "VID"));

        assertThat(welshPayload().getHearingChannel()).isEqualTo("Cymysg");
    }

    @Test
    void shouldBuildNoNoticeWhenHmcHasAmendedTheRequestSince() {
        requirements.setHmcHearingRequestVersion(REQUEST_VERSION + 1);

        assertThat(underTest.buildNoticeContexts(TASK)).isEmpty();
        verifyNoInteractions(locationReferenceService);
    }

    @Test
    void shouldBuildNoNoticeWhenTheHearingIsNoLongerFixed() {
        plannedHearing.setListingStatusKey("CNCL");

        assertThat(underTest.buildNoticeContexts(TASK)).isEmpty();
    }

    @Test
    void shouldBuildNoNoticeWhenHmcNoLongerHasTheHearingListed() {
        hearing.setHmcHearingStatus("CANCELLED");

        assertThat(underTest.buildNoticeContexts(TASK)).isEmpty();
    }

    @Test
    void shouldThrowWhenTheHearingHasNoDays() {
        plannedHearing.getSchedule().clear();

        assertThatThrownBy(() -> underTest.buildNoticeContexts(TASK))
            .isInstanceOf(MissingHearingDataException.class)
            .hasMessageContaining(HMC_HEARING_ID)
            .extracting(e -> ((MissingHearingDataException) e).getMissing())
            .isEqualTo(List.of("hearing date", "hearing time", "hearing duration", "hearing venue"));
    }

    @Test
    void shouldThrowWhenAVenueIsNotFound() {
        CourtVenue cardiffOnly = venue(CARDIFF_EPIMS, "Cardiff", "Cardiff", "2 Park Street", "CF10 1ET");
        when(locationReferenceService.getCourtVenues(anyList())).thenReturn(List.of(cardiffOnly));

        assertThatThrownBy(() -> underTest.buildNoticeContexts(TASK))
            .isInstanceOf(MissingHearingDataException.class)
            .hasMessageContaining("no court venue for ePIMS ID " + NEWPORT_EPIMS);
    }

    @Test
    void shouldThrowWhenTheHearingTypeIsUnknown() {
        when(hearingRepository.findHearingTypeLabel(HEARING_TYPE_KEY)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> underTest.buildNoticeContexts(TASK))
            .isInstanceOf(MissingHearingDataException.class)
            .hasMessageContaining("hearing type (unknown key " + HEARING_TYPE_KEY + ")");
    }

    @Test
    void shouldThrowWhenTheHearingHasNoChannel() {
        requirements.setHearingChannelKeys(List.of());

        assertThatThrownBy(() -> underTest.buildNoticeContexts(TASK))
            .isInstanceOf(MissingHearingDataException.class)
            .extracting(e -> ((MissingHearingDataException) e).getMissing())
            .isEqualTo(List.of("hearing method"));
    }

    @Test
    void shouldBuildAWithoutNoticeHearingsNoticesOnlyForItsSelectedParties() {
        claimParties.add(claimParty(defendant2, PartyRole.DEFENDANT, 2));
        PartyEntity removed = party("Gone", "Away");
        removed.setRemoved(true);
        withoutNotice(defendant2, removed);

        assertThat(underTest.buildNoticeContexts(TASK)).extracting(HmcHearingNoticeRenderContext::partyId)
            .containsExactly(defendant2.getId());
    }

    @Test
    void shouldAttachEachNoticeToTheHearingDocumentsForItsRecipientOnly() {
        Set<UUID> attached = underTest.attachNotices(TASK, 1,
            Map.of(claimant.getId(), "claimant url", defendant1.getId(), "defendant url"));

        assertThat(attached).containsExactlyInAnyOrder(claimant.getId(), defendant1.getId());
        verify(documentImportService).addDocumentToCase(pcsCase, "claimant url", CaseFileCategory.HEARING_DOCUMENTS);
        verify(documentImportService).addDocumentToCase(pcsCase, "defendant url", CaseFileCategory.HEARING_DOCUMENTS);
        assertThat(hearing.getNoticeDocuments())
            .allSatisfy(document -> {
                assertThat(document.getType()).isEqualTo(DocumentType.NOTICE_OF_HEARING);
                assertThat(document.getHearing()).isSameAs(hearing);
            })
            .extracting(document -> document.getParty().getId(), DocumentEntity::getFileName)
            .containsExactly(
                tuple(claimant.getId(), "claimant url"),
                tuple(defendant1.getId(), "defendant url"));
        assertThat(hearing.getNoticeNumber()).isEqualTo(1);
        verify(claimActivityLogService).logGenerationSuccess(eq(pcsCase), eq(claimant), any());
        verify(claimActivityLogService).logGenerationSuccess(eq(pcsCase), eq(defendant1), any());
    }

    @Test
    void shouldAttachAWithoutNoticeHearingsNoticesOnlyForItsSelectedParties() {
        withoutNotice(defendant1);

        Set<UUID> attached = underTest.attachNotices(TASK, 1,
            Map.of(claimant.getId(), "claimant url", defendant1.getId(), "defendant url"));

        assertThat(attached).containsExactly(defendant1.getId());
        verify(documentImportService, never()).addDocumentToCase(any(PcsCaseEntity.class), eq("claimant url"),
            any());
    }

    @Test
    void shouldAttachNothingWhenTheHearingChangedWhileTheNoticesWereGenerated() {
        plannedHearing.setListingStatusKey("CNCL");

        assertThat(underTest.attachNotices(TASK, 1, Map.of(claimant.getId(), "claimant url"))).isEmpty();
        verifyNoInteractions(documentImportService, claimActivityLogService);
        assertThat(hearing.getNoticeNumber()).isNull();
    }

    @Test
    void shouldThrowWhenAnotherNoticeTookTheNoticeNumberMeanwhile() {
        when(hearingRepository.findLatestNoticeNumber(pcsCase)).thenReturn(1);

        assertThatThrownBy(() -> underTest.attachNotices(TASK, 1, Map.of(claimant.getId(), "claimant url")))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Hearing Notice 1");
        verifyNoInteractions(documentImportService);
    }

    @Test
    void shouldThrowWhenTheHearingIsNotFound() {
        when(hearingRepository.findByHmcHearingId(HMC_HEARING_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> underTest.buildNoticeContexts(TASK))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("No hearing found for HMC hearing " + HMC_HEARING_ID);
    }

    @Test
    void shouldReportTheRequestAsMissingWhenItsVersionWasNotSaved() {
        requirements.setHmcHearingRequestVersion(REQUEST_VERSION - 1);

        assertThatThrownBy(() -> underTest.buildNoticeContexts(TASK))
            .isInstanceOf(MissingHearingDataException.class)
            .extracting(e -> ((MissingHearingDataException) e).getMissing())
            .isEqualTo(List.of("hearing type", "hearing method", "hearing priority"));
    }

    @Test
    void shouldReportTheRequestAsMissingWhenNoneWasSaved() {
        when(hearingRequirementsRepository.findFirstByHearingOrderByHmcHearingRequestVersionDesc(hearing))
            .thenReturn(Optional.empty());

        assertThatThrownBy(() -> underTest.buildNoticeContexts(TASK))
            .isInstanceOf(MissingHearingDataException.class)
            .extracting(e -> ((MissingHearingDataException) e).getMissing())
            .isEqualTo(List.of("hearing type", "hearing method", "hearing priority"));
    }

    @Test
    void shouldReportEveryMissingItemTogether() {
        requirements.setHearingPriorityKey(null);
        requirements.setHearingChannelKeys(List.of());
        when(plannedHearingRepository.findFirstByHearingOrderByPcsPlannedHearingVersionDesc(hearing))
            .thenReturn(Optional.empty());

        assertThatThrownBy(() -> underTest.buildNoticeContexts(TASK))
            .isInstanceOf(MissingHearingDataException.class)
            .hasMessageContaining("is missing mandatory data")
            .extracting(e -> ((MissingHearingDataException) e).getMissing())
            .isEqualTo(List.of("hearing method", "hearing priority", "hearing date", "hearing time",
                "hearing duration", "hearing venue"));
        verifyNoInteractions(locationReferenceService);
    }

    @Test
    void shouldReportTheVenueAsMissingWhenADayHasNoVenue() {
        plannedHearing.addDays(List.of(
            day(LocalDateTime.of(2026, 7, 1, 9, 0), 75, CARDIFF_EPIMS),
            day(LocalDateTime.of(2026, 7, 2, 13, 30), 120, null)));

        assertThatThrownBy(() -> underTest.buildNoticeContexts(TASK))
            .isInstanceOf(MissingHearingDataException.class)
            .extracting(e -> ((MissingHearingDataException) e).getMissing())
            .isEqualTo(List.of("hearing venue"));
        verifyNoInteractions(locationReferenceService);
    }

    @Test
    void shouldReportTheDurationAsMissingWhenADayHasNoEndTime() {
        plannedHearing.addDays(List.of(PlannedHearingScheduleEntity.builder()
            .plannedStartDatetime(LocalDateTime.of(2026, 7, 1, 9, 0)).plannedHearingVenueKey(CARDIFF_EPIMS).build()));

        assertThatThrownBy(() -> underTest.buildNoticeContexts(TASK))
            .isInstanceOf(MissingHearingDataException.class)
            .extracting(e -> ((MissingHearingDataException) e).getMissing())
            .isEqualTo(List.of("hearing duration"));
    }

    @Test
    void shouldReportTheDateTimeAndDurationAsMissingWhenADayHasNoStartTime() {
        plannedHearing.addDays(List.of(PlannedHearingScheduleEntity.builder()
            .plannedEndDatetime(LocalDateTime.of(2026, 7, 1, 10, 15)).plannedHearingVenueKey(CARDIFF_EPIMS).build()));

        assertThatThrownBy(() -> underTest.buildNoticeContexts(TASK))
            .isInstanceOf(MissingHearingDataException.class)
            .extracting(e -> ((MissingHearingDataException) e).getMissing())
            .isEqualTo(List.of("hearing date", "hearing time", "hearing duration"));
    }

    @Test
    void shouldBuildNoNoticeWhenTheNoticeForThisRequestVersionWasAlreadyIssued() {
        when(claimActivityLogRepository.existsHearingNoticeIssued(CASE_ID, HMC_HEARING_ID, REQUEST_VERSION))
            .thenReturn(true);
        when(plannedHearingRepository.findFirstByHearingOrderByPcsPlannedHearingVersionDesc(hearing))
            .thenReturn(Optional.empty());

        assertThat(underTest.buildNoticeContexts(TASK)).isEmpty();
        verifyNoInteractions(locationReferenceService);
    }

    @Test
    void shouldBuildNoNoticeForAHearingNoLongerListedEvenWhenItsDataIsMissing() {
        hearing.setHmcHearingStatus("AWAITING_LISTING");
        when(plannedHearingRepository.findFirstByHearingOrderByPcsPlannedHearingVersionDesc(hearing))
            .thenReturn(Optional.empty());

        assertThat(underTest.buildNoticeContexts(TASK)).isEmpty();
    }

    @Test
    void shouldRecordAnAuditRowForEachNoticeIssued() {
        when(documentImportService.addDocumentToCase(any(PcsCaseEntity.class), eq("claimant url"), any()))
            .thenReturn(DocumentEntity.builder().documentId(DOCUMENT_ID).fileName("Hearing Notice 1 - Claimant 1")
                .build());

        underTest.attachNotices(TASK, 1, Map.of(claimant.getId(), "claimant url"));

        ArgumentCaptor<ActivityDetails> audit = ArgumentCaptor.forClass(ActivityDetails.class);
        verify(claimActivityLogService).logGenerationSuccess(eq(pcsCase), eq(claimant), audit.capture());
        assertThat(audit.getValue()).isEqualTo(new HearingNoticeIssuedDetails(HMC_HEARING_ID, REQUEST_VERSION, 1,
            DOCUMENT_ID, "Hearing Notice 1 - Claimant 1", UK_CLOCK.instant(),
            HearingNoticeIssuedDetails.DeliveryMethod.CASE_FILE_VIEW));
    }

    private void withoutNotice(PartyEntity... parties) {
        hearing.setIsWithoutNotice(VerticalYesNo.YES);
        for (PartyEntity party : parties) {
            hearing.getHearingNoticeParties().add(HearingNoticePartyEntity.builder().hearing(hearing).party(party)
                .build());
        }
    }

    private String label(UUID partyId) {
        return claimParties.stream()
            .filter(claimParty -> claimParty.getParty().getId().equals(partyId))
            .findFirst()
            .map(claimParty -> (claimParty.getRole() == PartyRole.CLAIMANT ? "Claimant " : "Defendant ")
                + claimParty.getRank())
            .orElseThrow();
    }

    private static PartyEntity party(String firstName, String lastName) {
        return PartyEntity.builder().id(UUID.randomUUID()).firstName(firstName).lastName(lastName)
            .claimPartyOrganisationList(new ArrayList<>()).defendantFlags(new ArrayList<>()).build();
    }

    private static ClaimPartyEntity claimParty(PartyEntity party, PartyRole role, int rank) {
        return ClaimPartyEntity.builder().party(party).role(role).rank(rank).build();
    }

    private static PlannedHearingScheduleEntity day(LocalDateTime start, int minutes, String venue) {
        return PlannedHearingScheduleEntity.builder().plannedStartDatetime(start)
            .plannedEndDatetime(start.plusMinutes(minutes)).plannedDurationMinutes(minutes)
            .plannedHearingVenueKey(venue).build();
    }

    private static CourtVenue venue(String epimsId, String siteName, String shortName, String address,
                                    String postcode) {
        CourtVenue venue = mock(CourtVenue.class);
        lenient().when(venue.epimmsId()).thenReturn(epimsId);
        lenient().when(venue.siteName()).thenReturn(siteName);
        lenient().when(venue.externalShortName()).thenReturn(shortName);
        lenient().when(venue.courtAddress()).thenReturn(address);
        lenient().when(venue.postcode()).thenReturn(postcode);
        return venue;
    }

    private static CourtVenue welshVenue(String epimsId, String welshSiteName, String welshShortName,
                                         String welshAddress, String postcode) {
        CourtVenue venue = venue(epimsId, "English site", "English short name", "English address", postcode);
        lenient().when(venue.welshSiteName()).thenReturn(welshSiteName);
        lenient().when(venue.welshExternalShortName()).thenReturn(welshShortName);
        lenient().when(venue.welshCourtAddress()).thenReturn(welshAddress);
        return venue;
    }

    private void flagWelsh(PartyEntity party) {
        CasePartyFlagEntity welshFlag = mock(CasePartyFlagEntity.class);
        party.getDefendantFlags().add(welshFlag);
        when(caseFlagService.isWelshCommunicationsPreference(welshFlag)).thenReturn(true);
    }

    private HmcHearingNoticePayload defendantPayload() {
        return underTest.buildNoticeContexts(TASK).stream()
            .filter(context -> defendant1.getId().equals(context.partyId()))
            .findFirst()
            .orElseThrow()
            .payload();
    }

    private HmcHearingNoticePayload welshPayload() {
        return underTest.buildNoticeContexts(TASK).stream()
            .filter(context -> HearingNoticeDocumentGenerator.HMC_WELSH_TEMPLATE_ID.equals(context.templateId()))
            .findFirst()
            .orElseThrow()
            .payload();
    }
}
