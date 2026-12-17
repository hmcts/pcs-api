package uk.gov.hmcts.reform.pcs.util;

import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.task.SchedulableInstance;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.ClaimPartyOrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.OrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.repository.DraftCaseDataRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PartyAccessCodeRepository;
import uk.gov.hmcts.reform.pcs.ccd.model.RoleAssignmentTaskData;
import uk.gov.hmcts.reform.pcs.ccd.repository.legalrepresentative.ClaimPartyOrganisationRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RevokeAccessHelperTest {

    @InjectMocks
    private RevokeAccessHelper revokeAccessHelper;

    @Mock
    private ClaimPartyOrganisationRepository claimPartyOrganisationRepository;

    @Mock
    private DraftCaseDataRepository draftCaseDataRepository;

    @Mock
    private SchedulerClient schedulerClient;

    @Mock
    private PartyAccessCodeRepository partyAccessCodeRepository;

    @Captor
    private ArgumentCaptor<List<ClaimPartyOrganisationEntity>> saveAllCaptor;

    @Test
    void withdrawOutgoingOrganisationsAccess_WithOtherDefendants_DoesNotScheduleRoleRevocation() {
        // given
        long caseReference = 123L;
        UUID partyId = UUID.randomUUID();

        PcsCaseEntity caseEntity = PcsCaseEntity.builder().caseReference(caseReference).build();

        OrganisationEntity lro = OrganisationEntity.builder()
            .id(Integer.valueOf(1))
            .build();

        PartyEntity defendant = PartyEntity.builder().id(partyId).build();

        ClaimPartyOrganisationEntity plro = ClaimPartyOrganisationEntity.builder()
            .party(defendant)
            .organisation(lro)
            .active(YesOrNo.YES)
            .startDate(Instant.now())
            .build();


        when(claimPartyOrganisationRepository
            .findAllActiveByPartyIdLegalRepresentativeOrganisationIdAndCase(
                defendant.getId(), lro.getId(), caseReference))
            .thenReturn(List.of(plro));

        // when
        revokeAccessHelper.withdrawOutgoingOrganisationsAccessToRespondToClaim(caseEntity, lro, defendant);

        // then - draft deletion always called
        verify(draftCaseDataRepository).deleteByCaseReferenceAndEventIdAndOrganisationIdAndPartyId(
            eq(caseReference),
            eq(EventId.respondPossessionClaim),
            eq(String.valueOf(lro.getOrganisationId())),
            eq(defendant.getId())
        );

        // no role revocation should be scheduled because organisation represents other defendants
        verify(schedulerClient, never()).scheduleIfNotExists(any());

        // entities should be invalidated and saved
        verify(claimPartyOrganisationRepository).saveAll(saveAllCaptor.capture());
        List<ClaimPartyOrganisationEntity> saved = saveAllCaptor.getValue();
        assertNotNull(saved);
        assertEquals(1, saved.size());
        ClaimPartyOrganisationEntity savedEntity = saved.getFirst();
        assertEquals(YesOrNo.NO, savedEntity.getActive());
        assertNotNull(savedEntity.getEndDate());
    }

    @Test
    void withdrawOutgoingOrganisationsAccess_WithNoOtherDefendants_InvalidatesEntities() {
        // given
        long caseReference = 456L;
        UUID partyId = UUID.randomUUID();

        PcsCaseEntity caseEntity = PcsCaseEntity.builder().caseReference(caseReference).build();

        UUID lrId1 = UUID.randomUUID();
        UUID lrId2 = UUID.randomUUID();

        OrganisationEntity lro = OrganisationEntity.builder()
            .id(Integer.valueOf(1))
            .build();

        PartyEntity defendant = PartyEntity.builder().id(partyId).build();

        ClaimPartyOrganisationEntity plro = ClaimPartyOrganisationEntity.builder()
            .party(defendant)
            .organisation(lro)
            .active(YesOrNo.YES)
            .startDate(Instant.now())
            .build();

        when(claimPartyOrganisationRepository
            .findAllActiveByPartyIdLegalRepresentativeOrganisationIdAndCase(
                defendant.getId(), lro.getId(), caseReference))
            .thenReturn(List.of(plro));

        // when
        revokeAccessHelper.withdrawOutgoingOrganisationsAccessToRespondToClaim(caseEntity, lro, defendant);

        // then - draft deletion called
        verify(draftCaseDataRepository).deleteByCaseReferenceAndEventIdAndOrganisationIdAndPartyId(
            eq(caseReference),
            eq(EventId.respondPossessionClaim),
            eq(String.valueOf(lro.getOrganisationId())),
            eq(defendant.getId())
        );

        // entities should be invalidated and saved
        verify(claimPartyOrganisationRepository).saveAll(saveAllCaptor.capture());
        List<ClaimPartyOrganisationEntity> saved = saveAllCaptor.getValue();
        assertNotNull(saved);
        assertEquals(1, saved.size());
        ClaimPartyOrganisationEntity savedEntity = saved.getFirst();
        assertEquals(YesOrNo.NO, savedEntity.getActive());
        assertNotNull(savedEntity.getEndDate());
    }

    @Test
    void revokeDefendantsAccess_withIdamId_revokesRole_deletesDrafts_and_deletesAccessCode() {
        // given
        long caseReference = 789L;
        UUID caseId = UUID.randomUUID();
        UUID partyId = UUID.randomUUID();
        String idamId = UUID.randomUUID().toString();

        PcsCaseEntity caseEntity = PcsCaseEntity.builder()
            .caseReference(caseReference)
            .id(caseId)
            .build();

        PartyEntity defendant = PartyEntity.builder()
            .id(partyId)
            .idamId(idamId)
            .build();

        // when
        revokeAccessHelper.closeDefendantsSelfRepresentation(caseEntity, defendant);

        // then
        ArgumentCaptor<SchedulableInstance<?>> scheduledCaptor = ArgumentCaptor.forClass(SchedulableInstance.class);
        verify(schedulerClient).scheduleIfNotExists(scheduledCaptor.capture());
        assertEquals("revoke-defendant-" + caseReference + "-" + idamId,
                     scheduledCaptor.getValue().getTaskInstance().getId());
        RoleAssignmentTaskData scheduledData =
            (RoleAssignmentTaskData) scheduledCaptor.getValue().getTaskInstance().getData();
        assertEquals(idamId, scheduledData.getUserId());
        assertEquals(UserRole.DEFENDANT, scheduledData.getRole());
        assertEquals(String.valueOf(caseReference), scheduledData.getCaseReference());
        verify(draftCaseDataRepository).deleteByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNull(
            eq(caseReference), eq(EventId.respondPossessionClaim), eq(idamId));
        verify(partyAccessCodeRepository).deleteByPcsCase_IdAndParty_Id(eq(caseEntity.getId()), eq(defendant.getId()));
    }

    @Test
    void revokeDefendantsAccess_withoutIdamId_onlyDeletesAccessCode() {
        // given
        long caseReference = 999L;
        UUID caseId = UUID.randomUUID();
        UUID partyId = UUID.randomUUID();

        PcsCaseEntity caseEntity = PcsCaseEntity.builder()
            .caseReference(caseReference)
            .id(caseId)
            .build();

        PartyEntity defendant = PartyEntity.builder()
            .id(partyId)
            .idamId(null)
            .build();

        // when
        revokeAccessHelper.closeDefendantsSelfRepresentation(caseEntity, defendant);

        // then
        verify(schedulerClient, never()).scheduleIfNotExists(any());
        verify(draftCaseDataRepository, never()).deleteByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNull(
            eq(caseReference), eq(EventId.respondPossessionClaim), any());
        verify(partyAccessCodeRepository).deleteByPcsCase_IdAndParty_Id(eq(caseEntity.getId()), eq(defendant.getId()));
    }
}



