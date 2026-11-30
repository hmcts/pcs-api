package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderType;
import uk.gov.hmcts.reform.pcs.ccd.entity.OrderStepEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.OrderStepRepository;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SuspendedOrderService {

    private final OrderStepRepository orderStepRepository;

    /**
     * Enforcement follows the case's most recently issued order: a suspended possession order takes the suspended
     * journey, and any other order, or none, the not suspended one.
     */
    public boolean isSuspendedOrder(UUID caseId) {
        return orderStepRepository.findLatestIssuedByCaseId(caseId)
            .map(OrderStepEntity::getOrderType)
            .filter(OrderType.SUSPENDED_POSSESSION::equals)
            .isPresent();
    }
}
