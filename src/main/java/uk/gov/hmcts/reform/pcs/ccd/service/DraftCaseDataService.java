package uk.gov.hmcts.reform.pcs.ccd.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import jakarta.persistence.OptimisticLockException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.PossessionClaimResponse;
import uk.gov.hmcts.reform.pcs.ccd.entity.DraftCaseDataEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.repository.DraftCaseDataRepository;
import uk.gov.hmcts.reform.pcs.exception.DraftVersionConflictException;
import uk.gov.hmcts.reform.pcs.exception.OrganisationDetailsException;
import uk.gov.hmcts.reform.pcs.exception.SecurityContextException;
import uk.gov.hmcts.reform.pcs.exception.UnsubmittedDataException;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

@Service
@Slf4j
public class DraftCaseDataService {

    private final DraftCaseDataRepository draftCaseDataRepository;
    private final OrganisationService organisationService;
    private final ObjectMapper objectMapper;
    private final DraftCaseJsonMerger draftCaseJsonMerger;
    private final SecurityContextService securityContextService;
    private final TransactionTemplate transactionTemplate;

    private static final int LAST_WRITE_WINS_ATTEMPTS = 3;

    public DraftCaseDataService(DraftCaseDataRepository draftCaseDataRepository,
                                OrganisationService organisationService,
                                @Qualifier("draftCaseDataObjectMapper") ObjectMapper objectMapper,
                                DraftCaseJsonMerger draftCaseJsonMerger,
                                SecurityContextService securityContextService,
                                TransactionTemplate transactionTemplate) {
        this.draftCaseDataRepository = draftCaseDataRepository;
        this.organisationService = organisationService;
        this.objectMapper = objectMapper;
        this.draftCaseJsonMerger = draftCaseJsonMerger;
        this.securityContextService = securityContextService;
        this.transactionTemplate = transactionTemplate;
    }

    private String getCurrentUserId() {
        return securityContextService.toUserId(securityContextService.getCurrentUserDetails().getUid());
    }

    /**
     * Org users share one draft; citizens keep their own. Keyed on the caller's org,
     * so another organisation can never read it.
     */
    private Optional<String> currentUserOrganisationId() {
        if (securityContextService.isCitizen()) {
            return Optional.empty();
        }
        try {
            return Optional.ofNullable(organisationService.requireOrganisationIdForCurrentUser());
        } catch (OrganisationDetailsException | SecurityContextException ex) {
            throw new UnsubmittedDataException(
                "Could not determine the organisation this draft belongs to", ex);
        }
    }

    private Optional<DraftCaseDataEntity> findDraft(long caseReference, EventId eventId, String userId,
                                                    Optional<String> organisationId) {
        return organisationId
            .map(orgId -> draftCaseDataRepository
                .findByCaseReferenceAndEventIdAndOrganisationIdAndPartyIdIsNull(caseReference, eventId, orgId)
                .or(() -> adoptUserKeyedDraft(caseReference, eventId, userId, orgId)))
            .orElseGet(() -> draftCaseDataRepository
                .findByCaseReferenceAndEventIdAndIdamUserIdAndPartyIdIsNull(caseReference, eventId, userId));
    }

    private Optional<DraftCaseDataEntity> findDraftForUpdate(long caseReference, EventId eventId, String userId,
                                                             Optional<String> organisationId) {
        return organisationId
            .map(orgId -> draftCaseDataRepository.lockByOrganisation(caseReference, eventId, orgId)
                .or(() -> draftCaseDataRepository.lockByUser(caseReference, eventId, userId)
                    .map(draft -> {
                        draft.setOrganisationId(orgId);
                        return draft;
                    })))
            .orElseGet(() -> draftCaseDataRepository.lockByUser(caseReference, eventId, userId));
    }

    /** Pre-org-keying drafts carry no org and would be missed; the first open adopts the row. */
    private Optional<DraftCaseDataEntity> adoptUserKeyedDraft(long caseReference, EventId eventId, String userId,
                                                              String organisationId) {
        return draftCaseDataRepository
            .findByCaseReferenceAndEventIdAndIdamUserIdAndPartyIdIsNull(caseReference, eventId, userId)
            .map(draft -> {
                draft.setOrganisationId(organisationId);
                return draftCaseDataRepository.save(draft);
            });
    }

