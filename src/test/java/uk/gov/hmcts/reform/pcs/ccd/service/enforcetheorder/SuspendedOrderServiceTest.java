package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderState;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderType;
import uk.gov.hmcts.reform.pcs.ccd.entity.OrderStepEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.OrderStepRepository;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SuspendedOrderServiceTest {

    private static final UUID CASE_ID = UUID.randomUUID();

    @Mock
    private OrderStepRepository orderStepRepository;

    @InjectMocks
    private SuspendedOrderService underTest;

    @Test
    void shouldBeSuspendedWhenTheLatestIssuedOrderIsSuspended() {
        // Given
        stubLatestIssuedOrder(OrderType.SUSPENDED_POSSESSION);

        // When / Then
        assertThat(underTest.isSuspendedOrder(CASE_ID)).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = OrderType.class, names = "SUSPENDED_POSSESSION", mode = EnumSource.Mode.EXCLUDE)
    void shouldNotBeSuspendedWhenTheLatestIssuedOrderIsAnyOtherType(OrderType orderType) {
        // Given
        stubLatestIssuedOrder(orderType);

        // When / Then
        assertThat(underTest.isSuspendedOrder(CASE_ID)).isFalse();
    }

    @Test
    void shouldNotBeSuspendedWhenNoOrderHasBeenIssued() {
        // Given
        when(orderStepRepository.findFirstByOrderPcsCaseIdAndStateOrderByIdDesc(CASE_ID, OrderState.ISSUED))
            .thenReturn(Optional.empty());

        // When / Then
        assertThat(underTest.isSuspendedOrder(CASE_ID)).isFalse();
    }

    private void stubLatestIssuedOrder(OrderType orderType) {
        OrderStepEntity step = OrderStepEntity.builder().orderType(orderType).build();
        when(orderStepRepository.findFirstByOrderPcsCaseIdAndStateOrderByIdDesc(CASE_ID, OrderState.ISSUED))
            .thenReturn(Optional.of(step));
    }
}
