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

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class FeeService {

    private static final Set<FeeType> RANGED_FEE_TYPES = EnumSet.of(
        FeeType.COUNTER_CLAIM,
        FeeType.COUNTER_CLAIM_RANGED
    );

    private final PCSFeesClient pcsFeesClient;
    private final FeeRegisterCacheRepository feeRegisterCacheRepository;
    private final FeeRegisterCacheRefreshService feeRegisterCacheRefreshService;

    /**
     * Retrieves fee information from the local fee cache, falling back to the Fees Register when the cache
     * has no row for the fee type. The key must exist in {@link FeesConfiguration}; otherwise a
     * {@link FeeNotFoundException} is thrown. Ranged counterclaim fees are always read from the Fees Register.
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
        if (RANGED_FEE_TYPES.contains(feeType)) {
            return FeeDetails.fromFeeLookupResponse(lookupLive(feeType, amountOrVolume));
        }
        return feeRegisterCacheRepository.findByFeeType(feeType.getCode())
            .map(this::toFeeDetails)
            .orElseGet(() -> lookupAndCache(feeType, amountOrVolume));
    }

    private FeeDetails lookupAndCache(FeeType feeType, BigDecimal amountOrVolume) {
        FeeLookupResponseDto lookedUp = lookupLive(feeType, amountOrVolume);
        feeRegisterCacheRefreshService.saveLookup(feeType, lookedUp);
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
