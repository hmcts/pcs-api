package uk.gov.hmcts.reform.pcs.ccd.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.Hearing;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingNoticeWording;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingType;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingNoticePartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.repository.DocumentRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.HearingRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PartyRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.HearingNoticeScheduler;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.HearingService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicMultiSelectStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.exception.HearingNotFoundException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.config.ClockConfiguration.UK_ZONE_ID;

@ExtendWith(MockitoExtension.class)
public class HearingServiceTest {

    private static final Clock FIXED_UK_CLOCK = Clock.fixed(
        Instant.parse("2026-08-01T09:00:00Z"),
        UK_ZONE_ID
    );

    @Mock
    private PcsCaseService pcsCaseService;

    @Mock
    private HearingRepository hearingRepository;
    @Mock
    private PartyRepository partyRepository;

    @Mock
    private PartyService partyService;

    @Mock
    private DocumentRepository documentRepository;

    @Mock
    private HearingNoticeScheduler hearingNoticeScheduler;

    private HearingService hearingService;

    @BeforeEach
    void setUp() {
        hearingService = new HearingService(
            pcsCaseService,
            hearingRepository,
            partyRepository,
            partyService,
            documentRepository,
            hearingNoticeScheduler,
            FIXED_UK_CLOCK
        );
    }

    @Test
    void shouldSaveHearing() {
        // Given
        Hearing hearing = Hearing.builder()
            .type(HearingType.OTHER)
            .otherHearingType("other hearing type")
            .noticeWording(HearingNoticeWording.ADJ)
            .date(LocalDateTime.of(2026, 2, 1, 9,  0, 0))
            .durationDays(1)
            .durationHours(1f)
            .durationMinutes(30f)
            .notes("notes")
            .issueNotice(VerticalYesNo.YES)
            .isWithoutNotice(VerticalYesNo.YES)
            .additionalInformation("additional information")
            .build();

        UUID partyId = UUID.randomUUID();
        List<DynamicStringListElement> listItems = List.of(
            DynamicStringListElement.builder()
                .code(partyId.toString())
                .build()
        );
        DynamicMultiSelectStringList partyList = DynamicMultiSelectStringList.builder()
            .value(listItems)
            .build();

        PCSCase pcsCase = PCSCase.builder()
            .hearing(hearing)
            .partyMultiSelectionList(partyList)
            .build();

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().build();
        long caseReference = 12345L;
        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);

        PartyEntity partyEntity = PartyEntity.builder().id(partyId).build();
        when(partyRepository.findAllById(Set.of(partyId))).thenReturn(List.of(partyEntity));

        // When
        hearingService.addHearing(caseReference, pcsCase);

        ArgumentCaptor<HearingEntity> hearingEntityCaptor = ArgumentCaptor.forClass(HearingEntity.class);
        verify(hearingRepository).save(hearingEntityCaptor.capture());