    /** Counts a not-yet-adopted draft too, so the dashboard matches what opening will find. */
    private boolean draftExists(long caseReference, EventId eventId, String userId,
                                Optional<String> organisationId) {
        return organisationId
            .map(orgId -> draftCaseDataRepository
                .existsByCaseReferenceAndEventIdAndOrganisationIdAndPartyIdIsNull(caseReference, eventId, orgId))
            .orElse(false)
            || draftCaseDataRepository
                .existsByCaseReferenceAndEventIdAndIdamUserIdAndPartyIdIsNull(caseReference, eventId, userId);
    }

    /**
     * Every document URL in the drafts on this case that the current user, or their organisation, owns. The data
     * store looks for a document's document_url anywhere in the case data before CDAM serves it, so this looks
     * through the stored drafts the same way.
     */
    public List<String> getOwnDraftDocumentUrls(long caseReference) {
        String userId;
        try {
            userId = securityContextService.getCurrentUserId();
        } catch (SecurityContextException e) {
            log.warn("No current user, so no draft uploads returned for case {}", caseReference, e);
            return List.of();
        }
        // IDAM ids are opaque: legacy accounts have numeric ones, so only a missing id means there is no owner.
        if (userId == null || userId.isBlank()) {
            return List.of();
        }
        return draftCaseDataRepository
            .findCaseDataOwnedBy(caseReference, userId, organisationService.getOrganisationIdForCurrentUser())
            .stream()
            .flatMap(caseData -> documentUrls(caseData).stream())
            .distinct()
            .toList();
    }

    private List<String> documentUrls(String caseData) {
        try {
            return caseData == null ? List.of() : objectMapper.readTree(caseData).findValuesAsText("document_url");
        } catch (JsonProcessingException e) {
            log.error("Could not read the documents in a draft", e);
            return List.of();
        }
    }

    public Optional<PCSCase> getUnsubmittedCaseData(long caseReference, EventId eventId) {
        String userId = getCurrentUserId();
        Optional<String> organisationId = currentUserOrganisationId();

        return getUnsubmittedCaseDataInternal(
            DraftCaseData.builder().caseReference(caseReference).eventId(eventId).userId(userId).build(),
            () -> findDraft(caseReference, eventId, userId, organisationId)
        );
    }

    public Optional<PCSCase> getUnsubmittedCaseData(long caseReference,
                                                    EventId eventId,
                                                    UUID partyId,
                                                    String legalRepresentativeOrganisationId) {

        return getUnsubmittedCaseDataInternal(
            DraftCaseData.builder().caseReference(caseReference).eventId(eventId)
                .organisationId(legalRepresentativeOrganisationId).partyId(partyId).build(),
            () -> draftCaseDataRepository
                .findByCaseReferenceAndEventIdAndOrganisationIdAndPartyId(
                    caseReference,
                    eventId,
                    legalRepresentativeOrganisationId,
                    partyId
                )
        );
    }

    public Optional<String> getUnsubmittedCaseDataJson(long caseReference, EventId eventId) {
        String userId = getCurrentUserId();
        Optional<String> organisationId = currentUserOrganisationId();

        return findDraft(caseReference, eventId, userId, organisationId).map(DraftCaseDataEntity::getCaseData);
    }

    @Transactional
    public int discardAllUnsubmittedEventData(long caseReference, EventId eventId) {
        return draftCaseDataRepository.deleteByCaseReferenceAndEventId(caseReference, eventId);
    }

    public boolean hasUnsubmittedCaseData(long caseReference, EventId eventId) {
        String userId = getCurrentUserId();
        Optional<String> organisationId = currentUserOrganisationId();

        return hasUnsubmittedCaseDataInternal(
            DraftCaseData.builder().caseReference(caseReference).eventId(eventId).userId(userId).build(),
            () -> draftExists(caseReference, eventId, userId, organisationId)
        );
    }

    public boolean hasUnsubmittedCaseData(long caseReference,
                                          EventId eventId,
                                          UUID partyId,
                                          String legalRepresentativeOrganisationId) {

        return hasUnsubmittedCaseDataInternal(
            DraftCaseData.builder().caseReference(caseReference).eventId(eventId).partyId(partyId)
                .organisationId(legalRepresentativeOrganisationId).build(),
            () -> draftCaseDataRepository
                .existsByCaseReferenceAndEventIdAndOrganisationIdAndPartyId(
                    caseReference,
                    eventId,
                    legalRepresentativeOrganisationId,
                    partyId
                )
        );
    }

