package uk.gov.hmcts.reform.pcs.ccd.service.genapp;

import lombok.AllArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.UploadedDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppType;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeDetails;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeType;
import uk.gov.hmcts.reform.pcs.feesandpay.service.FeeService;

import java.util.List;
import java.util.Optional;

@Service
@AllArgsConstructor
public class GenAppFeeCalculator {

    private final FeeService feeService;

    public Optional<FeeDetails> getApplicationFeeDetails(GenAppRequest genAppRequest) {

        boolean paymentNeeded = doesFeeApply(genAppRequest) && !isHwfReferenceProvided(genAppRequest);

        if (!paymentNeeded) {
            return Optional.empty();
        }

        if (genAppRequest.getApplicationType() == GenAppType.SUSPEND) {
            return Optional.of(feeService.getFee(FeeType.GEN_APP_SUSPEND_FEE));
        }

        VerticalYesNo otherPartiesAgreed = genAppRequest.getOtherPartiesAgreed();
        FeeType feeType;
        if (otherPartiesAgreed == VerticalYesNo.YES) {
            feeType = FeeType.GEN_APP_STANDARD_FEE;
        } else {
            if (genAppRequest.getWithoutNotice() == VerticalYesNo.YES) {
                feeType = FeeType.GEN_APP_STANDARD_FEE;
            } else {
                feeType = FeeType.GEN_APP_MAX_FEE;
            }
        }

        return Optional.of(feeService.getFee(feeType));
    }

    public Optional<FeeDetails> getApplicationFeeDetails(GenAppEntity genApp) {
        return getApplicationFeeDetails(new EntityGenAppRequest(genApp));
    }

    private static boolean doesFeeApply(GenAppRequest genAppRequest) {
        GenAppType applicationType = genAppRequest.getApplicationType();

        return (applicationType != GenAppType.ADJOURN)
            || (genAppRequest.getWithin14Days() == VerticalYesNo.YES);
    }

    private static boolean isHwfReferenceProvided(GenAppRequest genAppRequest) {
        return genAppRequest.getNeedHwf() == VerticalYesNo.YES
            && genAppRequest.getAppliedForHwf() == VerticalYesNo.YES
            && StringUtils.isNotBlank(genAppRequest.getHwfReference());
    }

    private static final class EntityGenAppRequest implements GenAppRequest {

        private final GenAppEntity genApp;

        private EntityGenAppRequest(GenAppEntity genApp) {
            this.genApp = genApp;
        }

        @Override
        public GenAppType getApplicationType() {
            return genApp.getType();
        }

        @Override
        public VerticalYesNo getWithin14Days() {
            return genApp.getWithin14Days();
        }

        @Override
        public VerticalYesNo getNeedHwf() {
            return genApp.getNeedHwf();
        }

        @Override
        public VerticalYesNo getAppliedForHwf() {
            return genApp.getAppliedForHwf();
        }

        @Override
        public String getHwfReference() {
            return genApp.getHelpWithFeesEntity() == null ? null : genApp.getHelpWithFeesEntity().getHwfReference();
        }

        @Override
        public VerticalYesNo getOtherPartiesAgreed() {
            return genApp.getOtherPartiesAgreed();
        }

        @Override
        public VerticalYesNo getWithoutNotice() {
            return genApp.getWithoutNotice();
        }

        @Override
        public String getWithoutNoticeReason() {
            return null;
        }

        @Override
        public String getWhatOrderWanted() {
            return null;
        }

        @Override
        public VerticalYesNo getHasSupportingDocuments() {
            return null;
        }

        @Override
        public List<ListValue<UploadedDocument>> getUploadedDocuments() {
            return null;
        }

        @Override
        public LanguageUsed getLanguageUsed() {
            return null;
        }

        @Override
        public VerticalYesNo getSotAccepted() {
            return null;
        }

        @Override
        public String getSotFullName() {
            return null;
        }

        @Override
        public String getSotFirmName() {
            return null;
        }

        @Override
        public String getSotPositionHeld() {
            return null;
        }
    }

}
