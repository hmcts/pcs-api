package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.entity.DraftCaseDataEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.repository.DraftCaseDataRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.EnforcementOrderRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.AWAITING_SUBMISSION_TO_HMCTS;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.REQUESTED_FOR_DELETION;

@SpringBootTest
@ActiveProfiles("integration")
@Transactional
@DisplayName("Enforcement drafts entering breathing space")
class EnforcementBreathingSpaceIT extends AbstractPostgresContainerIT {

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PcsCaseRepository pcsCaseRepository;

    @Autowired
    private PcsCaseService pcsCaseService;

    @Autowired
    private EnforcementOrderRepository enforcementOrderRepository;

    @Autowired
    private DraftCaseDataRepository draftCaseDataRepository;

    @Autowired
    private EnforcementApplicationService underTest;

    @Test
    @DisplayName("deletes the linked draft and marks the application for deletion")
    void shouldDeleteLinkedDraftAndRequestDeletion() {
        // Given
        long caseReference = 3000000000000001L;
        EnforcementApplicationEntity application = saveApplicationWithLinkedDraft(caseReference);
        final int draftId = linkedDraftId(application);

        // When
        underTest.updateStatesForBreathingSpace(caseReference);
        entityManager.flush();
        entityManager.clear();

        // Then
        assertThat(draftCaseDataRepository.existsById(draftId)).isFalse();
        EnforcementApplicationEntity reloaded = enforcementOrderRepository.findById(application.getId()).orElseThrow();
        assertThat(reloaded.getState()).isEqualTo(REQUESTED_FOR_DELETION);
        assertThat(reloaded.getDraftCaseData()).isNull();
    }

    @Test
    @DisplayName("still saves when the case's applications were loaded earlier in the same transaction")
    void shouldSaveWhenApplicationsAlreadyLoadedInTransaction() {
        // Given
        long caseReference = 3000000000000002L;
        EnforcementApplicationEntity application = saveApplicationWithLinkedDraft(caseReference);
        final int draftId = linkedDraftId(application);
        // As a caller would that read the case before entering breathing space.
        pcsCaseService.loadCase(caseReference).getEnforcementApplications()
            .forEach(order -> order.getDraftCaseData().getId());

        // When
        underTest.updateStatesForBreathingSpace(caseReference);
        entityManager.flush();
        entityManager.clear();

        // Then
        assertThat(draftCaseDataRepository.existsById(draftId)).isFalse();
        EnforcementApplicationEntity reloaded = enforcementOrderRepository.findById(application.getId()).orElseThrow();
        assertThat(reloaded.getState()).isEqualTo(REQUESTED_FOR_DELETION);
    }

    private EnforcementApplicationEntity saveApplicationWithLinkedDraft(long caseReference) {
        PcsCaseEntity pcsCase = pcsCaseRepository.saveAndFlush(
            PcsCaseEntity.builder().caseReference(caseReference).build());
        final EnforcementApplicationEntity application = enforcementOrderRepository.saveAndFlush(
            EnforcementApplicationEntity.builder()
                .pcsCase(pcsCase)
                .enforcementOrder(EnforcementOrder.builder().build())
                .state(AWAITING_SUBMISSION_TO_HMCTS)
                .build());

        DraftCaseDataEntity draft = new DraftCaseDataEntity();
        draft.setCaseReference(caseReference);
        draft.setCaseData("{}");
        draft.setEventId(EventId.enforceTheOrder);
        draft.setIdamUserId(UUID.randomUUID().toString());
        draft.setOrganisationId("ORG1");
        DraftCaseDataEntity savedDraft = draftCaseDataRepository.saveAndFlush(draft);

        entityManager.createNativeQuery(
                "UPDATE public.enf_application SET draft_case_data_id = :draftId WHERE id = :id")
            .setParameter("draftId", savedDraft.getId())
            .setParameter("id", application.getId())
            .executeUpdate();
        entityManager.clear();
        return application;
    }

    private int linkedDraftId(EnforcementApplicationEntity application) {
        EnforcementState state = enforcementOrderRepository.findById(application.getId()).orElseThrow().getState();
        assertThat(state).isEqualTo(AWAITING_SUBMISSION_TO_HMCTS);
        Integer draftId = enforcementOrderRepository.findDraftCaseDataIdsByIdIn(List.of(application.getId()))
            .getFirst();
        entityManager.clear();
        return draftId;
    }
}