    /** Dashboard only: a post-START draft with only claimant contact details isn't "in progress". */
    public boolean hasMeaningfulRespondDraft(long caseReference, EventId eventId) {
        if (!hasUnsubmittedCaseData(caseReference, eventId)) {
            return false;
        }
        return getUnsubmittedCaseData(caseReference, eventId)
            .map(PCSCase::getPossessionClaimResponse)
            .map(PossessionClaimResponse::getDefendantResponses)
            .isPresent();
    }

    public boolean hasMeaningfulRespondDraft(long caseReference,
                                             EventId eventId,
                                             UUID partyId,
                                             String legalRepresentativeOrganisationId) {

        return getUnsubmittedCaseData(caseReference, eventId, partyId, legalRepresentativeOrganisationId)
            .map(PCSCase::getPossessionClaimResponse)
            .map(PossessionClaimResponse::getDefendantResponses)
            .isPresent();
    }

    @Transactional
    public <T> void saveUnsubmittedEventData(long caseReference,
                                             T eventData,
                                             EventId eventId) {
        saveUnsubmittedEventData(caseReference, eventData, eventId, null);
    }

    /**
     * Saves the draft, first checking it is still at {@code expectedVersion} when one is given.
     * The write is flushed in both cases, so the version returned is the one now stored.
     *
     * @return the draft version after this save
     * @throws DraftVersionConflictException if the stored draft is at a different version
     */
    public <T> Long saveUnsubmittedEventData(long caseReference,
                                             T eventData,
                                             EventId eventId,
                                             Long expectedVersion) {
        return inDraftTransaction(expectedVersion,
                                  () -> saveCitizenDraft(caseReference, eventData, eventId, expectedVersion));
    }

    public <T> void saveUnsubmittedEventData(long caseReference,
                                             T eventData,
                                             EventId eventId,
                                             UUID partyId,
                                             String legalRepresentativeOrganisationId) {
        saveUnsubmittedEventData(caseReference, eventData, eventId, partyId, legalRepresentativeOrganisationId, null);
    }

    public <T> Long saveUnsubmittedEventData(long caseReference,
                                             T eventData,
                                             EventId eventId,
                                             UUID partyId,
                                             String legalRepresentativeOrganisationId,
                                             Long expectedVersion) {
        return inDraftTransaction(expectedVersion, () -> saveLegalRepresentativeDraft(
            caseReference, eventData, eventId, partyId, legalRepresentativeOrganisationId, expectedVersion));
    }

    // A write that posted no version keeps last-write-wins; one that did must surface a conflict, never retry.
    private Long inDraftTransaction(Long expectedVersion, Supplier<Long> write) {
        return expectedVersion == null
            ? retryingLastWriteWins(write)
            : transactionTemplate.execute(status -> write.get());
    }

    private <T> Long saveCitizenDraft(long caseReference, T eventData, EventId eventId, Long expectedVersion) {
        String userId = getCurrentUserId();
        Optional<String> organisationId = currentUserOrganisationId();

        return saveUnsubmittedEventDataInternal(
            eventData,
            DraftCaseData.builder().caseReference(caseReference).eventId(eventId).userId(userId).build(),
            () -> findDraft(caseReference, eventId, userId, organisationId),
            expectedVersion
        );
    }

    private <T> Long saveLegalRepresentativeDraft(long caseReference,
                                                  T eventData,
                                                  EventId eventId,
                                                  UUID partyId,
                                                  String legalRepresentativeOrganisationId,
                                                  Long expectedVersion) {
        return saveUnsubmittedEventDataInternal(
            eventData,
            DraftCaseData.builder().caseReference(caseReference).eventId(eventId)
                .organisationId(legalRepresentativeOrganisationId).partyId(partyId).build(),
            () -> draftCaseDataRepository
                .findByCaseReferenceAndEventIdAndOrganisationIdAndPartyId(
                    caseReference,
                    eventId,
                    legalRepresentativeOrganisationId,
                    partyId
                ),
            expectedVersion
        );
    }

