package uk.gov.hmcts.reform.pcs.ccd.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface DocumentRepository extends JpaRepository<DocumentEntity, UUID> {

    Optional<DocumentEntity> findByDocumentId(UUID documentId);

    boolean existsByCounterClaim_IdAndType(UUID counterClaimId, DocumentType type);

    boolean existsByHearing_IdAndTypeIn(Integer hearingId, Collection<DocumentType> types);

    /** The case's documents as stored now, whatever a loaded case's document list says. */
    List<DocumentEntity> findByPcsCase_Id(UUID caseId);

    // Native queries so they also reach rows hidden by @SoftDelete, and remove them rather than flag them.
    @Query(value = "SELECT url FROM document WHERE counter_claim_id = :counterClaimId", nativeQuery = true)
    List<String> findAllUrlsByCounterClaimId(@Param("counterClaimId") UUID counterClaimId);

    @Modifying
    @Query(value = """
        DELETE FROM claim_document
        WHERE document_id IN (SELECT id FROM document WHERE counter_claim_id = :counterClaimId)
        """, nativeQuery = true)
    int hardDeleteClaimDocumentLinksByCounterClaimId(@Param("counterClaimId") UUID counterClaimId);

    @Modifying
    @Query(value = "DELETE FROM document WHERE counter_claim_id = :counterClaimId", nativeQuery = true)
    int hardDeleteAllByCounterClaimId(@Param("counterClaimId") UUID counterClaimId);
}
