package uk.gov.hmcts.reform.pcs.ccd.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.CasePart;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderState;
import uk.gov.hmcts.reform.pcs.ccd.entity.OrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

public interface OrderRepository extends JpaRepository<OrderEntity, UUID> {

    /** A judge's order on the case in the state: their draft, of which they have one, wherever it is made. */
    Optional<OrderEntity> findByPcsCaseCaseReferenceAndAuthorIdamUserIdAndState(
        long caseReference, String authorIdamUserId, OrderState state);

    Optional<OrderEntity> findByIdAndPcsCaseCaseReferenceAndAuthorIdamUserIdAndStateIn(
        UUID id, long caseReference, String authorIdamUserId, Collection<OrderState> states);

    Optional<OrderEntity> findByIdAndPcsCaseCaseReferenceAndState(UUID id, long caseReference, OrderState state);

    boolean existsByIdAndDocumentIsNotNull(UUID id);

    /** The case's orders in the state whose document has been added to the case. */
    List<OrderEntity> findByPcsCaseIdAndStateAndDocumentIsNotNull(UUID caseId, OrderState state);

    /** Whether an issued order has disposed of the application or finally resolved it, so no other order decides it. */
    @Query(value = "SELECT EXISTS (SELECT 1 FROM order_gen_app WHERE gen_app_id = :genAppId "
        + "AND (decision = 'DISPOSED' OR finally_resolves))", nativeQuery = true)
    boolean isGenAppDecided(UUID genAppId);

    /** Whether an issued order has listed the application for a hearing. */
    @Query(value = "SELECT EXISTS (SELECT 1 FROM order_gen_app WHERE gen_app_id = :genAppId "
        + "AND decision = 'LISTED')", nativeQuery = true)
    boolean isGenAppListed(UUID genAppId);

    /**
     * The case's claims, counterclaims and enforcement applications its issued orders have finally resolved, as kind
     * and id. An application an order finally resolved is closed, as {@link #isGenAppDecided} says.
     */
    @Query(value = "SELECT 'MAIN_CLAIM', oc.claim_id FROM order_claim oc JOIN orders o ON o.id = oc.order_id "
        + "WHERE o.case_id = :caseId AND oc.finally_resolves "
        + "UNION ALL SELECT 'COUNTERCLAIM', occ.counter_claim_id FROM order_counter_claim occ "
        + "JOIN orders o ON o.id = occ.order_id WHERE o.case_id = :caseId "
        + "UNION ALL SELECT 'ENFORCEMENT', oea.enf_application_id FROM order_enf_application oea "
        + "JOIN orders o ON o.id = oea.order_id WHERE o.case_id = :caseId", nativeQuery = true)
    List<Object[]> findResolvedPartRows(UUID caseId);

    default List<CasePart> findResolvedParts(UUID caseId) {
        return findResolvedPartRows(caseId).stream()
            .map(row -> new CasePart(CasePart.Kind.valueOf((String) row[0]), (UUID) row[1]))
            .toList();
    }

    /**
     * The recipients of each generated without-notice order among the documents, by document id, in one query;
     * uploaded documents have no linked order, so none.
     */
    default Map<UUID, List<PartyEntity>> findServedPartiesByDocumentIds(Collection<UUID> documentIds) {
        return documentIds.isEmpty() ? Map.of() : findServedPartyRows(documentIds).stream()
            .collect(Collectors.groupingBy(row -> (UUID) row[0],
                Collectors.mapping(row -> (PartyEntity) row[1], Collectors.toList())));
    }

    @Query("select o.document.id, party from OrderEntity o join o.servedParties party "
        + "where o.document.id in :documentIds")
    List<Object[]> findServedPartyRows(Collection<UUID> documentIds);
}