    private <T> Long saveUnsubmittedEventDataInternal(T eventData,
                                                      DraftCaseData draftCaseData,
                                                      Supplier<Optional<DraftCaseDataEntity>> draftSupplier,
                                                      Long expectedVersion) {

        Objects.requireNonNull(eventData, "eventData must not be null");
        Objects.requireNonNull(draftCaseData.getEventId(), "eventId must not be null");

        if (draftCaseData.getPartyId() != null) {
            log.info(
                "Saving draft: caseReference={}, eventId={}, organisationId={}, partyId={}",
                draftCaseData.getCaseReference(),
                draftCaseData.getEventId(),
                draftCaseData.getOrganisationId(),
                draftCaseData.getPartyId()
            );
        } else {
            log.info(
                "Saving draft: caseReference={}, eventId={}, userId={}",
                draftCaseData.getCaseReference(),
                draftCaseData.getEventId(),
                draftCaseData.getUserId()
            );
        }

        String eventDataJson = writeCaseDataJson(eventData);

        DraftCaseDataEntity draftCaseDataEntity = draftSupplier.get()
            .orElseThrow(() -> new UnsubmittedDataException(
                draftCaseData.getPartyId() != null ? "No draft found for caseReference="
                                                     + draftCaseData.getCaseReference()
                                                     + ", eventId=" + draftCaseData.getEventId()
                      + ", organisationId=" + draftCaseData.getOrganisationId() + ", partyId="
                                                     + draftCaseData.getPartyId()
                    : "No draft found for caseReference=" + draftCaseData.getCaseReference() + ", eventId="
                      + draftCaseData.getEventId()
                      + ", userId=" + draftCaseData.getUserId()));

        if (draftCaseData.getPartyId() != null) {
            log.debug("Replacing existing draft for organisationId={}, partyId={}", draftCaseData.getOrganisationId(),
                      draftCaseData.getPartyId());
        } else {
            log.debug("Replacing existing draft for userId={}", draftCaseData.getUserId());
        }

        if (expectedVersion != null && !expectedVersion.equals(draftCaseDataEntity.getVersion())) {
            log.warn("Draft for case {} changed after review: expected version {} but found {}",
                     draftCaseData.getCaseReference(), expectedVersion, draftCaseDataEntity.getVersion());
            throw new DraftVersionConflictException(
                draftCaseData.getCaseReference(), expectedVersion, draftCaseDataEntity.getVersion());
        }

        draftCaseDataEntity.setCaseData(eventDataJson);

        // Flush so the version returned is the one stored, and a concurrent write fails here, not at commit.
        DraftCaseDataEntity saved;
        try {
            saved = draftCaseDataRepository.saveAndFlush(draftCaseDataEntity);
        } catch (ObjectOptimisticLockingFailureException | OptimisticLockException e) {
            if (expectedVersion == null) {
                throw e;
            }
            throw new DraftVersionConflictException(draftCaseData.getCaseReference(), e);
        }

        if (draftCaseData.getPartyId() != null) {
            log.debug(
                "Draft saved successfully: id={}, caseReference={}, eventId={}, organisationId={}, partyId={}",
                saved.getId(),
                saved.getCaseReference(),
                saved.getEventId(),
                saved.getOrganisationId(),
                saved.getPartyId());
        } else {
            log.debug(
                "Draft saved successfully: id={}, caseReference={}, eventId={}, userId={}",
                saved.getId(),
                saved.getCaseReference(),
                saved.getEventId(),
                saved.getIdamUserId());
        }
        return saved.getVersion();
    }

    private PCSCase parseCaseDataWithVersion(DraftCaseDataEntity entity) {
        PCSCase pcsCase = parseCaseDataJson(entity.getCaseData());
        pcsCase.draftVersionedAnswers().forEach(answers -> answers.setDraftVersion(entity.getVersion()));
        return pcsCase;
    }

    public <T> void patchUnsubmittedEventData(long caseReference, T eventData, EventId eventId) {

        patchUnsubmittedEventDataInternal(DraftCaseData.builder().caseReference(caseReference)
                                              .eventId(eventId).build(), eventData);
    }

    public <T> void patchUnsubmittedEventData(long caseReference, T eventData, EventId eventId, UUID partyId,
                                              String legalRepresentativeOrganisationId) {

        patchUnsubmittedEventDataInternal(DraftCaseData.builder().caseReference(caseReference).eventId(eventId)
                                              .partyId(partyId).organisationId(legalRepresentativeOrganisationId)
                                              .build(), eventData);
    }

