package uk.gov.hmcts.reform.pcs.notify.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.CaseType;
import uk.gov.hmcts.reform.pcs.ccd.domain.bailiff.WarrantReturn;
import uk.gov.hmcts.reform.pcs.ccd.domain.bailiff.WarrantReturnType;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseNameFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseReferenceFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationClaimType;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationRecipient;
import uk.gov.hmcts.reform.pcs.notify.template.EmailTemplateLanguage;
import uk.gov.hmcts.reform.pcs.notify.template.WarrantOutcomeEmailTemplate;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.enforcement.WarrantOutcomePersonalisation;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.Optional;

@Service
@Slf4j
public class WarrantOutcomeNotificationService {

    private final NotificationService notificationService;
    private final EmailService emailService;
    private final PartyService partyService;
    private final CaseNameFormatter caseNameFormatter;
    private final CaseReferenceFormatter caseReferenceFormatter;
    private final String manageCaseBaseUrl;

    public WarrantOutcomeNotificationService(NotificationService notificationService,
                                             EmailService emailService,
                                             PartyService partyService,
                                             CaseNameFormatter caseNameFormatter,
                                             CaseReferenceFormatter caseReferenceFormatter,
                                             @Value("${manage_case.url}") String manageCaseBaseUrl) {

        this.notificationService = notificationService;
        this.emailService = emailService;
        this.partyService = partyService;
        this.caseNameFormatter = caseNameFormatter;
        this.caseReferenceFormatter = caseReferenceFormatter;
        this.manageCaseBaseUrl = manageCaseBaseUrl;
    }

    public void sendWarrantOutcomeEmail(WarrantReturn warrantReturn, PcsCaseEntity pcsCaseEntity) {

        getEmailTemplate(warrantReturn)
            .ifPresent(emailTemplate -> {
                PartyEntity claimantParty = partyService.getPrimaryClaimantPartyEntity(pcsCaseEntity);

                EmailTemplateLanguage templateLanguage;
                if (pcsCaseEntity.getLegislativeCountry() == LegislativeCountry.WALES) {
                    templateLanguage = EmailTemplateLanguage.WELSH;
                } else {
                    templateLanguage = EmailTemplateLanguage.ENGLISH;
                }

                ClaimEntity mainClaim = pcsCaseEntity.getMainClaim();
                NotificationRecipient claimantRecipient
                    = notificationService.claimantRecipient(mainClaim, claimantParty);

                String bailiffComments
                    = bailiffCommentsRequired(emailTemplate) ? warrantReturn.getAdditionalDetails() : null;

                long caseReference = pcsCaseEntity.getCaseReference();

                WarrantOutcomePersonalisation personalisation = WarrantOutcomePersonalisation.builder()
                    .salutationName(partyService.getPartyName(claimantParty))
                    .caseNumber(caseReferenceFormatter.formatCaseReferenceWithDashes(caseReference))
                    .caseName(caseNameFormatter.formatCaseName(pcsCaseEntity))
                    .caseOverviewUrl(buildCaseOverviewUrl(caseReference))
                    .bailiffComments(bailiffComments)
                    .build();

                emailService.sendEmail(claimantRecipient, emailTemplate,
                                       templateLanguage, personalisation, NotificationClaimType.ENFORCEMENT);

            });
    }

    private static boolean bailiffCommentsRequired(WarrantOutcomeEmailTemplate emailTemplate) {
        return emailTemplate == WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_EVICTION_UNSUCCESSFUL_OTHER;
    }

