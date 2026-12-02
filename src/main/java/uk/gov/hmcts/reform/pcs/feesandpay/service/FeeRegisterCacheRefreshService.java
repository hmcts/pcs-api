package uk.gov.hmcts.reform.pcs.feesandpay.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.reform.fees.client.model.FeeLookupResponseDto;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeeRegisterCacheEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.feeandpay.FeeRegisterCacheRepository;
import uk.gov.hmcts.reform.pcs.feesandpay.client.PCSFeesClient;
import uk.gov.hmcts.reform.pcs.feesandpay.config.FeesConfiguration;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeType;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Slf4j
@Service
@RequiredArgsConstructor
public class FeeRegisterCacheRefreshService {

    private final FeesConfiguration feesConfiguration;
    private final PCSFeesClient pcsFeesClient;
    private final FeeRegisterCacheRepository feeRegisterCacheRepository;

    public void refresh() {
        for (FeeType feeType : FeeType.values()) {
            if (feesConfiguration.getLookup(feeType) == null || feeType.isRanged()) {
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

    @Transactional(propagation = Propagation.REQUIRES_NEW)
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