    public void patchUnsubmittedCaseData(long caseReference, EventId eventId, String patchEventDataJson, UUID partyId,
                                         String legalRepresentativeOrganisationId) {
        String userId = getCurrentUserId();
        retryingLastWriteWins(() -> patchInternal(
            DraftCaseData.builder().caseReference(caseReference).eventId(eventId).partyId(partyId)
                .organisationId(legalRepresentativeOrganisationId).build(),
            patchEventDataJson,
            () -> draftCaseDataRepository
                .findByCaseReferenceAndEventIdAndOrganisationIdAndPartyId(
                    caseReference, eventId, legalRepresentativeOrganisationId, partyId
                ),
            () -> createNewDraft(
                caseReference, eventId, legalRepresentativeOrganisationId, patchEventDataJson, partyId, userId
            )
        ));
    }

    public void patchUnsubmittedCaseData(long caseReference, EventId eventId, String patchEventDataJson) {
        String userId = getCurrentUserId();
        Optional<String> organisationId = currentUserOrganisationId();
        retryingLastWriteWins(() -> patchInternal(
            DraftCaseData.builder().caseReference(caseReference).eventId(eventId).userId(userId).build(),
            patchEventDataJson,
            () -> findDraft(caseReference, eventId, userId, organisationId),
            () -> createNewDraft(
                caseReference, eventId, userId, patchEventDataJson, organisationId
            )
        ));
    }

    private String mergeCaseDataJson(String baseCaseDataJson, String patchCaseDataJson) {
        try {
            return draftCaseJsonMerger.mergeJson(baseCaseDataJson, patchCaseDataJson);
        } catch (IOException e) {
            log.error("Unable to merge case data patch JSON", e);
            throw new UnsubmittedDataException("Failed to update draft case data", e);
        }
    }

    /**
     * Rewrites the current user's, or their organisation's, draft from its stored JSON. The draft row is locked
     * until the surrounding transaction ends, so concurrent updates are applied one after the other and none is
     * lost.
     *
     * <p>A first save creates the row in a transaction of its own and ignores a unique index violation, which
     * means another first save created it. The violation then aborts only that transaction, not the event's, and
     * the update that follows finds and locks whichever row won.
     */
    public void updateUnsubmittedCaseData(long caseReference, EventId eventId, UnaryOperator<String> update) {
        String userId = getCurrentUserId();
        Optional<String> organisationId = currentUserOrganisationId();

        if (findDraft(caseReference, eventId, userId, organisationId).isEmpty()) {
            createEmptyDraft(caseReference, eventId, userId, organisationId);
        }
        rewriteDraft(caseReference, eventId, userId, organisationId, update);
    }

    /**
     * A row an organisation owns is protected by a unique index, so a lost race ends in a violation. A row only a
     * user owns has no such index, so first saves for one user, case and event take turns under an advisory lock,
     * held until the transaction ends, and the loser finds the winner's row instead of adding another.
     */
    private void createEmptyDraft(long caseReference, EventId eventId, String userId,
                                  Optional<String> organisationId) {
        TransactionTemplate createInOwnTransaction =
            new TransactionTemplate(transactionTemplate.getTransactionManager());
        createInOwnTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        try {
            createInOwnTransaction.executeWithoutResult(status -> {
                if (organisationId.isEmpty()) {
                    draftCaseDataRepository.lockUntilTransactionEnds(
                        ("user-draft:" + caseReference + ":" + eventId + ":" + userId).hashCode());
                    if (draftCaseDataRepository
                        .findByCaseReferenceAndEventIdAndIdamUserIdAndPartyIdIsNull(caseReference, eventId, userId)
                        .isPresent()) {
                        return;
                    }
                }
                draftCaseDataRepository.saveAndFlush(
                    createNewDraft(caseReference, eventId, userId, "{}", organisationId));
            });
        } catch (DataIntegrityViolationException e) {
            log.debug("Draft created by a concurrent save: caseReference={}", caseReference);
        }
    }

    private void rewriteDraft(long caseReference, EventId eventId, String userId, Optional<String> organisationId,
                              UnaryOperator<String> update) {
        transactionTemplate.executeWithoutResult(status -> {
            Optional<DraftCaseDataEntity> existing = findDraftForUpdate(caseReference, eventId, userId, organisationId);
            DraftCaseDataEntity draft = existing.orElseGet(
                () -> createNewDraft(caseReference, eventId, userId, "{}", organisationId));
            draft.setCaseData(update.apply(draft.getCaseData()));
            draftCaseDataRepository.saveAndFlush(draft);
        });
    }

