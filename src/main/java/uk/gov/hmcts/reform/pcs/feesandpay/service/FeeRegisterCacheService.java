package uk.gov.hmcts.reform.pcs.feesandpay.service;

import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.reform.fees.client.model.FeeLookupResponseDto;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeeRegisterCacheEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.feeandpay.FeeRegisterCacheRepository;
import uk.gov.hmcts.reform.pcs.feesandpay.client.PCSFeesClient;
import uk.gov.hmcts.reform.pcs.feesandpay.exception.FeeNotFoundException;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeDetails;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeType;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;

@Slf4j
@Service
public class FeeRegisterCacheService {

    static final Duration FRESH_FOR = Duration.ofHours(25);

    private final FeeRegisterCacheRepository feeRegisterCacheRepository;
    private final PCSFeesClient pcsFeesClient;
    private final Clock clock;
    private final TransactionTemplate storeTransaction;

    public FeeRegisterCacheService(
        FeeRegisterCacheRepository feeRegisterCacheRepository,
        PCSFeesClient pcsFeesClient,
        @Qualifier("utcClock") Clock clock,
        PlatformTransactionManager transactionManager
    ) {
        this.feeRegisterCacheRepository = feeRegisterCacheRepository;
        this.pcsFeesClient = pcsFeesClient;
        this.clock = clock;
        this.storeTransaction = new TransactionTemplate(transactionManager);
        this.storeTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * Returns the cached flat fee when it was refreshed within {@link #FRESH_FOR}.
     * Otherwise looks the fee up and stores it. A failed lookup leaves any existing row unchanged.
     */
    public FeeDetails getFlatFee(FeeType feeType) {
        Optional<FeeRegisterCacheEntity> cached = feeRegisterCacheRepository.findById(feeType.getCode());
        if (cached.isPresent() && isFresh(cached.get())) {
            return toFeeDetails(cached.get());
        }

        try {
            FeeLookupResponseDto response = pcsFeesClient.lookupFee(feeType, null);
            FeeDetails feeDetails = FeeDetails.fromFeeLookupResponse(response);
            store(feeType, feeDetails);
            return feeDetails;
        } catch (FeignException e) {
            log.error("Failed to retrieve fee for type: {}", feeType, e);
            throw new FeeNotFoundException("Unable to retrieve fee: " + feeType, e);
        }
    }

    /**
     * Looks up every cached flat fee and stores the result. One failed lookup is logged and the
     * remaining fees are still refreshed. An existing row is left unchanged when its lookup fails.
     */
    public void refreshFlatFees() {
        for (FeeType feeType : FeeService.CACHED_FLAT_FEES) {
            try {
                FeeLookupResponseDto response = pcsFeesClient.lookupFee(feeType, null);
                store(feeType, FeeDetails.fromFeeLookupResponse(response));
            } catch (RuntimeException e) {
                log.error("Failed to refresh cached fee {}", feeType, e);
            }
        }
    }

    public void store(FeeType feeType, FeeDetails feeDetails) {
        storeTransaction.executeWithoutResult(status -> feeRegisterCacheRepository.upsert(
            feeType.getCode(),
            feeDetails.getCode(),
            feeDetails.getFeeAmount(),
            feeDetails.getVersion(),
            feeDetails.getDescription(),
            LocalDateTime.now(clock)
        ));
    }

    private boolean isFresh(FeeRegisterCacheEntity cached) {
        LocalDateTime refreshedAt = cached.getLastRefreshed();
        return refreshedAt != null && !refreshedAt.isBefore(LocalDateTime.now(clock).minus(FRESH_FOR));
    }

    private static FeeDetails toFeeDetails(FeeRegisterCacheEntity cached) {
        return FeeDetails.builder()
            .code(cached.getFeeCode())
            .description(cached.getDescription())
            .feeAmount(cached.getFeeAmount())
            .version(cached.getFeeVersion())
            .build();
    }

}
