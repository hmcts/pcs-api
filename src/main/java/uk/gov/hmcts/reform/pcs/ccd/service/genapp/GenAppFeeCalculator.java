package uk.gov.hmcts.reform.pcs.ccd.service.genapp;

import lombok.AllArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppType;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.HelpWithFeesEntity;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeDetails;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeType;
import uk.gov.hmcts.reform.pcs.feesandpay.service.FeeService;

import java.util.Optional;

@Service
@AllArgsConstructor
public class GenAppFeeCalculator {

    private final FeeService feeService;

    public Optional<FeeDetails> getApplicationFeeDetails(GenAppRequest genAppRequest) {
        return feeDetails(
            genAppRequest.getApplicationType(),
            genAppRequest.getWithin14Days(),
            genAppRequest.getNeedHwf(),
            genAppRequest.getAppliedForHwf(),
            genAppRequest.getHwfReference(),
            genAppRequest.getOtherPartiesAgreed(),
            genAppRequest.getWithoutNotice()
        );
    }

    public Optional<FeeDetails> getApplicationFeeDetails(GenAppEntity genApp) {
        HelpWithFeesEntity helpWithFees = genApp.getHelpWithFeesEntity();
        return feeDetails(
            genApp.getType(),
            genApp.getWithin14Days(),
            genApp.getNeedHwf(),
            genApp.getAppliedForHwf(),
            helpWithFees == null ? null : helpWithFees.getHwfReference(),
            genApp.getOtherPartiesAgreed(),
            genApp.getWithoutNotice()
        );
    }

    private Optional<FeeDetails> feeDetails(
        GenAppType applicationType,
        VerticalYesNo within14Days,
        VerticalYesNo needHwf,
        VerticalYesNo appliedForHwf,
        String hwfReference,
        VerticalYesNo otherPartiesAgreed,
        VerticalYesNo withoutNotice
    ) {
        boolean paymentNeeded = doesFeeApply(applicationType, within14Days)
            && !isHwfReferenceProvided(needHwf, appliedForHwf, hwfReference);

        if (!paymentNeeded) {
            return Optional.empty();
        }

        if (applicationType == GenAppType.SUSPEND) {
            return Optional.of(feeService.getFee(FeeType.GEN_APP_SUSPEND_FEE));
        }

        FeeType feeType;
        if (otherPartiesAgreed == VerticalYesNo.YES || withoutNotice == VerticalYesNo.YES) {
            feeType = FeeType.GEN_APP_STANDARD_FEE;
        } else {
            feeType = FeeType.GEN_APP_MAX_FEE;
        }

        return Optional.of(feeService.getFee(feeType));
    }

    private static boolean doesFeeApply(GenAppType applicationType, VerticalYesNo within14Days) {
        return (applicationType != GenAppType.ADJOURN) || (within14Days == VerticalYesNo.YES);
    }

    private static boolean isHwfReferenceProvided(
        VerticalYesNo needHwf,
        VerticalYesNo appliedForHwf,
        String hwfReference
    ) {
        return needHwf == VerticalYesNo.YES
            && appliedForHwf == VerticalYesNo.YES
            && StringUtils.isNotBlank(hwfReference);
    }

}
