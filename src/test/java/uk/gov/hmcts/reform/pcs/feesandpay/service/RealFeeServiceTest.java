package uk.gov.hmcts.reform.pcs.feesandpay.service;

import feign.FeignException.InternalServerError;
import feign.FeignException.NotFound;
import feign.Request;
import feign.RequestTemplate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.fees.client.model.FeeLookupResponseDto;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeeRegisterCacheEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.feeandpay.FeeRegisterCacheRepository;
import uk.gov.hmcts.reform.pcs.feesandpay.client.PCSFeesClient;
import uk.gov.hmcts.reform.pcs.feesandpay.exception.FeeNotFoundException;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeDetails;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeType;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RealFeeServiceTest {

    @Mock
    private PCSFeesClient pcsFeesClient;
    @Mock
    private FeeRegisterCacheRepository feeRegisterCacheRepository;
    @Mock
    private FeeRegisterCacheRefreshService feeRegisterCacheRefreshService;
    @Mock
    private FeatureToggleService featureToggleService;

    @InjectMocks
    private FeeService underTest;

    private static final FeeType FEE_TYPE = FeeType.CASE_ISSUE_FEE;

    private FeeLookupResponseDto feeLookupResponseDto;

    @BeforeEach
    void setUp() {
        feeLookupResponseDto = FeeLookupResponseDto.builder()
            .code("FEE0412")
            .description("Recovery of Land - County Court")
            .version(4)
            .feeAmount(BigDecimal.valueOf(404.00))
            .build();
    }

    @Test
    @DisplayName("A cached fee is returned without calling the Fees Register")
    void shouldReturnCachedFeeWithoutCallingFeesRegister() {
        release14Enabled();
        when(feeRegisterCacheRepository.findByFeeType(FEE_TYPE.getCode())).thenReturn(Optional.of(cachedFee()));

        FeeDetails feeDetails = underTest.getFee(FEE_TYPE);

        assertThat(feeDetails.getCode()).isEqualTo("FEE0412");
        assertThat(feeDetails.getDescription()).isEqualTo("Recovery of Land - County Court");
        assertThat(feeDetails.getVersion()).isEqualTo(4);
        assertThat(feeDetails.getFeeAmount()).isEqualTo(new BigDecimal("404.00"));
        verify(pcsFeesClient, never()).lookupFee(any(), any());
        verify(feeRegisterCacheRefreshService, never()).saveLookup(any(), any());
    }

    @Test
    @DisplayName("When the cache is empty, the fee is looked up live and saved")
    void shouldLookupLiveAndSaveWhenCacheIsEmpty() {
        release14Enabled();
        when(feeRegisterCacheRepository.findByFeeType(FEE_TYPE.getCode())).thenReturn(Optional.empty());
        when(pcsFeesClient.lookupFee(eq(FEE_TYPE), isNull())).thenReturn(feeLookupResponseDto);

        FeeDetails feeDetails = underTest.getFee(FEE_TYPE);

        assertThat(feeDetails.getCode()).isEqualTo("FEE0412");
        assertThat(feeDetails.getFeeAmount()).isEqualTo(BigDecimal.valueOf(404.00));
        verify(pcsFeesClient).lookupFee(eq(FEE_TYPE), isNull());
        verify(feeRegisterCacheRefreshService).saveLookup(FEE_TYPE, feeLookupResponseDto);
    }

    @Test
    @DisplayName("A cached fee older than 25 hours is looked up live and saved")
    void shouldLookupLiveWhenCachedFeeIsStale() {
        release14Enabled();
        FeeRegisterCacheEntity stale = cachedFee();
        stale.setLastRefreshed(LocalDateTime.now(ZoneOffset.UTC).minusHours(26));
        stale.setFeeAmount(new BigDecimal("300.00"));
        when(feeRegisterCacheRepository.findByFeeType(FEE_TYPE.getCode())).thenReturn(Optional.of(stale));
        when(pcsFeesClient.lookupFee(eq(FEE_TYPE), isNull())).thenReturn(feeLookupResponseDto);

        FeeDetails feeDetails = underTest.getFee(FEE_TYPE);

        assertThat(feeDetails.getFeeAmount()).isEqualTo(BigDecimal.valueOf(404.00));
        verify(pcsFeesClient).lookupFee(eq(FEE_TYPE), isNull());
        verify(feeRegisterCacheRefreshService).saveLookup(FEE_TYPE, feeLookupResponseDto);
    }

    @Test
    @DisplayName("A failed cache write still returns the fee from the Fees Register")
    void shouldReturnLiveFeeWhenCacheWriteFails() {
        release14Enabled();
        when(feeRegisterCacheRepository.findByFeeType(FEE_TYPE.getCode())).thenReturn(Optional.empty());
        when(pcsFeesClient.lookupFee(eq(FEE_TYPE), isNull())).thenReturn(feeLookupResponseDto);
        doThrow(new RuntimeException("unique index"))
            .when(feeRegisterCacheRefreshService).saveLookup(FEE_TYPE, feeLookupResponseDto);

        FeeDetails feeDetails = underTest.getFee(FEE_TYPE);

        assertThat(feeDetails.getCode()).isEqualTo("FEE0412");
        assertThat(feeDetails.getFeeAmount()).isEqualTo(BigDecimal.valueOf(404.00));
    }

    @Test
    @DisplayName("The Fees Register is used when release 1.4 is off")
    void shouldLookupLiveWhenRelease14Off() {
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)).thenReturn(false);
        when(pcsFeesClient.lookupFee(eq(FEE_TYPE), isNull())).thenReturn(feeLookupResponseDto);

        FeeDetails feeDetails = underTest.getFee(FEE_TYPE);

        assertThat(feeDetails.getCode()).isEqualTo("FEE0412");
        verify(pcsFeesClient).lookupFee(eq(FEE_TYPE), isNull());
        verify(feeRegisterCacheRepository, never()).findByFeeType(any());
        verify(feeRegisterCacheRefreshService, never()).saveLookup(any(), any());
    }

    @Test
    @DisplayName("Ranged counterclaim fees are always looked up live")
    void shouldAlwaysLookupRangedCounterclaimFeesLive() {
        BigDecimal claimAmount = new BigDecimal("2500.00");
        when(pcsFeesClient.lookupFee(FeeType.COUNTER_CLAIM, claimAmount)).thenReturn(feeLookupResponseDto);

        FeeDetails feeDetails = underTest.getFee(FeeType.COUNTER_CLAIM, claimAmount);

        assertThat(feeDetails.getFeeAmount()).isEqualTo(BigDecimal.valueOf(404.00));
        verify(pcsFeesClient).lookupFee(FeeType.COUNTER_CLAIM, claimAmount);
        verify(feeRegisterCacheRepository, never()).findByFeeType(any());
        verify(feeRegisterCacheRefreshService, never()).saveLookup(any(), any());
    }

    @Test
    void shouldThrowFeeNotFoundExceptionWhenFeignCallFails() {
        release14Enabled();
        when(feeRegisterCacheRepository.findByFeeType(FEE_TYPE.getCode())).thenReturn(Optional.empty());
        Request request = Request.create(
            Request.HttpMethod.GET,
            "/fees/lookup",
            new HashMap<>(),
            null,
            new RequestTemplate()
        );

        when(pcsFeesClient.lookupFee(any(FeeType.class), isNull()))
            .thenThrow(new NotFound("Fee not found", request, null, null));

        assertThatThrownBy(() -> underTest.getFee(FEE_TYPE))
            .isInstanceOf(FeeNotFoundException.class)
            .hasMessageContaining("Unable to retrieve fee: " + FEE_TYPE)
            .hasCauseInstanceOf(NotFound.class);
        verify(feeRegisterCacheRefreshService, never()).saveLookup(any(), any());
    }

    @Test
    void shouldPassAmountOrVolumeToFeesClientWhenProvided() {
        release14Enabled();
        when(feeRegisterCacheRepository.findByFeeType(FEE_TYPE.getCode())).thenReturn(Optional.empty());
        BigDecimal claimAmountInPounds = new BigDecimal("2500.00");
        when(pcsFeesClient.lookupFee(FEE_TYPE, claimAmountInPounds)).thenReturn(feeLookupResponseDto);

        FeeDetails feeDetails = underTest.getFee(FEE_TYPE, claimAmountInPounds);

        assertThat(feeDetails.getFeeAmount()).isEqualTo(BigDecimal.valueOf(404.00));
        verify(pcsFeesClient).lookupFee(FEE_TYPE, claimAmountInPounds);
        verify(feeRegisterCacheRefreshService).saveLookup(FEE_TYPE, feeLookupResponseDto);
    }

    @Test
    void shouldThrowFeeNotFoundExceptionWhenFeignReturnsServerError() {
        release14Enabled();
        when(feeRegisterCacheRepository.findByFeeType(FEE_TYPE.getCode())).thenReturn(Optional.empty());
        Request request = Request.create(
            Request.HttpMethod.GET,
            "/fees/lookup",
            new HashMap<>(),
            null,
            new RequestTemplate()
        );

        when(pcsFeesClient.lookupFee(any(FeeType.class), isNull()))
            .thenThrow(new InternalServerError(
                "Internal server error", request, null, null));

        assertThatThrownBy(() -> underTest.getFee(FEE_TYPE))
            .isInstanceOf(FeeNotFoundException.class)
            .hasMessageContaining("Unable to retrieve fee: " + FEE_TYPE)
            .hasCauseInstanceOf(InternalServerError.class);
        verify(feeRegisterCacheRefreshService, never()).saveLookup(any(), any());
    }

    private void release14Enabled() {
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)).thenReturn(true);
    }

    private static FeeRegisterCacheEntity cachedFee() {
        return FeeRegisterCacheEntity.builder()
            .feeType(FEE_TYPE.getCode())
            .feeCode("FEE0412")
            .description("Recovery of Land - County Court")
            .feeAmount(new BigDecimal("404.00"))
            .feeVersion(4)
            .lastRefreshed(LocalDateTime.now(ZoneOffset.UTC).minusHours(1))
            .build();
    }

}
