package uk.gov.hmcts.reform.pcs.feesandpay.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.fees.client.model.FeeLookupResponseDto;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeeRegisterCacheEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.feeandpay.FeeRegisterCacheRepository;
import uk.gov.hmcts.reform.pcs.feesandpay.client.PCSFeesClient;
import uk.gov.hmcts.reform.pcs.feesandpay.config.FeesConfiguration;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeType;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class FeeRegisterCacheRefreshService {

    private static final Set<FeeType> RANGED_FEE_TYPES = EnumSet.of(
        FeeType.COUNTER_CLAIM,
        FeeType.COUNTER_CLAIM_RANGED
    );

    private final FeesConfiguration feesConfiguration;
    private final PCSFeesClient pcsFeesClient;
    private final FeeRegisterCacheRepository feeRegisterCacheRepository;

    public void refresh() {
        for (FeeType feeType : FeeType.values()) {
            if (feesConfiguration.getLookup(feeType) == null || RANGED_FEE_TYPES.contains(feeType)) {
                continue;
            }
            try {
                refreshFee(feeType);
            } catch (Exception e) {
                log.error("Fee register cache refresh failed for {}", feeType, e);
            }
        }
    }

    private void refreshFee(FeeType feeType) {
        saveLookup(feeType, pcsFeesClient.lookupFee(feeType));
    }

    public void saveLookup(FeeType feeType, FeeLookupResponseDto lookedUp) {
        FeeRegisterCacheEntity row = feeRegisterCacheRepository.findByFeeType(feeType.getCode())
            .orElseGet(() -> FeeRegisterCacheEntity.builder()
                .feeType(feeType.getCode())
                .build());
        row.setFeeCode(lookedUp.getCode());
        row.setDescription(lookedUp.getDescription());
        row.setFeeAmount(lookedUp.getFeeAmount());
        row.setFeeVersion(lookedUp.getVersion());
        row.setLastRefreshed(LocalDateTime.now(ZoneOffset.UTC));
        feeRegisterCacheRepository.save(row);
    }
}