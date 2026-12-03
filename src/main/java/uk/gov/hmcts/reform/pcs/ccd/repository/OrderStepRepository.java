package uk.gov.hmcts.reform.pcs.ccd.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderState;
import uk.gov.hmcts.reform.pcs.ccd.entity.OrderStepEntity;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderStepRepository extends JpaRepository<OrderStepEntity, Long> {

    Optional<OrderStepEntity> findFirstByOrderIdOrderByIdDesc(UUID orderId);

    /** The order's latest step that came with a message, whose thread is the order's. */
    Optional<OrderStepEntity> findFirstByOrderIdAndMessageEntryIsNotNullOrderByIdDesc(UUID orderId);

    /**
     * The order's steps to the state that came with a message, latest first: court staff's queries returning it, or the
     * judge's messages submitting it.
     */
    @Query("""
        select step from OrderStepEntity step
        where step.order.id = :orderId and step.state = :state and step.messageEntry is not null
        order by step.id desc""")
    List<OrderStepEntity> findMessagesByOrderId(UUID orderId, OrderState state);

    /** Each order on a case as it stands. */
    @Query("""
        select step from OrderStepEntity step join fetch step.order
        where step.order.pcsCase.id = :caseId
        and step.id = (select max(latest.id) from OrderStepEntity latest where latest.order = step.order)""")
    List<OrderStepEntity> findLatestByCaseId(UUID caseId);
}