    /** Empties an existing draft, leaving it in place; there is nothing to do when there is none. */
    public void resetUnsubmittedCaseData(long caseReference, EventId eventId) {
        String userId = getCurrentUserId();
        Optional<String> organisationId = currentUserOrganisationId();

        transactionTemplate.executeWithoutResult(status ->
            findDraftForUpdate(caseReference, eventId, userId, organisationId).ifPresent(draft -> {
                draft.setCaseData("{}");
                draftCaseDataRepository.saveAndFlush(draft);
            }));
    }

    @Transactional
    public void deleteUnsubmittedCaseData(long caseReference, EventId eventId) {
        String userId = getCurrentUserId();
        Optional<String> organisationId = currentUserOrganisationId();

        deleteUnsubmittedCaseDataInternal(
            DraftCaseData.builder().caseReference(caseReference).eventId(eventId).userId(userId).build(),
            () -> organisationId.ifPresentOrElse(
                orgId -> draftCaseDataRepository
                    .deleteByCaseReferenceAndEventIdAndOrganisationIdAndPartyIdIsNull(caseReference, eventId, orgId),
                () -> draftCaseDataRepository
                    .deleteByCaseReferenceAndEventIdAndIdamUserIdAndPartyIdIsNull(caseReference, eventId, userId))
        );
    }

    @Transactional
    public void deleteUnsubmittedCaseData(long caseReference,
                                          EventId eventId,
                                          UUID partyId,
                                          String organisationId) {

        deleteUnsubmittedCaseDataInternal(
            DraftCaseData.builder().caseReference(caseReference).eventId(eventId).partyId(partyId)
                .organisationId(organisationId).build(),
            () -> draftCaseDataRepository
                .deleteByCaseReferenceAndEventIdAndOrganisationIdAndPartyId(
                    caseReference,
                    eventId,
                    organisationId,
                    partyId
                )
        );
    }

    public void deleteUnsubmittedCaseDataBySystemUser(long caseReference, EventId eventId) {
        List<DraftCaseDataEntity> drafts =
                draftCaseDataRepository.findByCaseReferenceAndEventId(caseReference, eventId);

        drafts.forEach(draft -> {
            log.debug("Deleting draft case data for caseReference={}, eventId={}, userId={}",
                    caseReference, eventId, draft.getIdamUserId());
            draftCaseDataRepository.delete(draft);
        });

    }

    public PCSCase parseCaseDataJson(String caseDataJson) {
        try {
            return objectMapper.readValue(caseDataJson, PCSCase.class);
        } catch (JsonProcessingException e) {
            log.error("Unable to parse draft case data JSON", e);
            throw new UnsubmittedDataException("Failed to read saved answers", e);
        }
    }

    private <T> String writeCaseDataJson(T caseData) {
        try {
            return objectMapper.writeValueAsString(caseData);
        } catch (JsonProcessingException e) {
            log.error("Unable to write draft case data JSON", e);
            throw new UnsubmittedDataException("Failed to save answers", e);
        }
    }

    private PCSCase setUnsubmittedDataFlag(PCSCase pcsCase) {
        pcsCase.setHasUnsubmittedCaseData(YesOrNo.YES);
        return pcsCase;
    }

    private DraftCaseDataEntity createNewDraft(long caseReference, EventId eventId, String userId, String caseData) {
        DraftCaseDataEntity newDraft = new DraftCaseDataEntity();
        newDraft.setCaseReference(caseReference);
        newDraft.setCaseData(caseData);
        newDraft.setEventId(eventId);
        newDraft.setIdamUserId(userId);
        return newDraft;
    }

    /** Org identifies the draft when present; idamUserId always records who last touched it. */
    private DraftCaseDataEntity createNewDraft(long caseReference, EventId eventId, String userId, String caseData,
                                               Optional<String> organisationId) {
        DraftCaseDataEntity newDraft = createNewDraft(caseReference, eventId, userId, caseData);
        organisationId.ifPresent(newDraft::setOrganisationId);
        return newDraft;
    }