        // Then
        HearingEntity hearingEntity = hearingEntityCaptor.getValue();
        assertThat(pcsCaseEntity.getHearings()).containsExactly(hearingEntity);
        assertThat(hearingEntity.getType()).isEqualTo(HearingType.OTHER);
        assertThat(hearingEntity.getOtherHearingType()).isEqualTo("other hearing type");
        assertThat(hearingEntity.getNoticeWording()).isEqualTo(HearingNoticeWording.ADJ);
        assertThat(hearingEntity.getHearingDate()).isEqualTo(LocalDateTime.of(2026, 2, 1, 9, 0, 0));
        assertThat(hearingEntity.getDurationDays()).isEqualTo(1);
        assertThat(hearingEntity.getDurationHours()).isEqualTo(1);
        assertThat(hearingEntity.getDurationMinutes()).isEqualTo(30);
        assertThat(hearingEntity.getNotes()).isEqualTo("notes");
        assertThat(hearingEntity.getIssueNotice()).isEqualTo(VerticalYesNo.YES);
        assertThat(hearingEntity.getIsWithoutNotice()).isEqualTo(VerticalYesNo.YES);
        assertThat(hearingEntity.getAdditionalInformation()).isEqualTo("additional information");
        assertThat(hearingEntity.getHearingTypeKey()).isNull();
        assertThat(hearingEntity.getHearingNoticeParties()).hasSize(1);
        assertThat(hearingEntity.getHearingNoticeParties().getFirst().getParty()).isEqualTo(partyEntity);
        assertThat(hearingEntity.getNoticeNumber()).isEqualTo(1);
    }

    @Test
    void shouldNotSavePartiesIfIsWithoutNotice() {
        // Given
        Hearing hearing = Hearing.builder()
            .type(HearingType.OTHER)
            .otherHearingType("other hearing type")
            .noticeWording(HearingNoticeWording.ADJ)
            .date(LocalDateTime.of(2026, 2, 1, 9,  0, 0))
            .durationDays(1)
            .durationHours(1f)
            .durationMinutes(30f)
            .notes("notes")
            .issueNotice(VerticalYesNo.YES)
            .isWithoutNotice(VerticalYesNo.NO)
            .additionalInformation("additional information")
            .build();

        UUID partyId = UUID.randomUUID();
        List<DynamicStringListElement> listItems = List.of(
            DynamicStringListElement.builder()
                .code(partyId.toString())
                .build()
        );
        DynamicMultiSelectStringList partyList = DynamicMultiSelectStringList.builder()
            .value(listItems)
            .build();

        PCSCase pcsCase = PCSCase.builder()
            .hearing(hearing)
            .partyMultiSelectionList(partyList)
            .build();

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().build();
        long caseReference = 12345L;
        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);

        // When
        hearingService.addHearing(caseReference, pcsCase);

        ArgumentCaptor<HearingEntity> hearingEntityCaptor = ArgumentCaptor.forClass(HearingEntity.class);
        verify(hearingRepository).save(hearingEntityCaptor.capture());

        // Then
        HearingEntity hearingEntity = hearingEntityCaptor.getValue();
        assertThat(pcsCaseEntity.getHearings()).containsExactly(hearingEntity);
        assertThat(hearingEntity.getType()).isEqualTo(HearingType.OTHER);
        assertThat(hearingEntity.getOtherHearingType()).isEqualTo("other hearing type");
        assertThat(hearingEntity.getNoticeWording()).isEqualTo(HearingNoticeWording.ADJ);
        assertThat(hearingEntity.getHearingDate()).isEqualTo(LocalDateTime.of(2026, 2, 1, 9, 0, 0));
        assertThat(hearingEntity.getDurationDays()).isEqualTo(1);
        assertThat(hearingEntity.getDurationHours()).isEqualTo(1);
        assertThat(hearingEntity.getDurationMinutes()).isEqualTo(30);
        assertThat(hearingEntity.getNotes()).isEqualTo("notes");
        assertThat(hearingEntity.getIssueNotice()).isEqualTo(VerticalYesNo.YES);
        assertThat(hearingEntity.getIsWithoutNotice()).isEqualTo(VerticalYesNo.NO);
        assertThat(hearingEntity.getAdditionalInformation()).isEqualTo("additional information");
        assertThat(hearingEntity.getHearingNoticeParties()).isEmpty();
    }

    @Test
    void shouldAddNonOtherHearingWithoutOtherTypeOrNoticeParties() {
        // Given
        Hearing hearing = Hearing.builder()
            .type(HearingType.APPLICATION)
            .noticeWording(HearingNoticeWording.TPL)
            .date(LocalDateTime.of(2026, 2, 1, 9,  0, 0))
            .durationDays(0)
            .durationHours(2f)
            .durationMinutes(15f)
            .issueNotice(VerticalYesNo.NO)
            .build();

        UUID partyId = UUID.randomUUID();
        DynamicMultiSelectStringList partyList = DynamicMultiSelectStringList.builder()
            .value(List.of(DynamicStringListElement.builder().code(partyId.toString()).build()))
            .build();

        PCSCase pcsCase = PCSCase.builder()
            .hearing(hearing)
            .partyMultiSelectionList(partyList)
            .build();

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().build();
        long caseReference = 12345L;
        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);

        // When
        hearingService.addHearing(caseReference, pcsCase);

        ArgumentCaptor<HearingEntity> hearingEntityCaptor = ArgumentCaptor.forClass(HearingEntity.class);
        verify(hearingRepository).save(hearingEntityCaptor.capture());

        // Then
        HearingEntity hearingEntity = hearingEntityCaptor.getValue();
        assertThat(hearingEntity.getType()).isEqualTo(HearingType.APPLICATION);
        assertThat(hearingEntity.getOtherHearingType()).isNull();
        assertThat(hearingEntity.getIssueNotice()).isEqualTo(VerticalYesNo.NO);
        assertThat(hearingEntity.getHearingNoticeParties()).isEmpty();
    }

    @Test
    void shouldUpdateSelectedHearingAndPreserveOtherHearings() {
        // Given
        final Hearing hearing = Hearing.builder()
            .type(HearingType.OTHER)
            .otherHearingType("updated other hearing type")
            .noticeWording(HearingNoticeWording.RES)
            .date(LocalDateTime.of(2026, 3, 4, 10, 15, 0))
            .durationDays(2)
            .durationHours(3f)
            .durationMinutes(45f)
            .notes("updated notes")
            .issueNotice(VerticalYesNo.YES)
            .isWithoutNotice(VerticalYesNo.YES)
            .additionalInformation("updated additional information")
            .build();

        final UUID partyId = UUID.randomUUID();
        final DynamicMultiSelectStringList partyList = DynamicMultiSelectStringList.builder()
            .value(List.of(DynamicStringListElement.builder().code(partyId.toString()).build()))
            .build();

        final PCSCase pcsCase = PCSCase.builder()
            .selectedHearingId("2")
            .hearing(hearing)
            .partyMultiSelectionList(partyList)
            .build();

        final HearingEntity nonSelectedHearing = HearingEntity.builder()
            .id(1)
            .type(HearingType.POSSESSION)
            .hearingDate(LocalDateTime.of(2026, 2, 1, 9, 0, 0))
            .build();
        final HearingEntity selectedHearing = HearingEntity.builder()
            .id(2)
            .type(HearingType.APPLICATION)
            .otherHearingType("old other hearing type")
            .noticeWording(HearingNoticeWording.ADJ)
            .hearingDate(LocalDateTime.of(2026, 2, 2, 9, 0, 0))
            .durationDays(0)
            .durationHours(1)
            .durationMinutes(30)
            .notes("old notes")
            .issueNotice(VerticalYesNo.NO)
            .isWithoutNotice(VerticalYesNo.NO)
            .additionalInformation("old additional information")
            .build();

        final HearingNoticePartyEntity hearingNoticeParty = HearingNoticePartyEntity.builder()
            .party(PartyEntity.builder().id(UUID.randomUUID()).build())
            .hearing(selectedHearing)
            .build();
        selectedHearing.setHearingNoticeParties(new ArrayList<>(List.of(hearingNoticeParty)));

        final PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .hearings(List.of(nonSelectedHearing, selectedHearing))
            .build();
        final long caseReference = 12345L;
        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);

        PartyEntity partyEntity = PartyEntity.builder().id(partyId).build();
        when(partyRepository.findAllById(Set.of(partyId))).thenReturn(List.of(partyEntity));

        // When
        hearingService.updateHearing(caseReference, pcsCase, false);

        ArgumentCaptor<HearingEntity> hearingEntityCaptor = ArgumentCaptor.forClass(HearingEntity.class);
        verify(hearingRepository).save(hearingEntityCaptor.capture());

        assertThat(pcsCaseEntity.getHearings()).hasSize(2);
        assertThat(pcsCaseEntity.getHearings().getFirst()).isSameAs(nonSelectedHearing);

        // Then
        HearingEntity hearingEntity = hearingEntityCaptor.getValue();
        assertThat(hearingEntity.getId()).isEqualTo(2);
        assertThat(hearingEntity.getType()).isEqualTo(HearingType.OTHER);
        assertThat(hearingEntity.getOtherHearingType()).isEqualTo("updated other hearing type");
        assertThat(hearingEntity.getNoticeWording()).isEqualTo(HearingNoticeWording.RES);
        assertThat(hearingEntity.getHearingDate()).isEqualTo(LocalDateTime.of(2026, 3, 4, 10, 15, 0));
        assertThat(hearingEntity.getDurationDays()).isEqualTo(2);
        assertThat(hearingEntity.getDurationHours()).isEqualTo(3);
        assertThat(hearingEntity.getDurationMinutes()).isEqualTo(45);
        assertThat(hearingEntity.getNotes()).isEqualTo("updated notes");
        assertThat(hearingEntity.getIssueNotice()).isEqualTo(VerticalYesNo.YES);
        assertThat(hearingEntity.getIsWithoutNotice()).isEqualTo(VerticalYesNo.YES);
        assertThat(hearingEntity.getAdditionalInformation()).isEqualTo("updated additional information");
        assertThat(hearingEntity.getHearingNoticeParties().getFirst().getParty()).isEqualTo(partyEntity);
    }

    @Test
    void shouldClearStaleOtherTypeAndNoticePartiesWhenUpdatingSelectedHearing() {
        // Given
        Hearing hearing = Hearing.builder()
            .type(HearingType.APPLICATION)
            .noticeWording(HearingNoticeWording.TPL)
            .date(LocalDateTime.of(2026, 4, 5, 11, 30, 0))
            .durationDays(0)
            .durationHours(1f)
            .durationMinutes(0f)
            .issueNotice(VerticalYesNo.NO)
            .build();

        UUID oldPartyId = UUID.randomUUID();
        HearingEntity selectedHearing = HearingEntity.builder()
            .id(10)
            .type(HearingType.OTHER)
            .otherHearingType("old custom type")
            .issueNotice(VerticalYesNo.YES)
            .isWithoutNotice(VerticalYesNo.YES)
            .build();

        HearingNoticePartyEntity hearingNoticeParty = HearingNoticePartyEntity.builder()
            .party(PartyEntity.builder().id(oldPartyId).build())
            .hearing(selectedHearing)
            .build();
        selectedHearing.setHearingNoticeParties(new ArrayList<>(List.of(hearingNoticeParty)));

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .hearings(List.of(selectedHearing))
            .build();
        long caseReference = 12345L;
        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);

        PCSCase pcsCase = PCSCase.builder()
            .selectedHearingId("10")
            .hearing(hearing)
            .partyMultiSelectionList(DynamicMultiSelectStringList.builder()
                                         .value(List.of(DynamicStringListElement.builder()
                                                            .code(UUID.randomUUID().toString())
                                                            .build()))
                                         .build())
            .build();

        // When
        hearingService.updateHearing(caseReference, pcsCase, false);

        ArgumentCaptor<HearingEntity> hearingEntityCaptor = ArgumentCaptor.forClass(HearingEntity.class);
        verify(hearingRepository).save(hearingEntityCaptor.capture());

        // Then
        HearingEntity hearingEntity = hearingEntityCaptor.getValue();
        assertThat(hearingEntity.getId()).isEqualTo(10);
        assertThat(hearingEntity.getType()).isEqualTo(HearingType.APPLICATION);
        assertThat(hearingEntity.getOtherHearingType()).isNull();
        assertThat(hearingEntity.getIssueNotice()).isEqualTo(VerticalYesNo.NO);
        assertThat(hearingEntity.getHearingNoticeParties()).isEmpty();
    }

    @Test
    void shouldClearHearingFormAndSelectedNoticeRecipients() {
        // Given
        DynamicStringListElement selectedParty = DynamicStringListElement.builder()
            .code(UUID.randomUUID().toString())
            .label("Defendant - Defendant 1")
            .build();
        PCSCase pcsCase = PCSCase.builder()
            .hearing(Hearing.builder()
                .type(HearingType.POSSESSION)
                .noticeWording(HearingNoticeWording.TPL)
                .date(LocalDateTime.of(2026, 8, 5, 10, 30))
                .durationDays(0)
                .durationHours(1f)
                .durationMinutes(30f)
                .notes("stale notes")
                .issueNotice(VerticalYesNo.YES)
                .isWithoutNotice(VerticalYesNo.YES)
                .additionalInformation("stale information")
                .build())
            .manageHearingDraft(Hearing.builder()
                .notes("draft notes")
                .build())
            .partyMultiSelectionList(DynamicMultiSelectStringList.builder()
                .value(List.of(selectedParty))
                .listItems(List.of(selectedParty))
                .build())
            .mhDraftPartyList(DynamicMultiSelectStringList.builder()
                .value(List.of(selectedParty))
                .listItems(List.of(selectedParty))
                .build())
            .build();

        // When
        hearingService.clearHearingForm(pcsCase);

        // Then
        assertThat(pcsCase.getHearing()).usingRecursiveComparison()
            .isEqualTo(Hearing.builder().build());
        assertThat(pcsCase.getManageHearingDraft()).isNull();
        assertThat(pcsCase.getPartyMultiSelectionList().getValue()).isEmpty();
        assertThat(pcsCase.getPartyMultiSelectionList().getListItems()).containsExactly(selectedParty);
        assertThat(pcsCase.getMhDraftPartyList()).isNull();
    }

    @Test
    void shouldBindNoticeRecipientsFromCcdDynamicMultiSelectPayloadWithStringCodes()
        throws JsonProcessingException {
        // Given
        UUID partyId = UUID.randomUUID();
        DynamicMultiSelectStringList selectedParties = new ObjectMapper().readValue("""
            {
                "value": [
                  {
                    "code": "%s",
                    "label": "Defendant - Defendant 1"
                  }
                ],
                "list_items": [
                  {
                    "code": "%s",
                    "label": "Defendant - Defendant 1"
                  }
                ]
            }
            """.formatted(partyId, partyId), DynamicMultiSelectStringList.class);

        // Then
        assertThat(selectedParties.getValue())
            .extracting(DynamicStringListElement::getCode)
            .containsExactly(partyId.toString());
    }

    @Test
    void shouldSelectNextUpcomingHearingByScheduledDate() {
        // Given
        HearingEntity laterUpcomingHearing = HearingEntity.builder()
            .id(1)
            .hearingDate(LocalDateTime.of(2026, 8, 3, 9, 0))
            .build();
        HearingEntity pastHearing = HearingEntity.builder()
            .id(2)
            .hearingDate(LocalDateTime.of(2026, 7, 31, 9, 0))
            .build();
        HearingEntity selectedHearing = HearingEntity.builder()
            .id(3)
            .hearingDate(LocalDateTime.of(2026, 8, 2, 14, 30))
            .build();
        PCSCase pcsCase = PCSCase.builder().build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .hearings(List.of(laterUpcomingHearing, pastHearing, selectedHearing))
            .build();

        // When
        hearingService.setSelectedEditableHearingId(pcsCase, pcsCaseEntity);

        // Then
        assertThat(pcsCase.getSelectedHearingId()).isEqualTo("3");
    }

    @Test
    void shouldSelectLatestPastHearingWhenThereAreNoUpcomingHearings() {
        // Given
        HearingEntity olderPastHearing = HearingEntity.builder()
            .id(1)
            .hearingDate(LocalDateTime.of(2020, 1, 1, 10, 15))
            .build();
        HearingEntity latestPastHearing = HearingEntity.builder()
            .id(4)
            .hearingDate(LocalDateTime.of(2026, 7, 31, 9, 0))
            .build();
        PCSCase pcsCase = PCSCase.builder().build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .hearings(List.of(olderPastHearing, latestPastHearing))
            .build();

        // When
        hearingService.setSelectedEditableHearingId(pcsCase, pcsCaseEntity);

        // Then
        assertThat(pcsCase.getSelectedHearingId()).isEqualTo("4");
    }

    @Test
    void shouldResolveHearingTypeFromMrdKeyWhenLoadingWithFallbackToLegacyColumn() {
        // Given: one hearing whose MRD key is the source of truth, and one with no key (legacy fallback)
        long caseReference = 12345L;
        HearingEntity keyedHearing = HearingEntity.builder()
            .id(1)
            // Key disagrees with the legacy type column: the key must win
            .type(HearingType.OTHER)
            .hearingTypeKey(HearingType.APPLICATION.getMrdKey())
            .hearingDate(LocalDateTime.of(2026, 8, 3, 14, 30))
            .durationDays(1).durationHours(1).durationMinutes(0)
            .build();

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .hearings(List.of(keyedHearing))
            .build();
        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);

        DynamicMultiSelectStringList partyList = DynamicMultiSelectStringList.builder()
            .listItems(List.of(DynamicStringListElement.builder().code(UUID.randomUUID().toString()).build()))
            .build();
        PCSCase keyedCase = PCSCase.builder().selectedHearingId("1").hearing(Hearing.builder().build())
            .partyMultiSelectionList(partyList).build();

        // When / Then: key resolves to APPLICATION despite the legacy column being OTHER
        hearingService.prepopulateEditableHearing(caseReference, keyedCase);
        assertThat(keyedCase.getHearing().getType()).isEqualTo(HearingType.APPLICATION);

        // Given a hearing with no key -> fall back to the legacy type column
        keyedHearing.setHearingTypeKey(null);
        PCSCase fallbackCase = PCSCase.builder().selectedHearingId("1").hearing(Hearing.builder().build())
            .partyMultiSelectionList(partyList).build();

        // When / Then
        hearingService.prepopulateEditableHearing(caseReference, fallbackCase);
        assertThat(fallbackCase.getHearing().getType()).isEqualTo(HearingType.OTHER);
    }

    @Test
    void shouldPrepopulateEditableHearingAndNoticeRecipients() {
        // Given
        long caseReference = 12345L;
        UUID selectedPartyId = UUID.randomUUID();
        DynamicStringListElement selectedParty = DynamicStringListElement.builder()
            .code(selectedPartyId.toString())
            .label("Defendant - Defendant 1")
            .build();
        HearingEntity selectedHearing = HearingEntity.builder()
            .id(1)
            .type(HearingType.OTHER)
            .otherHearingType("case management")
            .noticeWording(HearingNoticeWording.RES)
            .hearingDate(LocalDateTime.of(2026, 8, 3, 14, 30))
            .durationDays(1)
            .durationHours(2)
            .durationMinutes(45)
            .notes("existing notes")
            .issueNotice(VerticalYesNo.YES)
            .isWithoutNotice(VerticalYesNo.YES)
            .additionalInformation("existing information")
            .build();

        HearingNoticePartyEntity hearingNoticeParty = HearingNoticePartyEntity.builder()
            .party(PartyEntity.builder().id(selectedPartyId).build())
            .hearing(selectedHearing)
            .build();
        selectedHearing.setHearingNoticeParties(new ArrayList<>(List.of(hearingNoticeParty)));

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .hearings(List.of(selectedHearing))
            .build();
        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);

        PCSCase pcsCase = PCSCase.builder()
            .selectedHearingId("1")
            .hearing(Hearing.builder().build())
            .partyMultiSelectionList(DynamicMultiSelectStringList.builder()
                .listItems(List.of(selectedParty))
                .build())
            .build();

        // When
        hearingService.prepopulateEditableHearing(caseReference, pcsCase);

        // Then
        assertThat(pcsCase.getSelectedHearingId()).isEqualTo("1");
        assertThat(pcsCase.getHearing()).usingRecursiveComparison().isEqualTo(
            Hearing.builder()
                .hearingId(1)
                .type(HearingType.OTHER)
                .otherHearingType("case management")
                .noticeWording(HearingNoticeWording.RES)
                .date(LocalDateTime.of(2026, 8, 3, 14, 30))
                .durationDays(1)
                .durationHours(2f)
                .durationMinutes(45f)
                .notes("existing notes")
                .issueNotice(VerticalYesNo.YES)
                .isWithoutNotice(VerticalYesNo.YES)
                .additionalInformation("existing information")
                .build()
        );
        assertThat(pcsCase.getPartyMultiSelectionList().getValue())
            .extracting(DynamicStringListElement::getCode)
            .containsExactly(selectedPartyId.toString());
    }

    @Test
    void shouldPreserveHearingSummaryMarkdownWhenPrepopulatingEditableHearing() {
        // Given
        long caseReference = 12345L;
        HearingEntity selectedHearing = HearingEntity.builder()
            .id(1)
            .type(HearingType.APPLICATION)
            .noticeWording(HearingNoticeWording.TPL)
            .hearingDate(LocalDateTime.of(2026, 8, 3, 14, 30))
            .durationDays(0)
            .durationHours(1)
            .durationMinutes(30)
            .notes("existing notes")
            .issueNotice(VerticalYesNo.NO)
            .additionalInformation("existing information")
            .build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .hearings(List.of(selectedHearing))
            .build();
        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);

        PCSCase pcsCase = PCSCase.builder()
            .selectedHearingId("1")
            .hearing(Hearing.builder()
                .hearingId(1)
                .hearingSummaryMarkdown("existing hearing summary")
                .build())
            .partyMultiSelectionList(DynamicMultiSelectStringList.builder()
                .listItems(List.of(DynamicStringListElement.builder()
                    .code(UUID.randomUUID().toString())
                    .build()))
                .build())
            .build();

        // When
        hearingService.prepopulateEditableHearing(caseReference, pcsCase);

        // Then
        assertThat(pcsCase.getHearing().getNotes()).isEqualTo("existing notes");
        assertThat(pcsCase.getHearing().getHearingSummaryMarkdown()).isEqualTo("existing hearing summary");
    }

    @Test
    void shouldInitialiseEditableHearingAndPrepopulateWhenSelectedHearingChanges() {
        // Given
        long caseReference = 12345L;
        HearingEntity selectedHearing = HearingEntity.builder()
            .id(1)
            .type(HearingType.APPLICATION)
            .noticeWording(HearingNoticeWording.TPL)
            .hearingDate(LocalDateTime.of(2026, 8, 3, 14, 30))
            .durationDays(0)
            .durationHours(1)
            .durationMinutes(30)
            .notes("existing notes")
            .issueNotice(VerticalYesNo.NO)
            .additionalInformation("existing information")
            .build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .hearings(List.of(selectedHearing))
            .build();
        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);

        PCSCase pcsCase = PCSCase.builder()
            .partyMultiSelectionList(DynamicMultiSelectStringList.builder()
                .listItems(List.of(DynamicStringListElement.builder()
                    .code(UUID.randomUUID().toString())
                    .build()))
                .build())
            .build();

        // When
        hearingService.initialiseEditableHearing(caseReference, pcsCase, null);

        // Then
        assertThat(pcsCase.getSelectedHearingId()).isEqualTo("1");
        assertThat(pcsCase.getHearing().getNotes()).isEqualTo("existing notes");
        assertThat(pcsCase.getHearing().getAdditionalInformation()).isEqualTo("existing information");
    }

    @Test
    void shouldPrepopulateTheCancellationReasonFromItsKey() {
        // Given
        when(hearingRepository.findCancellationReasonLabel("CANC-1")).thenReturn(Optional.of("Case settled"));

        // When
        Hearing hearing = prepopulatedHearing(cancelledHearing("CANC-1", "old free text"));

        // Then
        assertThat(hearing.getCancellationReason()).isEqualTo("Case settled");
    }

    @Test
    void shouldPrepopulateTheLegacyCancellationReasonWhenThereIsNoKey() {
        // When
        Hearing hearing = prepopulatedHearing(cancelledHearing(null, "old free text"));

        // Then
        assertThat(hearing.getCancellationReason()).isEqualTo("old free text");
        verify(hearingRepository, never()).findCancellationReasonLabel(any());
    }

    @Test
    void shouldPrepopulateTheLegacyCancellationReasonWhenTheKeyIsNotFound() {
        // Given
        when(hearingRepository.findCancellationReasonLabel("UNKNOWN")).thenReturn(Optional.empty());

        // When
        Hearing hearing = prepopulatedHearing(cancelledHearing("UNKNOWN", "old free text"));

        // Then
        assertThat(hearing.getCancellationReason()).isEqualTo("old free text");
    }

    private Hearing prepopulatedHearing(HearingEntity selectedHearing) {
        long caseReference = 12345L;
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().hearings(List.of(selectedHearing)).build();
        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);
        PCSCase pcsCase = PCSCase.builder()
            .partyMultiSelectionList(DynamicMultiSelectStringList.builder()
                .listItems(List.of(DynamicStringListElement.builder().code(UUID.randomUUID().toString()).build()))
                .build())
            .build();

        hearingService.initialiseEditableHearing(caseReference, pcsCase, null);

        return pcsCase.getHearing();
    }

    private static HearingEntity cancelledHearing(String cancellationReasonKey, String cancellationReason) {
        return HearingEntity.builder()
            .id(1)
            .type(HearingType.APPLICATION)
            .hearingDate(LocalDateTime.of(2026, 8, 3, 14, 30))
            .durationDays(0)
            .durationHours(1)
            .durationMinutes(30)
            .caseManagementCancellationReasonKey(cancellationReasonKey)
            .cancellationReason(cancellationReason)
            .build();
    }

    @Test
    void shouldInitialiseEditableHearingAndPrepopulateWhenSelectedHearingIsAlreadySetButNoDraftExists() {
        // Given
        long caseReference = 12345L;
        HearingEntity selectedHearing = HearingEntity.builder()
            .id(1)
            .type(HearingType.APPLICATION)
            .noticeWording(HearingNoticeWording.TPL)
            .hearingDate(LocalDateTime.of(2026, 8, 3, 14, 30))
            .durationDays(0)
            .durationHours(1)
            .durationMinutes(30)
            .notes("existing notes")
            .issueNotice(VerticalYesNo.NO)
            .additionalInformation("existing information")
            .build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .hearings(List.of(selectedHearing))
            .build();
        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);

        PCSCase pcsCase = PCSCase.builder()
            .selectedHearingId("1")
            .partyMultiSelectionList(DynamicMultiSelectStringList.builder()
                .listItems(List.of(DynamicStringListElement.builder()
                    .code(UUID.randomUUID().toString())
                    .build()))
                .build())
            .build();

        // When
        hearingService.initialiseEditableHearing(caseReference, pcsCase, "1");

        // Then
        assertThat(pcsCase.getSelectedHearingId()).isEqualTo("1");
        assertThat(pcsCase.getHearing().getNotes()).isEqualTo("existing notes");
        assertThat(pcsCase.getHearing().getAdditionalInformation()).isEqualTo("existing information");
    }

    @Test
    void shouldInitialiseEditableHearingAndPrepopulateWhenRetainedDraftIsEmpty() {
        // Given
        long caseReference = 12345L;
        HearingEntity selectedHearing = HearingEntity.builder()
            .id(1)
            .type(HearingType.APPLICATION)
            .noticeWording(HearingNoticeWording.TPL)
            .hearingDate(LocalDateTime.of(2026, 8, 3, 14, 30))
            .durationDays(0)
            .durationHours(1)
            .durationMinutes(30)
            .notes("existing notes")
            .issueNotice(VerticalYesNo.NO)
            .additionalInformation("existing information")
            .build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .hearings(List.of(selectedHearing))
            .build();
        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);

        PCSCase pcsCase = PCSCase.builder()
            .selectedHearingId("1")
            .manageHearingDraft(Hearing.builder().build())
            .partyMultiSelectionList(DynamicMultiSelectStringList.builder()
                .listItems(List.of(DynamicStringListElement.builder()
                    .code(UUID.randomUUID().toString())
                    .build()))
                .build())
            .build();

        // When
        hearingService.initialiseEditableHearing(caseReference, pcsCase, "1");

        // Then
        assertThat(pcsCase.getSelectedHearingId()).isEqualTo("1");
        assertThat(pcsCase.getHearing().getNotes()).isEqualTo("existing notes");
        assertThat(pcsCase.getHearing().getAdditionalInformation()).isEqualTo("existing information");
    }

    @Test
    void shouldInitialiseEditableHearingWithoutReplacingDraftChangesWhenSelectedHearingIsUnchanged() {
        // Given
        long caseReference = 12345L;
        HearingEntity selectedHearing = HearingEntity.builder()
            .id(1)
            .type(HearingType.APPLICATION)
            .noticeWording(HearingNoticeWording.TPL)
            .hearingDate(LocalDateTime.of(2026, 8, 3, 14, 30))
            .durationDays(0)
            .durationHours(1)
            .durationMinutes(30)
            .notes("existing notes")
            .issueNotice(VerticalYesNo.NO)
            .additionalInformation("existing information")
            .build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .hearings(List.of(selectedHearing))
            .build();
        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);

        PCSCase pcsCase = PCSCase.builder()
            .selectedHearingId("1")
            .manageHearingDraft(Hearing.builder()
                .notes("draft notes")
                .additionalInformation("draft information")
                .build())
            .build();

        // When
        hearingService.initialiseEditableHearing(caseReference, pcsCase, "1");

        // Then
        assertThat(pcsCase.getSelectedHearingId()).isEqualTo("1");
        assertThat(pcsCase.getHearing().getNotes()).isEqualTo("draft notes");
        assertThat(pcsCase.getHearing().getAdditionalInformation()).isEqualTo("draft information");
    }

    @Test
    void shouldNotInitialiseEditableHearingWithoutExistingHearing() {
        // Given
        long caseReference = 12345L;
        PCSCase pcsCase = PCSCase.builder()
            .selectedHearingId("1")
            .manageHearingDraft(Hearing.builder().build())
            .build();

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().build();
        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);

        // When
        hearingService.initialiseEditableHearing(caseReference, pcsCase, "1");

        // Then
        assertThat(pcsCase.getHearing()).isNull();
    }

    @Test
    void shouldNotInitialiseEditableHearingWithACancelledHearing() {
        // Given
        long caseReference = 12345L;
        HearingEntity selectedHearing = HearingEntity.builder()
            .id(1)
            .type(HearingType.APPLICATION)
            .noticeWording(HearingNoticeWording.TPL)
            .hearingDate(LocalDateTime.of(2026, 8, 3, 14, 30))
            .durationDays(0)
            .durationHours(1)
            .durationMinutes(30)
            .notes("existing notes")
            .issueNotice(VerticalYesNo.NO)
            .additionalInformation("existing information")
            .cancelled(true)
            .build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .hearings(List.of(selectedHearing))
            .build();
        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);

        PCSCase pcsCase = PCSCase.builder()
            .manageHearingDraft(Hearing.builder().build())
            .partyMultiSelectionList(DynamicMultiSelectStringList.builder()
                                         .listItems(List.of(DynamicStringListElement.builder()
                                                                .code(UUID.randomUUID().toString())
                                                                .build()))
                                         .build())
            .build();

        // When
        hearingService.initialiseEditableHearing(caseReference, pcsCase, null);

        // Then
        assertThat(pcsCase.getSelectedHearingId()).isNull();
        assertThat(pcsCase.getHearing()).isNull();
    }

    @Test
    void shouldNotInitialiseEditableHearingWithANullHearingDate() {
        // Given
        long caseReference = 12345L;
        HearingEntity selectedHearing = HearingEntity.builder()
            .id(1)
            .type(HearingType.APPLICATION)
            .noticeWording(HearingNoticeWording.TPL)
            .durationDays(0)
            .durationHours(1)
            .durationMinutes(30)
            .notes("existing notes")
            .issueNotice(VerticalYesNo.NO)
            .additionalInformation("existing information")
            .build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .hearings(List.of(selectedHearing))
            .build();
        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);

        PCSCase pcsCase = PCSCase.builder()
            .manageHearingDraft(Hearing.builder().build())
            .partyMultiSelectionList(DynamicMultiSelectStringList.builder()
                                         .listItems(List.of(DynamicStringListElement.builder()
                                                                .code(UUID.randomUUID().toString())
                                                                .build()))
                                         .build())
            .build();

        // When
        hearingService.initialiseEditableHearing(caseReference, pcsCase, null);

        // Then
        assertThat(pcsCase.getSelectedHearingId()).isNull();
        assertThat(pcsCase.getHearing()).isNull();
    }

    @Test
    void shouldStoreDraftHearingForm() {
        // Given
        DynamicMultiSelectStringList selectedParties = DynamicMultiSelectStringList.builder()
            .value(List.of(DynamicStringListElement.builder()
                .code(UUID.randomUUID().toString())
                .build()))
            .build();
        PCSCase pcsCase = PCSCase.builder()
            .hearing(Hearing.builder()
                .notes("draft notes")
                .additionalInformation("draft information")
                .build())
            .partyMultiSelectionList(selectedParties)
            .build();

        // When
        hearingService.storeDraftHearingForm(pcsCase);

        // Then
        assertThat(pcsCase.getManageHearingDraft()).usingRecursiveComparison()
            .isEqualTo(pcsCase.getHearing());
        assertThat(pcsCase.getMhDraftPartyList()).isSameAs(selectedParties);
    }

    @Test
    void shouldBuildPartyListBeforePreselectingNoticeRecipientsWhenPartyListIsMissing() {
        // Given
        long caseReference = 12345L;
        UUID selectedPartyId = UUID.randomUUID();
        PartyEntity selectedParty = PartyEntity.builder()
            .id(selectedPartyId)
            .firstName("Claimant")
            .lastName("One")
            .build();
        PartyEntity removedParty = PartyEntity.builder()
            .id(UUID.randomUUID())
            .firstName("Removed")
            .lastName("Defendant")
            .removed(true)
            .build();
        ClaimEntity mainClaim = ClaimEntity.builder()
            .claimParties(List.of(
                ClaimPartyEntity.builder()
                    .role(PartyRole.CLAIMANT)
                    .party(selectedParty)
                    .build(),
                ClaimPartyEntity.builder()
                    .role(PartyRole.DEFENDANT)
                    .party(removedParty)
                    .build()))
            .build();
        HearingEntity selectedHearing = HearingEntity.builder()
            .id(1)
            .type(HearingType.APPLICATION)
            .noticeWording(HearingNoticeWording.RES)
            .hearingDate(LocalDateTime.of(2026, 8, 3, 14, 30))
            .durationDays(1)
            .durationHours(2)
            .durationMinutes(45)
            .issueNotice(VerticalYesNo.YES)
            .isWithoutNotice(VerticalYesNo.YES)
            .build();

        HearingNoticePartyEntity hearingNoticeParty = HearingNoticePartyEntity.builder()
            .party(PartyEntity.builder().id(selectedPartyId).build())
            .hearing(selectedHearing)
            .build();
        selectedHearing.setHearingNoticeParties(new ArrayList<>(List.of(hearingNoticeParty)));

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .claims(List.of(mainClaim))
            .hearings(List.of(selectedHearing))
            .build();
        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);
        when(partyService.getPartyName(selectedParty)).thenReturn("Claimant One");
        when(partyService.getPartyLabel(mainClaim, selectedPartyId)).thenReturn("Claimant 1");

        PCSCase pcsCase = PCSCase.builder()
            .selectedHearingId("1")
            .hearing(Hearing.builder().build())
            .build();

        // When
        hearingService.prepopulateEditableHearing(caseReference, pcsCase);

        // Then
        assertThat(pcsCase.getPartyMultiSelectionList()).isNotNull();
        assertThat(pcsCase.getPartyMultiSelectionList().getListItems())
            .extracting(DynamicStringListElement::getCode)
            .containsExactly(selectedPartyId.toString());
        assertThat(pcsCase.getPartyMultiSelectionList().getValue())
            .extracting(DynamicStringListElement::getCode)
            .containsExactly(selectedPartyId.toString());
    }

    @Test
    void shouldUpdateHearingNoticePartiesFromSelectedDynamicMultiSelectValues() {
        // Given
        UUID partyId = UUID.randomUUID();
        Hearing hearing = Hearing.builder()
            .type(HearingType.APPLICATION)
            .noticeWording(HearingNoticeWording.TPL)
            .date(LocalDateTime.of(2026, 4, 5, 11, 30, 0))
            .durationDays(0)
            .durationHours(1f)
            .durationMinutes(0f)
            .issueNotice(VerticalYesNo.YES)
            .isWithoutNotice(VerticalYesNo.YES)
            .build();

        HearingEntity selectedHearing = HearingEntity.builder()
            .id(10)
            .hearingNoticeParties(new ArrayList<>())
            .build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .hearings(List.of(selectedHearing))
            .build();
        long caseReference = 12345L;
        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);

        PartyEntity partyEntity = PartyEntity.builder().id(partyId).build();
        when(partyRepository.findAllById(Set.of(partyId))).thenReturn(List.of(partyEntity));

        PCSCase pcsCase = PCSCase.builder()
            .selectedHearingId("10")
            .partyMultiSelectionList(DynamicMultiSelectStringList.builder()
                .value(List.of(DynamicStringListElement.builder()
                    .code(partyId.toString())
                    .build()))
                .build())
            .hearing(hearing)
            .build();

        // When
        hearingService.updateHearing(caseReference, pcsCase, false);

        ArgumentCaptor<HearingEntity> hearingEntityCaptor = ArgumentCaptor.forClass(HearingEntity.class);
        verify(hearingRepository).save(hearingEntityCaptor.capture());

        // Then
        assertThat(hearingEntityCaptor.getValue().getHearingNoticeParties().getFirst().getParty())
            .isEqualTo(partyEntity);
    }

    @Test
    void shouldNotUpdateHearingNoticePartiesWithRemovedSelectedParty() {
        UUID activePartyId = UUID.randomUUID();
        UUID removedPartyId = UUID.randomUUID();
        Hearing hearing = Hearing.builder()
            .type(HearingType.APPLICATION)
            .noticeWording(HearingNoticeWording.TPL)
            .date(LocalDateTime.of(2026, 4, 5, 11, 30, 0))
            .durationDays(0)
            .durationHours(1f)
            .durationMinutes(0f)
            .issueNotice(VerticalYesNo.YES)
            .isWithoutNotice(VerticalYesNo.YES)
            .build();

        HearingEntity selectedHearing = HearingEntity.builder()
            .id(10)
            .hearingNoticeParties(new ArrayList<>())
            .build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .hearings(List.of(selectedHearing))
            .build();
        long caseReference = 12345L;
        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);

        PartyEntity activeParty = PartyEntity.builder().id(activePartyId).build();
        PartyEntity removedParty = PartyEntity.builder().id(removedPartyId).removed(true).build();
        when(partyRepository.findAllById(Set.of(activePartyId, removedPartyId)))
            .thenReturn(List.of(activeParty, removedParty));

        PCSCase pcsCase = PCSCase.builder()
            .selectedHearingId("10")
            .partyMultiSelectionList(DynamicMultiSelectStringList.builder()
                .value(List.of(
                    DynamicStringListElement.builder().code(activePartyId.toString()).build(),
                    DynamicStringListElement.builder().code(removedPartyId.toString()).build()))
                .build())
            .hearing(hearing)
            .build();

        hearingService.updateHearing(caseReference, pcsCase, false);

        verify(hearingRepository).save(selectedHearing);
        assertThat(selectedHearing.getHearingNoticeParties())
            .extracting(HearingNoticePartyEntity::getParty)
            .containsExactly(activeParty);
    }

    @Test
    void shouldCancelHearing() {
        // Given
        int hearingId = 5678;
        String expectedCancellationReason = "some cancellation reason";

        Hearing hearing = Hearing.builder()
            .hearingId(hearingId)
            .cancellationReason(expectedCancellationReason)
            .build();
        HearingEntity hearingEntity = HearingEntity.builder().id(hearingId)
            .hearingDate(LocalDateTime.of(2026, 8, 3, 10, 0)).build();
        when(pcsCaseService.loadCase(12345L)).thenReturn(PcsCaseEntity.builder()
            .hearings(List.of(hearingEntity)).build());

        // When
        hearingService.cancelHearing(12345L,
            PCSCase.builder().selectedHearingId(String.valueOf(hearingId)).hearing(hearing).build());

        // Then
        assertThat(hearingEntity.getCancelled()).isTrue();
        assertThat(hearingEntity.getCancellationReason()).isEqualTo(expectedCancellationReason);
    }

    @Test
    void shouldThrowHearingNotFoundExceptionWhenCancellingMissingHearing() {
        // Given
        int hearingId = 5678;

        Hearing hearing = Hearing.builder()
            .hearingId(hearingId)
            .build();

        when(pcsCaseService.loadCase(12345L)).thenReturn(PcsCaseEntity.builder().build());

        // When
        Throwable throwable = catchThrowable(() -> hearingService.cancelHearing(12345L,
            PCSCase.builder().selectedHearingId(String.valueOf(hearingId)).hearing(hearing).build()));

        // Then
        assertThat(throwable)
            .isInstanceOf(HearingNotFoundException.class)
            .hasMessage("Select an available hearing on this case");
    }

    @Test
    void shouldUpdateHearingWithAdditionalNoticeParties() {
        // Given
        final Hearing hearing = Hearing.builder()
            .type(HearingType.OTHER)
            .otherHearingType("updated other hearing type")
            .noticeWording(HearingNoticeWording.RES)
            .date(LocalDateTime.of(2026, 3, 4, 10, 15, 0))
            .durationDays(2)
            .durationHours(3f)
            .durationMinutes(45f)
            .notes("updated notes")
            .issueNotice(VerticalYesNo.YES)
            .isWithoutNotice(VerticalYesNo.YES)
            .additionalInformation("updated additional information")
            .build();

        final UUID existingPartyId = UUID.randomUUID();
        final UUID newPartyId = UUID.randomUUID();
        final DynamicMultiSelectStringList partyList = DynamicMultiSelectStringList.builder()
            .value(
                List.of(
                    DynamicStringListElement.builder().code(newPartyId.toString()).build(),
                    DynamicStringListElement.builder().code(existingPartyId.toString()).build()
                ))
            .build();

        final PCSCase pcsCase = PCSCase.builder()
            .selectedHearingId("2")
            .hearing(hearing)
            .partyMultiSelectionList(partyList)
            .build();

        final HearingEntity nonSelectedHearing = HearingEntity.builder()
            .id(1)
            .type(HearingType.POSSESSION)
            .hearingDate(LocalDateTime.of(2026, 2, 1, 9, 0, 0))
            .build();
        final HearingEntity selectedHearing = HearingEntity.builder()
            .id(2)
            .type(HearingType.APPLICATION)
            .otherHearingType("old other hearing type")
            .noticeWording(HearingNoticeWording.ADJ)
            .hearingDate(LocalDateTime.of(2026, 2, 2, 9, 0, 0))
            .durationDays(0)
            .durationHours(1)
            .durationMinutes(30)
            .notes("old notes")
            .issueNotice(VerticalYesNo.NO)
            .isWithoutNotice(VerticalYesNo.NO)
            .additionalInformation("old additional information")
            .build();

        final PartyEntity partyEntity1 = PartyEntity.builder().id(existingPartyId).build();
        final PartyEntity partyEntity2 = PartyEntity.builder().id(newPartyId).build();

        final HearingNoticePartyEntity hearingNoticeParty = HearingNoticePartyEntity.builder()
            .party(partyEntity1)
            .hearing(selectedHearing)
            .build();
        selectedHearing.setHearingNoticeParties(new ArrayList<>(List.of(hearingNoticeParty)));

        final PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .hearings(List.of(nonSelectedHearing, selectedHearing))
            .build();
        final long caseReference = 12345L;
        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);

        when(partyRepository.findAllById(Set.of(newPartyId))).thenReturn(List.of(partyEntity2));

        // When
        hearingService.updateHearing(caseReference, pcsCase, false);

        ArgumentCaptor<HearingEntity> hearingEntityCaptor = ArgumentCaptor.forClass(HearingEntity.class);
        verify(hearingRepository).save(hearingEntityCaptor.capture());

        assertThat(pcsCaseEntity.getHearings()).hasSize(2);
        assertThat(pcsCaseEntity.getHearings().getFirst()).isSameAs(nonSelectedHearing);

        // Then
        HearingEntity hearingEntity = hearingEntityCaptor.getValue();
        assertThat(hearingEntity.getId()).isEqualTo(2);
        assertThat(hearingEntity.getType()).isEqualTo(HearingType.OTHER);
        assertThat(hearingEntity.getOtherHearingType()).isEqualTo("updated other hearing type");
        assertThat(hearingEntity.getNoticeWording()).isEqualTo(HearingNoticeWording.RES);
        assertThat(hearingEntity.getHearingDate()).isEqualTo(LocalDateTime.of(2026, 3, 4, 10, 15, 0));
        assertThat(hearingEntity.getDurationDays()).isEqualTo(2);
        assertThat(hearingEntity.getDurationHours()).isEqualTo(3);
        assertThat(hearingEntity.getDurationMinutes()).isEqualTo(45);
        assertThat(hearingEntity.getNotes()).isEqualTo("updated notes");
        assertThat(hearingEntity.getIssueNotice()).isEqualTo(VerticalYesNo.YES);
        assertThat(hearingEntity.getIsWithoutNotice()).isEqualTo(VerticalYesNo.YES);
        assertThat(hearingEntity.getAdditionalInformation()).isEqualTo("updated additional information");
        assertThat(hearingEntity.getHearingNoticeParties()).hasSize(2);
        assertThat(hearingEntity.getHearingNoticeParties().getFirst().getParty()).isEqualTo(partyEntity1);
        assertThat(hearingEntity.getHearingNoticeParties().getLast().getParty()).isEqualTo(partyEntity2);
    }

    @Test
    void shouldGiveAnEditedHearingTheNextNoticeNumberOnTheCase() {
        // Given
        Hearing hearing = Hearing.builder()
            .type(HearingType.POSSESSION)
            .date(LocalDateTime.of(2026, 3, 4, 10, 15, 0))
            .durationDays(0)
            .durationHours(1f)
            .durationMinutes(0f)
            .issueNotice(VerticalYesNo.YES)
            .isWithoutNotice(VerticalYesNo.NO)
            .build();
        PCSCase pcsCase = PCSCase.builder()
            .selectedHearingId("1")
            .hearing(hearing)
            .build();

        HearingEntity editedHearing = HearingEntity.builder().id(1).noticeNumber(1).build();
        HearingEntity otherHearing = HearingEntity.builder().id(2).noticeNumber(2).build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .hearings(List.of(editedHearing, otherHearing))
            .build();
        long caseReference = 12345L;
        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);
        when(documentRepository.existsByHearing_IdAndTypeIn(1,
            List.of(DocumentType.NOTICE_OF_HEARING, DocumentType.HEARING_CHANGE_NOTICE))).thenReturn(true);

        // When
        hearingService.updateHearing(caseReference, pcsCase, false);

        // Then
        assertThat(editedHearing.getNoticeNumber()).isEqualTo(3);
        assertThat(otherHearing.getNoticeNumber()).isEqualTo(2);
    }

    @Test
    void shouldKeepNoticeNumberWhenEditedBeforeNoticeIsGenerated() {
        // Given
        Hearing hearing = Hearing.builder()
            .type(HearingType.POSSESSION)
            .date(LocalDateTime.of(2026, 3, 4, 10, 15, 0))
            .durationDays(0)
            .durationHours(1f)
            .durationMinutes(0f)
            .issueNotice(VerticalYesNo.YES)
            .isWithoutNotice(VerticalYesNo.NO)
            .build();
        PCSCase pcsCase = PCSCase.builder()
            .selectedHearingId("1")
            .hearing(hearing)
            .build();

        HearingEntity editedHearing = HearingEntity.builder().id(1).noticeNumber(1).build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .hearings(List.of(editedHearing))
            .build();
        long caseReference = 12345L;
        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);
        when(documentRepository.existsByHearing_IdAndTypeIn(1,
            List.of(DocumentType.NOTICE_OF_HEARING, DocumentType.HEARING_CHANGE_NOTICE))).thenReturn(false);

        // When
        hearingService.updateHearing(caseReference, pcsCase, false);

        // Then
        assertThat(editedHearing.getNoticeNumber()).isEqualTo(1);
    }

    @Test
    void shouldOfferOnlyFutureHearingsThatAreNotCancelled() {
        HearingEntity past = HearingEntity.builder().id(1).type(HearingType.POSSESSION)
            .hearingDate(LocalDateTime.of(2026, 8, 1, 9, 59)).build();
        HearingEntity startingNow = HearingEntity.builder().id(2).type(HearingType.POSSESSION)
            .hearingDate(LocalDateTime.of(2026, 8, 1, 10, 0)).build();
        HearingEntity cancelledFuture = HearingEntity.builder().id(3).type(HearingType.POSSESSION)
            .hearingDate(LocalDateTime.of(2026, 9, 1, 10, 0)).cancelled(true).build();
        HearingEntity undated = HearingEntity.builder().id(4).type(HearingType.POSSESSION).build();

        var selection = hearingService.buildHearingSelection(PcsCaseEntity.builder()
            .hearings(List.of(past, startingNow, cancelledFuture, undated)).build());

        assertThat(selection.getListItems()).extracting(DynamicStringListElement::getCode).containsExactly("2");
        assertThat(selection.getValueCode()).isEqualTo("2");
    }
}
