package uk.gov.hmcts.reform.pcs.feesandpay.service;

import feign.FeignException.NotFound;
import feign.Request;
import feign.RequestTemplate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.fees.client.model.FeeLookupResponseDto;
import uk.gov.hmcts.reform.pcs.feesandpay.client.PCSFeesClient;
import uk.gov.hmcts.reform.pcs.feesandpay.exception.FeeNotFoundException;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeDetails;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeType;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.math.BigDecimal;
import java.util.HashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.FEE_REFRESH;

@ExtendWith(MockitoExtension.class)
class RealFeeServiceTest {

    @Mock
    private PCSFeesClient pcsFeesClient;
    @Mock
    private FeeRegisterCacheService feeRegisterCacheService;
    @Mock
    private FeatureToggleService featureToggleService;

    @InjectMocks
    private FeeService underTest;

    @Test
    void shouldReadAFlatFeeFromTheCacheWhenFeeRefreshIsEnabled() {
        when(featureToggleService.isEnabled(FEE_REFRESH)).thenReturn(true);
        FeeDetails cached = FeeDetails.builder()
            .code("FEE0412")
            .description("Recovery of Land - County Court")
            .version(4)
            .feeAmount(new BigDecimal("404.00"))
            .build();
        when(feeRegisterCacheService.getFlatFee(FeeType.CASE_ISSUE_FEE)).thenReturn(cached);

        FeeDetails feeDetails = underTest.getFee(FeeType.CASE_ISSUE_FEE, new BigDecimal("2500.00"));

        assertThat(feeDetails).isEqualTo(cached);
        verify(feeRegisterCacheService).getFlatFee(FeeType.CASE_ISSUE_FEE);
        verifyNoInteractions(pcsFeesClient);
    }

    @Test
    void shouldLookUpAFlatFeeLiveWhenFeeRefreshIsDisabled() {
        when(featureToggleService.isEnabled(FEE_REFRESH)).thenReturn(false);
        BigDecimal amountOrVolume = new BigDecimal("2500.00");
        FeeLookupResponseDto response = FeeLookupResponseDto.builder()
            .code("FEE0412")
            .description("Recovery of Land - County Court")
            .version(4)
            .feeAmount(new BigDecimal("404.00"))
            .build();
        when(pcsFeesClient.lookupFee(FeeType.CASE_ISSUE_FEE, amountOrVolume)).thenReturn(response);

        FeeDetails feeDetails = underTest.getFee(FeeType.CASE_ISSUE_FEE, amountOrVolume);

        assertThat(feeDetails.getCode()).isEqualTo("FEE0412");
        assertThat(feeDetails.getFeeAmount()).isEqualTo(new BigDecimal("404.00"));
        verifyNoInteractions(feeRegisterCacheService);
    }

    @Test
    void shouldThrowFeeNotFoundExceptionWhenFlatLookupFailsAndFeeRefreshIsDisabled() {
        when(featureToggleService.isEnabled(FEE_REFRESH)).thenReturn(false);
        Request request = Request.create(
            Request.HttpMethod.GET, "/fees/lookup", new HashMap<>(), null, new RequestTemplate());
        when(pcsFeesClient.lookupFee(FeeType.GEN_APP_STANDARD_FEE, null))
            .thenThrow(new NotFound("Fee not found", request, null, null));

        assertThatThrownBy(() -> underTest.getFee(FeeType.GEN_APP_STANDARD_FEE))
            .isInstanceOf(FeeNotFoundException.class)
            .hasMessageContaining("Unable to retrieve fee: " + FeeType.GEN_APP_STANDARD_FEE)
            .hasCauseInstanceOf(NotFound.class);

        verifyNoInteractions(feeRegisterCacheService);
    }

    @Test
    void shouldLookUpARangedCounterclaimFeeLive() {
        BigDecimal claimAmountInPounds = new BigDecimal("2500.00");
        FeeLookupResponseDto response = FeeLookupResponseDto.builder()
            .code("FEE0001")
            .description("Counterclaim")
            .version(2)
            .feeAmount(new BigDecimal("115.00"))
            .build();
        when(pcsFeesClient.lookupFee(FeeType.COUNTER_CLAIM_RANGED, claimAmountInPounds)).thenReturn(response);

        FeeDetails feeDetails = underTest.getFee(FeeType.COUNTER_CLAIM_RANGED, claimAmountInPounds);

        assertThat(feeDetails.getCode()).isEqualTo("FEE0001");
        assertThat(feeDetails.getFeeAmount()).isEqualTo(new BigDecimal("115.00"));
        verifyNoInteractions(feeRegisterCacheService);
    }

    @Test
    void shouldThrowFeeNotFoundExceptionWhenRangedLookupFails() {
        Request request = Request.create(
            Request.HttpMethod.GET, "/fees/lookup", new HashMap<>(), null, new RequestTemplate());
        when(pcsFeesClient.lookupFee(FeeType.COUNTER_CLAIM, null))
            .thenThrow(new NotFound("Fee not found", request, null, null));

        assertThatThrownBy(() -> underTest.getFee(FeeType.COUNTER_CLAIM))
            .isInstanceOf(FeeNotFoundException.class)
            .hasMessageContaining("Unable to retrieve fee: " + FeeType.COUNTER_CLAIM)
            .hasCauseInstanceOf(NotFound.class);

        verify(feeRegisterCacheService, never()).getFlatFee(FeeType.COUNTER_CLAIM);
    }

}
