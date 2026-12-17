package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.strategy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.RawWarrantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.WarrantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.SelectedDefendantEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WarrantEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.StatementOfTruthService;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.RiskProfileService;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.SuspendedOrderService;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.mapper.SelectedDefendantsMapper;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.mapper.WarrantDetailsMapper;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WarrantStrategyTest {

    private static final UUID CASE_ID = UUID.randomUUID();

    @Mock
    private RiskProfileService riskProfileService;
    @Mock
    private StatementOfTruthService statementOfTruthService;
    @Mock
    private SelectedDefendantsMapper selectedDefendantsMapper;
    @Mock
    private WarrantDetailsMapper warrantDetailsMapper;
    @Mock
    private SuspendedOrderService suspendedOrderService;

    @InjectMocks
    private WarrantStrategy underTest;

    private EnforcementApplicationEntity enforcementOrderEntity;
    private EnforcementOrder enforcementOrder;
    WarrantEntity warrantEntity;

    @BeforeEach
    void setUp() {
        enforcementOrderEntity = new EnforcementApplicationEntity();
        enforcementOrderEntity.setPcsCase(PcsCaseEntity.builder().id(CASE_ID).build());
        enforcementOrder = EnforcementOrder.builder()
                .warrantDetails(WarrantDetails.builder().build())
                .rawWarrantDetails(RawWarrantDetails.builder()
                        .warrantStatementOfTruth(new StatementOfTruthDetails())
                        .build())
                .build();
        warrantEntity = new WarrantEntity();

        when(warrantDetailsMapper.toEntity(enforcementOrder, enforcementOrderEntity))
                .thenReturn(warrantEntity);
    }

    @Test
    void shouldProcessWarrantDetails() {
        // Given
        List<SelectedDefendantEntity> selectedDefendantEntities =
                Collections.singletonList(mock(SelectedDefendantEntity.class));

        when(selectedDefendantsMapper.mapToEntities(enforcementOrderEntity))
                .thenReturn(selectedDefendantEntities);

        // When
        underTest.process(enforcementOrderEntity, enforcementOrder);

        // Then
        verify(warrantDetailsMapper).toEntity(enforcementOrder, enforcementOrderEntity);
        verify(riskProfileService).processRisk(enforcementOrder, enforcementOrderEntity);
        verify(statementOfTruthService).processStatementOfTruth(
                enforcementOrder.getRawWarrantDetails().getWarrantStatementOfTruth(), enforcementOrderEntity);
        verify(selectedDefendantsMapper).mapToEntities(enforcementOrderEntity);
        assertThat(enforcementOrderEntity.getSelectedDefendants()).containsExactlyElementsOf(selectedDefendantEntities);
    }

    @Test
    void shouldNotAddEmptySelectedDefendants() {
        // Given
        List<SelectedDefendantEntity> selectedDefendantEntities = Collections.emptyList();

        when(selectedDefendantsMapper.mapToEntities(enforcementOrderEntity))
                .thenReturn(selectedDefendantEntities);

        // When
        underTest.process(enforcementOrderEntity, enforcementOrder);

        // Then
        verify(selectedDefendantsMapper).mapToEntities(enforcementOrderEntity);
        assertThat(enforcementOrderEntity.getSelectedDefendants()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"true, YES", "false, NO"})
    void shouldRecordWhetherTheOrderIsSuspended(boolean suspended, VerticalYesNo expected) {
        // Given
        when(suspendedOrderService.isSuspendedOrder(CASE_ID)).thenReturn(suspended);
        when(selectedDefendantsMapper.mapToEntities(enforcementOrderEntity)).thenReturn(Collections.emptyList());

        // When
        underTest.process(enforcementOrderEntity, enforcementOrder);

        // Then
        assertThat(enforcementOrderEntity.getWarrantDetails().getIsSuspendedOrder()).isEqualTo(expected);
    }
}
