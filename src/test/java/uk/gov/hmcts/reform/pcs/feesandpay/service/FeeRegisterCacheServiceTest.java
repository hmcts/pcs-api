package uk.gov.hmcts.reform.pcs.feesandpay.service;

import feign.FeignException.NotFound;
import feign.Request;
import feign.RequestTemplate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import uk.gov.hmcts.reform.fees.client.model.FeeLookupResponseDto;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeeRegisterCacheEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.feeandpay.FeeRegisterCacheRepository;
import uk.gov.hmcts.reform.pcs.feesandpay.client.PCSFeesClient;
import uk.gov.hmcts.reform.pcs.feesandpay.exception.FeeNotFoundException;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeDetails;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeType;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FeeRegisterCacheServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-03T12:00:00Z");
    private static final FeeType FEE_TYPE = FeeType.CASE_ISSUE_FEE;

    @Mock
    private FeeRegisterCacheRepository feeRegisterCacheRepository;
    @Mock
    private PCSFeesClient pcsFeesClient;
    @Mock
    private PlatformTransactionManager transactionManager;

    private FeeRegisterCacheService underTest;

    @BeforeEach
    void setUp() {
        underTest = new FeeRegisterCacheService(
            feeRegisterCacheRepository,
            pcsFeesClient,
            Clock.fixed(NOW, ZoneOffset.UTC),
            transactionManager
        );
    }

    @Test
    void shouldReturnAFeeRefreshedWithinTwentyFiveHours() {
        when(feeRegisterCacheRepository.findById(FEE_TYPE.getCode())).thenReturn(Optional.of(cachedRow(
            LocalDateTime.of(2026, 12, 2, 11, 0))));

        FeeDetails feeDetails = underTest.getFlatFee(FEE_TYPE);

        assertThat(feeDetails.getCode()).isEqualTo("FEE0412");
        assertThat(feeDetails.getFeeAmount()).isEqualTo(new BigDecimal("404.00"));
        assertThat(feeDetails.getVersion()).isEqualTo(4);
        verifyNoInteractions(pcsFeesClient);
        verify(feeRegisterCacheRepository, never()).upsert(any(), any(), any(), any(), any(), any());
    }

    @Test
    void shouldLookUpAndStoreAMissingFee() {
        when(feeRegisterCacheRepository.findById(FEE_TYPE.getCode())).thenReturn(Optional.empty());
        when(pcsFeesClient.lookupFee(FEE_TYPE, null)).thenReturn(liveFee());
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());

        FeeDetails feeDetails = underTest.getFlatFee(FEE_TYPE);

        assertThat(feeDetails.getCode()).isEqualTo("FEE0412");
        verify(pcsFeesClient).lookupFee(FEE_TYPE, null);
        verify(feeRegisterCacheRepository).upsert(
            FEE_TYPE.getCode(),
            "FEE0412",
            new BigDecimal("404.00"),
            4,
            "Recovery of Land - County Court",
            LocalDateTime.of(2026, 12, 3, 12, 0)
        );
    }

    @Test
    void shouldLookUpAFeeOlderThanTwentyFiveHours() {
        when(feeRegisterCacheRepository.findById(FEE_TYPE.getCode())).thenReturn(Optional.of(cachedRow(
            LocalDateTime.of(2026, 12, 2, 10, 59))));
        when(pcsFeesClient.lookupFee(FEE_TYPE, null)).thenReturn(liveFee());
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());

        underTest.getFlatFee(FEE_TYPE);

        verify(pcsFeesClient).lookupFee(FEE_TYPE, null);
        verify(feeRegisterCacheRepository).upsert(any(), any(), any(), any(), any(), any());
    }

    @Test
    void shouldLeaveTheExistingRowWhenTheLookupFails() {
        FeeRegisterCacheEntity existing = cachedRow(LocalDateTime.of(2026, 12, 2, 10, 0));
        when(feeRegisterCacheRepository.findById(FEE_TYPE.getCode())).thenReturn(Optional.of(existing));
        Request request = Request.create(
            Request.HttpMethod.GET, "/fees/lookup", new HashMap<>(), null, new RequestTemplate());
        when(pcsFeesClient.lookupFee(FEE_TYPE, null))
            .thenThrow(new NotFound("Fee not found", request, null, null));

        assertThatThrownBy(() -> underTest.getFlatFee(FEE_TYPE))
            .isInstanceOf(FeeNotFoundException.class)
            .hasCauseInstanceOf(NotFound.class);

        verify(feeRegisterCacheRepository, never()).upsert(any(), any(), any(), any(), any(), any());
        assertThat(existing.getFeeAmount()).isEqualTo(new BigDecimal("404.00"));
        assertThat(existing.getLastRefreshed()).isEqualTo(LocalDateTime.of(2026, 12, 2, 10, 0));
    }

    @Test
    void shouldRefreshTheOtherFlatFeesWhenOneLookupFails() {
        Request request = Request.create(
            Request.HttpMethod.GET, "/fees/lookup", new HashMap<>(), null, new RequestTemplate());
        when(pcsFeesClient.lookupFee(any(FeeType.class), isNull())).thenAnswer(invocation -> {
            FeeType feeType = invocation.getArgument(0);
            if (feeType == FeeType.CASE_ISSUE_FEE) {
                throw new NotFound("Fee not found", request, null, null);
            }
            return liveFee();
        });
        when(transactionManager.getTransaction(any())).thenAnswer(invocation -> new SimpleTransactionStatus());

        underTest.refreshFlatFees();

        verify(pcsFeesClient, times(FeeService.CACHED_FLAT_FEES.size())).lookupFee(any(FeeType.class), isNull());
        verify(feeRegisterCacheRepository, never()).upsert(
            eq(FeeType.CASE_ISSUE_FEE.getCode()), any(), any(), any(), any(), any());
        verify(feeRegisterCacheRepository, times(FeeService.CACHED_FLAT_FEES.size() - 1))
            .upsert(any(), any(), any(), any(), any(), any());
    }

    private static FeeRegisterCacheEntity cachedRow(LocalDateTime lastRefreshed) {
        return FeeRegisterCacheEntity.builder()
            .feeType(FEE_TYPE.getCode())
            .feeCode("FEE0412")
            .feeAmount(new BigDecimal("404.00"))
            .feeVersion(4)
            .description("Recovery of Land - County Court")
            .lastRefreshed(lastRefreshed)
            .build();
    }

    private static FeeLookupResponseDto liveFee() {
        return FeeLookupResponseDto.builder()
            .code("FEE0412")
            .description("Recovery of Land - County Court")
            .version(4)
            .feeAmount(new BigDecimal("404.00"))
            .build();
    }

}