    private DraftCaseDataEntity createNewDraft(long caseReference, EventId eventId, String organisationId,
                                               String caseData, UUID partyId, String userId) {
        DraftCaseDataEntity newDraft = new DraftCaseDataEntity();
        newDraft.setIdamUserId(userId);
        newDraft.setCaseReference(caseReference);
        newDraft.setCaseData(caseData);
        newDraft.setEventId(eventId);
        newDraft.setPartyId(partyId);
        newDraft.setOrganisationId(organisationId);
        return newDraft;
    }

    private Optional<PCSCase> getUnsubmittedCaseDataInternal(
        DraftCaseData draftCaseData,
        Supplier<Optional<DraftCaseDataEntity>> draftSupplier
    ) {

        if (draftCaseData.getPartyId() != null) {
            log.info(
                "Getting unsubmitted draft data: caseReference={}, eventId={}, organisationId={}, partyId={}",
                draftCaseData.getCaseReference(),
                draftCaseData.getEventId(),
                draftCaseData.getOrganisationId(),
                draftCaseData.getPartyId()
            );
        } else {
            log.info(
                "Getting unsubmitted draft data: caseReference={}, eventId={}, userId={}",
                draftCaseData.getCaseReference(),
                draftCaseData.getEventId(),
                draftCaseData.getUserId()
            );
        }

        Optional<PCSCase> optionalCaseData = draftSupplier.get()
            .map(this::parseCaseDataWithVersion)
            .map(this::setUnsubmittedDataFlag);

        if (draftCaseData.getPartyId() != null) {
            if (optionalCaseData.isPresent()) {
                log.debug(
                    "Found draft case data for caseReference={}, eventId={}, organisationId={}, partyId={}",
                    draftCaseData.getCaseReference(),
                    draftCaseData.getEventId(),
                    draftCaseData.getOrganisationId(),
                    draftCaseData.getPartyId()
                );
            } else {
                log.debug(
                    "No draft case data found for caseReference={}, eventId={}, organisationId={}, partyId={}",
                    draftCaseData.getCaseReference(),
                    draftCaseData.getEventId(),
                    draftCaseData.getOrganisationId(),
                    draftCaseData.getPartyId()
                );
            }
        } else {
            if (optionalCaseData.isPresent()) {
                log.debug(
                    "Found draft case data for caseReference={}, eventId={}, userId={}",
                    draftCaseData.getCaseReference(),
                    draftCaseData.getEventId(),
                    draftCaseData.getUserId()
                );
            } else {
                log.debug(
                    "No draft case data found for caseReference={}, eventId={}, userId={}",
                    draftCaseData.getCaseReference(),
                    draftCaseData.getEventId(),
                    draftCaseData.getUserId()
                );
            }
        }

        return optionalCaseData;
    }

    private void deleteUnsubmittedCaseDataInternal(
        DraftCaseData draftCaseData,
        Runnable deleteAction
    ) {

        if (draftCaseData.getPartyId() != null) {
            log.info(
                "Deleting draft: caseReference={}, eventId={}, organisationId={}, partyId={}",
                draftCaseData.getCaseReference(),
                draftCaseData.getEventId(),
                draftCaseData.getOrganisationId(),
                draftCaseData.getPartyId()
            );
        } else {
            log.info(
                "Deleting draft: caseReference={}, eventId={}, userId={}",
                draftCaseData.getCaseReference(),
                draftCaseData.getEventId(),
                draftCaseData.getUserId()
            );
        }

        deleteAction.run();

        if (draftCaseData.getPartyId() != null) {
            log.debug(
                "Draft deleted successfully for organisationId={} and partyId={}",
                draftCaseData.getOrganisationId(),
                draftCaseData.getPartyId()
            );
        } else {
            log.debug(
                "Draft deleted successfully for userId={}",
                draftCaseData.getUserId()
            );
        }
    }

