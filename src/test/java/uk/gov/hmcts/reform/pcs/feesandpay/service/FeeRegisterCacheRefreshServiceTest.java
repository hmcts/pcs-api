package uk.gov.hmcts.reform.pcs.feesandpay.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.fees.client.model.FeeLookupResponseDto;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeeRegisterCacheEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.feeandpay.FeeRegisterCacheRepository;
import uk.gov.hmcts.reform.pcs.feesandpay.client.PCSFeesClient;
import uk.gov.hmcts.reform.pcs.feesandpay.config.FeesConfiguration;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeType;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FeeRegisterCacheRefreshServiceTest {

    @Mock
    private FeesConfiguration feesConfiguration;
    @Mock
    private PCSFeesClient pcsFeesClient;
    @Mock
    private FeeRegisterCacheRepository feeRegisterCacheRepository;

    @InjectMocks
    private FeeRegisterCacheRefreshService underTest;

    @BeforeEach
    void setUp() {
        lenient().when(feesConfiguration.getLookup(any())).thenReturn(null);
    }

    @Test
    void shouldSaveAConfiguredFlatFeeAndSkipAnUnconfiguredFee() {
        FeeLookupResponseDto lookedUp = feeLookup();
        when(feesConfiguration.getLookup(FeeType.CASE_ISSUE_FEE)).thenReturn(lookup());
        when(pcsFeesClient.lookupFee(FeeType.CASE_ISSUE_FEE)).thenReturn(lookedUp);
        when(feeRegisterCacheRepository.findByFeeType(FeeType.CASE_ISSUE_FEE.getCode()))
            .thenReturn(Optional.empty());

        underTest.refresh();

        ArgumentCaptor<FeeRegisterCacheEntity> saved = ArgumentCaptor.forClass(FeeRegisterCacheEntity.class);
        verify(feeRegisterCacheRepository).save(saved.capture());
        assertThat(saved.getValue().getFeeType()).isEqualTo(FeeType.CASE_ISSUE_FEE.getCode());
        assertThat(saved.getValue().getFeeCode()).isEqualTo("FEE0412");
        assertThat(saved.getValue().getDescription()).isEqualTo("Recovery of Land - County Court");
        assertThat(saved.getValue().getFeeAmount()).isEqualByComparingTo("404.00");
        assertThat(saved.getValue().getFeeVersion()).isEqualTo(4);
        assertThat(saved.getValue().getLastRefreshed()).isNotNull();
        verify(pcsFeesClient, never()).lookupFee(FeeType.HEARING_FEE);
    }

    @Test
    void shouldSkipRangedFees() {
        when(feesConfiguration.getLookup(FeeType.COUNTER_CLAIM)).thenReturn(lookup());
        when(feesConfiguration.getLookup(FeeType.COUNTER_CLAIM_RANGED)).thenReturn(lookup());

        underTest.refresh();

        verify(pcsFeesClient, never()).lookupFee(any(FeeType.class));
        verify(feeRegisterCacheRepository, never()).save(any());
    }

    @Test
    void shouldContinueRefreshingWhenOneFeeLookupFails() {
        FeeLookupResponseDto lookedUp = feeLookup();
        when(feesConfiguration.getLookup(FeeType.CASE_ISSUE_FEE)).thenReturn(lookup());
        when(feesConfiguration.getLookup(FeeType.GEN_APP_STANDARD_FEE)).thenReturn(lookup());
        when(pcsFeesClient.lookupFee(FeeType.CASE_ISSUE_FEE)).thenThrow(new RuntimeException("register down"));
        when(pcsFeesClient.lookupFee(FeeType.GEN_APP_STANDARD_FEE)).thenReturn(lookedUp);
        when(feeRegisterCacheRepository.findByFeeType(FeeType.GEN_APP_STANDARD_FEE.getCode()))
            .thenReturn(Optional.empty());

        underTest.refresh();

        ArgumentCaptor<FeeRegisterCacheEntity> saved = ArgumentCaptor.forClass(FeeRegisterCacheEntity.class);
        verify(feeRegisterCacheRepository).save(saved.capture());
        assertThat(saved.getValue().getFeeType()).isEqualTo(FeeType.GEN_APP_STANDARD_FEE.getCode());
    }

    private static FeesConfiguration.LookUpReferenceData lookup() {
        return new FeesConfiguration.LookUpReferenceData();
    }

    private static FeeLookupResponseDto feeLookup() {
        return FeeLookupResponseDto.builder()
            .code("FEE0412")
            .description("Recovery of Land - County Court")
            .version(4)
            .feeAmount(new BigDecimal("404.00"))
            .build();
    }
}
