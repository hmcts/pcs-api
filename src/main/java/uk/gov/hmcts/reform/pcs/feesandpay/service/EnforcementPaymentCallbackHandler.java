package uk.gov.hmcts.reform.pcs.feesandpay.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.SystemEventResult;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementOrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeePaymentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.EnforcementOrderRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseFlagService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.exception.EnforcementApplicationNotFoundException;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentStatusCallback;
import uk.gov.hmcts.reform.pcs.notify.service.NotificationService;
import uk.gov.hmcts.reform.pcs.notify.template.EmailTemplate;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.UUID;

import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.CASE_PROGRESSION;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.PENDING_CASE_ISSUED;
import static uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentStatus.PAID;

@Component
@Slf4j
@RequiredArgsConstructor
public class EnforcementPaymentCallbackHandler implements PaymentCallbackStrategy {

    private final EnforcementOrderRepository enforcementOrderRepository;
    private final NotificationService notificationService;
    private final PartyService partyService;
    private final FeatureToggleService featureToggleService;
    private final CaseFlagService caseFlagService;

    @Override
    public SystemEventResult handle(PaymentStatusCallback paymentStatusCallback, FeePaymentEntity feePaymentEntity,
                                    String currentState) {
        UUID enfApplicationId = feePaymentEntity.getRelatedEntityId();

        log.info("Handling callback for enforcement app payment for enf Application ID {}", enfApplicationId);

        if (feePaymentEntity.getPaymentStatus() == PAID) {
            EnforcementOrderEntity enforcementOrderEntity = findEnfApplicationEntity(enfApplicationId);
            EnforcementState enforcementState = enforcementOrderEntity.getState();
            if (enforcementState == PENDING_CASE_ISSUED) {
                enforcementOrderEntity.setState(CASE_PROGRESSION);
                enforcementOrderRepository.save(enforcementOrderEntity);
                log.info("Enforcement app {} state updated to CASE_PROGRESSION", enfApplicationId);
                sendApplicationSubmittedEmail(enforcementOrderEntity);
            } else {
                log.warn("Enforcement app {} state {} not valid for this callback", enfApplicationId,
                        enforcementState);
            }
        } else {
            log.warn("The payment was not successful [{}] for enforcement app {} on case {}",
                     feePaymentEntity.getPaymentStatus(), enfApplicationId, paymentStatusCallback.getCcdCaseNumber());
            return null;
        }
        return SystemEventResult.withoutStateTransition("ENFORCEMENT_PAYMENT_CONFIRMED", "Payment Confirmation");
    }

    private EnforcementOrderEntity findEnfApplicationEntity(UUID enfAppId) {
        return enforcementOrderRepository.findById(enfAppId)
                .orElseThrow(() -> new EnforcementApplicationNotFoundException("Unable to find Enforcement app with ID "
                        + enfAppId));
    }

    private void sendApplicationSubmittedEmail(EnforcementOrderEntity enforcementOrderEntity) {
        if (!featureToggleService.isEnabled(FeatureFlag.ENFORCEMENT)) {
            return;
        }

        try {
            SelectEnforcementType enforcementType = SelectEnforcementType.valueOf(
                enforcementOrderEntity.getEnforcementOrder()
                    .getChooseEnforcementType()
                    .getValueCode());

            EmailTemplate template = submittedEmailTemplate(enforcementType);

            if (template == null) {
                log.info("No submitted email for enforcement type {} on enforcement app {}",
                         enforcementType, enforcementOrderEntity.getId());
                return;
            }

            PcsCaseEntity pcsCase = enforcementOrderEntity.getPcsCase();
            PartyEntity claimant = partyService.getPrimaryClaimantPartyEntity(pcsCase);
            LanguageUsed languageUsed = caseFlagService.shouldReceiveWelshCommunications(claimant, pcsCase)
                ? LanguageUsed.WELSH
                : LanguageUsed.ENGLISH;
            notificationService.sendEnforcementSubmittedEmail(claimant, template, languageUsed);
        } catch (Exception e) {
            log.error("Failed to send submitted email for enforcement app {}. Reason: {}",
                      enforcementOrderEntity.getId(), e.getMessage(), e);
        }
    }

    private static EmailTemplate submittedEmailTemplate(SelectEnforcementType enforcementType) {
        return switch (enforcementType) {
            case WARRANT -> EmailTemplate.WARRANT_OF_POSSESSION_SUBMITTED;
            case WRIT -> EmailTemplate.WRIT_OF_POSSESSION_SUBMITTED;
            case WARRANT_OF_RESTITUTION, WRIT_OF_RESTITUTION -> null;
        };
    }
}
