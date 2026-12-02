package uk.gov.hmcts.reform.pcs.feesandpay.service;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.fees.client.model.FeeLookupResponseDto;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeeRegisterCacheEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.feeandpay.FeeRegisterCacheRepository;
import uk.gov.hmcts.reform.pcs.feesandpay.client.PCSFeesClient;
import uk.gov.hmcts.reform.pcs.feesandpay.config.FeesConfiguration;
import uk.gov.hmcts.reform.pcs.feesandpay.exception.FeeNotFoundException;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeDetails;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeType;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Slf4j
@Service
@RequiredArgsConstructor
public class FeeService {

    private static final Duration CACHE_MAX_AGE = Duration.ofHours(25);

    private final PCSFeesClient pcsFeesClient;
    private final FeeRegisterCacheRepository feeRegisterCacheRepository;
    private final FeeRegisterCacheRefreshService feeRegisterCacheRefreshService;
    private final FeatureToggleService featureToggleService;

    /**
     * Retrieves fee information from the local fee cache when release 1.4 is enabled, falling back to the Fees
     * Register when the cache has no row or the row is older than 25 hours. With the flag off, and for ranged
     * counterclaim fees, the fee is always
     * read from the Fees Register and is not cached. The key must exist in {@link FeesConfiguration}; otherwise a
     * {@link FeeNotFoundException} is thrown.
     *
     * @param feeType the logical fee type key (e.g., "caseIssued")
     * @return a {@link FeeDetails} representing the fee details
     * @throws FeeNotFoundException if the fee type is not configured or the Fees Register call fails
     */
    public FeeDetails getFee(FeeType feeType) {
        return getFee(feeType, null);
    }

    public FeeDetails getFee(FeeType feeType, BigDecimal amountOrVolume) {
        log.debug("Requesting fee of type: {} amountOrVolume={}", feeType, amountOrVolume);
        if (feeType.isRanged() || !featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)) {
            return FeeDetails.fromFeeLookupResponse(lookupLive(feeType, amountOrVolume));
        }
        return feeRegisterCacheRepository.findByFeeType(feeType.getCode())
            .filter(this::isFresh)
            .map(this::toFeeDetails)
            .orElseGet(() -> lookupAndCache(feeType, amountOrVolume));
    }

    private boolean isFresh(FeeRegisterCacheEntity row) {
        LocalDateTime lastRefreshed = row.getLastRefreshed();
        return lastRefreshed != null
            && lastRefreshed.isAfter(LocalDateTime.now(ZoneOffset.UTC).minus(CACHE_MAX_AGE));
    }

    private FeeDetails lookupAndCache(FeeType feeType, BigDecimal amountOrVolume) {
        FeeLookupResponseDto lookedUp = lookupLive(feeType, amountOrVolume);
        try {
            feeRegisterCacheRefreshService.saveLookup(feeType, lookedUp);
        } catch (RuntimeException e) {
            log.warn("Fee cache write failed for {}", feeType, e);
        }
        return FeeDetails.fromFeeLookupResponse(lookedUp);
    }

    private FeeLookupResponseDto lookupLive(FeeType feeType, BigDecimal amountOrVolume) {
        try {
            FeeLookupResponseDto feeLookupResponse = pcsFeesClient.lookupFee(feeType, amountOrVolume);
            log.debug("Successfully retrieved fee: type={}, code={}, amount={}",
                      feeType, feeLookupResponse.getCode(), feeLookupResponse.getFeeAmount());
            return feeLookupResponse;
        } catch (FeignException e) {
            log.error("Failed to retrieve fee for type: {}", feeType, e);
            throw new FeeNotFoundException("Unable to retrieve fee: " + feeType, e);
        }
    }

    private FeeDetails toFeeDetails(FeeRegisterCacheEntity row) {
        return FeeDetails.builder()
            .code(row.getFeeCode())
            .description(row.getDescription())
            .feeAmount(row.getFeeAmount())
            .version(row.getFeeVersion())
            .build();
    }

}