    private boolean hasUnsubmittedCaseDataInternal(
        DraftCaseData draftCaseData,
        BooleanSupplier existsSupplier
    ) {

        if (draftCaseData.getPartyId() != null) {
            log.info(
                "Checking if draft exists: caseReference={}, eventId={}, organisationId={}, partyId={}",
                draftCaseData.getCaseReference(),
                draftCaseData.getEventId(),
                draftCaseData.getOrganisationId(),
                draftCaseData.getPartyId()
            );
        } else {
            log.info(
                "Checking if draft exists: caseReference={}, eventId={}, userId={}",
                draftCaseData.getCaseReference(),
                draftCaseData.getEventId(),
                draftCaseData.getUserId()
            );
        }

        boolean exists = existsSupplier.getAsBoolean();

        if (draftCaseData.getPartyId() != null) {
            log.debug(
                "Draft exists check result: caseReference={}, eventId={}, organisationId={}, partyId={}, exists={}",
                draftCaseData.getCaseReference(),
                draftCaseData.getEventId(),
                draftCaseData.getOrganisationId(),
                draftCaseData.getPartyId(),
                exists
            );
        } else {
            log.debug(
                "Draft exists check result: caseReference={}, eventId={}, userId={}, exists={}",
                draftCaseData.getCaseReference(),
                draftCaseData.getEventId(),
                draftCaseData.getUserId(),
                exists
            );
        }

        return exists;
    }

    private <T> void patchUnsubmittedEventDataInternal(DraftCaseData draftCaseData,
                                                       T eventData) {

        Objects.requireNonNull(eventData, "eventData must not be null");
        Objects.requireNonNull(draftCaseData.getEventId(), "eventId must not be null");

        if (draftCaseData.getPartyId() != null) {
            log.info("Patching draft: caseReference={}, eventId={}, organisationId={}, partyId={}",
                     draftCaseData.getCaseReference(),
                     draftCaseData.getEventId(),
                     draftCaseData.getOrganisationId(),
                     draftCaseData.getPartyId());
        } else {
            String userId = getCurrentUserId();
            log.info("Patching draft: caseReference={}, eventId={}, userId={}",
                     draftCaseData.getCaseReference(),
                     draftCaseData.getEventId(),
                     userId);
        }

        String patchEventDataJson = writeCaseDataJson(eventData);

        if (draftCaseData.getPartyId() != null) {
            patchUnsubmittedCaseData(draftCaseData.getCaseReference(), draftCaseData.getEventId(), patchEventDataJson,
                                     draftCaseData.getPartyId(), draftCaseData.getOrganisationId());
        } else {
            patchUnsubmittedCaseData(draftCaseData.getCaseReference(), draftCaseData.getEventId(), patchEventDataJson);
        }
    }

    private DraftCaseDataEntity patchInternal(DraftCaseData draftCaseData,
                               String patchEventDataJson,
                               Supplier<Optional<DraftCaseDataEntity>> findDraft,
                               Supplier<DraftCaseDataEntity> createDraft) {

        DraftCaseDataEntity draftCaseDataEntity = findDraft.get()
            .map(existingDraft -> {
                log.debug(
                    draftCaseData.getPartyId() != null
                        ? "Updating existing draft for organisationId=" + draftCaseData.getOrganisationId() :
                        "Updating existing draft for userId=" + draftCaseData.getUserId());
                existingDraft.setCaseData(
                    mergeCaseDataJson(existingDraft.getCaseData(), patchEventDataJson)
                );
                return existingDraft;
            })
            .orElseGet(() -> {
                log.debug(
                    draftCaseData.getPartyId() != null
                        ? "Creating new draft for caseReference=" + draftCaseData.getCaseReference() + "eventId="
                    + draftCaseData.getEventId() + "organisationId=" + draftCaseData.getOrganisationId()
                    + "partyId=" + draftCaseData.getPartyId() :
                        "Creating new draft for caseReference=" + draftCaseData.getCaseReference() + "eventId="
                        + draftCaseData.getEventId() + "userId=" + draftCaseData.getUserId()
                );
                return createDraft.get();
            });
        return draftCaseDataRepository.save(draftCaseDataEntity);
    }

    // Writes that post no version keep last-write-wins: a concurrent write only bumps the JPA version, so the
    // attempt is re-run against the fresh row instead of surfacing the optimistic-lock failure.
    private <T> T retryingLastWriteWins(Supplier<T> write) {
        for (int attempt = 1; ; attempt++) {
            try {
                return transactionTemplate.execute(status -> write.get());
            } catch (OptimisticLockingFailureException | OptimisticLockException e) {
                if (attempt >= LAST_WRITE_WINS_ATTEMPTS) {
                    throw e;
                }
                log.warn("Draft write lost a concurrent update, retrying ({} of {})", attempt,
                         LAST_WRITE_WINS_ATTEMPTS);
            }
        }
    }
}