    private Optional<WarrantOutcomeEmailTemplate> getEmailTemplate(WarrantReturn warrantReturn) {

        if (warrantReturn.getReturnType() == WarrantReturnType.FINAL) {
            return switch (warrantReturn.getReturnName()) {
                case WARRANT_WITHDRAWN ->
                    Optional.of(WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_WITHDRAWN);
                case WARRANT_SUSPENDED ->
                    Optional.of(WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_SUSPENDED);
                case NO_REPLY_TO_ADDITIONAL_INFORMATION_REQUEST ->
                    Optional.of(WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_NO_REPLY_ADDITIONAL_INFO);
                case EVICTION_UNSUCCESSFUL_OTHER ->
                    Optional.of(WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_EVICTION_UNSUCCESSFUL_OTHER);
                case NO_CLAIMANT_OR_AGENT ->
                    Optional.of(WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_NO_CLAIMANT_OR_AGENT);
                case WARRANT_ISSUED_IN_ERROR ->
                    Optional.of(WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_ISSUED_IN_ERROR);
                case WARRANT_EXPIRED ->
                    Optional.of(WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_EXPIRED);
                case UNABLE_TO_GAIN_ACCESS ->
                    Optional.of(WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_UNABLE_TO_GAIN_ACCESS);
                case EVICTION_NOT_CONFIRMED ->
                    Optional.of(WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_EVICTION_NOT_CONFIRMED);
                case NO_LOCKSMITH ->
                    Optional.of(WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_NO_LOCKSMITH_ARRANGED);
                case NO_ANIMAL_HANDLER ->
                    Optional.of(WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_NO_ANIMAL_HANDLER_ARRANGED);
                case POSSESSION_ORDER_SET_ASIDE, EVICTION_SUCCESSFUL -> Optional.empty();
                default -> {
                    log.warn(
                        "Unexpected return name {} for final warrant return type. Not selecting email template.",
                        warrantReturn.getReturnName()
                    );
                    yield Optional.empty();
                }
            };
        } else if (warrantReturn.getReturnType() == WarrantReturnType.INTERIM) {
            return switch (warrantReturn.getReturnName()) {
                case REOPEN_WARRANT ->
                    Optional.of(WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_REOPENED);
                case CLAIMANT_ADVISED_DEFENDANT_BREATHING_SPACE ->
                    Optional.of(WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_CLAIMANT_ADVISED_BREATHING_SPACE);
                case APPLICATION_UNSUCCESSFUL ->
                    Optional.of(WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_APPLICATION_UNSUCCESSFUL);
                case ADDITIONAL_INFORMATION_REQUEST ->
                    Optional.of(WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_ADDITIONAL_INFORMATION_REQUEST);
                case OTHER_INTERIM_RETURN ->
                    Optional.of(WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_OTHER_INTERIM_RETURN);
                case DEFENDANT_STATES_IN_BREATHING_SPACE ->
                    Optional.of(WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_DEFENDANT_STATES_IN_BREATHING_SPACE);
                case NO_ANIMAL_HANDLER ->
                    Optional.of(WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_NO_ANIMAL_HANDLER_BECAUSE_UNAWARE);
                case NO_POLICE_PRESENCE ->
                    Optional.of(WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_POLICE_DID_NOT_ATTEND);
                case CHILDREN_UNATTENDED ->
                    Optional.of(WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_CHILDREN_UNATTENDED);
                case CROWDS_OR_PROTESTS ->
                    Optional.of(WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_CROWDS_OR_PROTESTS);
                case OBSTRUCTION_BY_DEFENDANTS ->
                    Optional.of(WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_OBSTRUCTION_BY_DEFENDANTS);
                case SAFEGUARDING_OR_VULNERABILITY_CONCERNS ->
                    Optional.of(WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_SAFEGUARDING_OR_VULNERABILITY);
                default -> {
                    log.warn(
                        "Unexpected return name {} for interim warrant return type. Not selecting email template.",
                        warrantReturn.getReturnName()
                    );
                    yield Optional.empty();
                }
            };
        } else {
            log.warn("Unexpected return type {}. Not changing state", warrantReturn.getReturnType());
            return Optional.empty();
        }

    }

    private String buildCaseOverviewUrl(long caseReference) {
        return String.format(
            "%s/cases/case-details/%s/%s/%d",
            manageCaseBaseUrl,
            CaseType.getJurisdictionId(),
            CaseType.getCaseType(),
            caseReference
        );
    }

}
