package uk.gov.hmcts.reform.pcs.ccd.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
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

    Optional<OrderEntity> findByDocument_Id(UUID documentId);

    /** The case's orders in any of the states. */
    List<OrderEntity> findByPcsCaseIdAndStateIn(UUID caseId, Collection<OrderState> states);

    boolean existsByIdAndDocumentIsNotNull(UUID id);

    /** The case's orders in the state whose document is on the case and not waiting for a translation. */
    @Query("select o from OrderEntity o where o.pcsCase.id = :caseId and o.state = :state and o.document is not null "
        + "and not exists (select 1 from DocumentTranslationEntity t where t.document = o.document "
        + "and t.translatedDocumentId is null)")
    List<OrderEntity> findSendable(UUID caseId, OrderState state);

    /** Whether an issued order has disposed of the application. */
    @Query(value = "SELECT EXISTS (SELECT 1 FROM order_gen_app WHERE gen_app_id = :genAppId "
        + "AND decision = 'DISPOSED')", nativeQuery = true)
    boolean isGenAppDecided(UUID genAppId);

    /** Whether an issued order has listed the application for a hearing. */
    @Query(value = "SELECT EXISTS (SELECT 1 FROM order_gen_app WHERE gen_app_id = :genAppId "
        + "AND decision = 'LISTED')", nativeQuery = true)
    boolean isGenAppListed(UUID genAppId);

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
