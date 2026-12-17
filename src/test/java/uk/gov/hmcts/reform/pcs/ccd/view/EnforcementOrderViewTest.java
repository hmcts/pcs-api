package uk.gov.hmcts.reform.pcs.ccd.view;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.EnforcementApplicationService;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EnforcementOrderViewTest {

    private static final long CASE_REFERENCE = 1234L;

    @Mock
    private EnforcementApplicationService enforcementOrderService;

    @InjectMocks
    private EnforcementOrderView underTest;

    @ParameterizedTest
    @MethodSource("enforcementDraftScenarios")
    void shouldSetUnsubmittedEnforcementDataFlag(State state, boolean hasDraftData, YesOrNo expectedFlag) {
        // Given
        if (state == State.CASE_ISSUED) {
            when(enforcementOrderService.hasDraftEnforcementOrder(CASE_REFERENCE)).thenReturn(hasDraftData);
        }

        PCSCase pcsCase = PCSCase.builder().build();
        EnforcementOrder draftEnforcementOrder = mock(EnforcementOrder.class);
        if (state == State.CASE_ISSUED && hasDraftData) {
            when(enforcementOrderService.findDraftCaseData(CASE_REFERENCE))
                .thenReturn(PCSCase.builder().enforcementOrder(draftEnforcementOrder).build());
        }

        // When
        underTest.setCaseFields(pcsCase, CASE_REFERENCE, state);

        // Then
        if (state == State.CASE_ISSUED) {
            verify(enforcementOrderService).hasDraftEnforcementOrder(CASE_REFERENCE);
            assertThat(pcsCase.getHasUnsubmittedEnforcementData()).isEqualTo(expectedFlag);
            if (hasDraftData) {
                verify(enforcementOrderService).findDraftCaseData(CASE_REFERENCE);
                assertThat(pcsCase.getEnforcementOrder()).isSameAs(draftEnforcementOrder);
            } else {
                verify(enforcementOrderService, never()).findDraftCaseData(CASE_REFERENCE);
            }
        } else {
            verify(enforcementOrderService, never()).hasDraftEnforcementOrder(CASE_REFERENCE);
            verify(enforcementOrderService, never()).findDraftCaseData(CASE_REFERENCE);
        }
    }

    @Test
    void shouldNotPopulateEnforcementOrderWhenCaseNotIssued() {
        // Given
        PCSCase pcsCase = PCSCase.builder().build();

        // When
        underTest.setCaseFields(pcsCase, CASE_REFERENCE, State.PENDING_CASE_ISSUED);

        // Then
        verify(enforcementOrderService, never()).hasDraftEnforcementOrder(CASE_REFERENCE);
        verify(enforcementOrderService, never()).findDraftCaseData(CASE_REFERENCE);
        assertThat(pcsCase.getEnforcementOrder()).isNull();
    }

    private static Stream<Arguments> enforcementDraftScenarios() {
        return Stream.of(
            Arguments.of(State.CASE_ISSUED, true, YesOrNo.YES),
            Arguments.of(State.CASE_ISSUED, false, YesOrNo.NO),
            Arguments.of(State.PENDING_CASE_ISSUED, false, YesOrNo.NO)
        );
    }
}
