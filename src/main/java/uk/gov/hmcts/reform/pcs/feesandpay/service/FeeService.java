package uk.gov.hmcts.reform.pcs.feesandpay.service;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.fees.client.model.FeeLookupResponseDto;
import uk.gov.hmcts.reform.pcs.feesandpay.client.PCSFeesClient;
import uk.gov.hmcts.reform.pcs.feesandpay.config.FeesConfiguration;
import uk.gov.hmcts.reform.pcs.feesandpay.exception.FeeNotFoundException;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeDetails;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeType;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.Set;

import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.FEE_REFRESH;

@Slf4j
@Service
@RequiredArgsConstructor
public class FeeService {

    /**
     * Flat fees with a single price, read from the cache when fee refresh is enabled.
     * hearingFee is excluded: it has no fees.lookup entry.
     * Ranged counterclaim fees are also excluded and are always read from the Fee Register.
     */
    static final Set<FeeType> CACHED_FLAT_FEES = EnumSet.of(
        FeeType.CASE_ISSUE_FEE,
        FeeType.GEN_APP_STANDARD_FEE,
        FeeType.GEN_APP_MAX_FEE,
        FeeType.GEN_APP_SUSPEND_FEE,
        FeeType.COUNTER_CLAIM_FLAT_FEE,
        FeeType.ENFORCEMENT_WARRANT_FEE,
        FeeType.ENFORCEMENT_WRIT_FEE
    );

    private final PCSFeesClient pcsFeesClient;
    private final FeeRegisterCacheService feeRegisterCacheService;
    private final FeatureToggleService featureToggleService;

    /**
     * Retrieves fee information from the Fees Register based on a configured fee type key.
     * The key must exist in {@link FeesConfiguration}; otherwise a {@link FeeNotFoundException} is thrown.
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
        if (CACHED_FLAT_FEES.contains(feeType) && featureToggleService.isEnabled(FEE_REFRESH)) {
            return feeRegisterCacheService.getFlatFee(feeType);
        }
        return lookupLive(feeType, amountOrVolume);
    }

    private FeeDetails lookupLive(FeeType feeType, BigDecimal amountOrVolume) {
        try {
            FeeLookupResponseDto feeLookupResponse = pcsFeesClient.lookupFee(feeType, amountOrVolume);
            log.debug("Successfully retrieved fee: type={}, code={}, amount={}",
                      feeType, feeLookupResponse.getCode(), feeLookupResponse.getFeeAmount());

            return FeeDetails.fromFeeLookupResponse(feeLookupResponse);
        } catch (FeignException e) {
            log.error("Failed to retrieve fee for type: {}", feeType, e);
            throw new FeeNotFoundException("Unable to retrieve fee: " + feeType, e);
        }
    }

}
