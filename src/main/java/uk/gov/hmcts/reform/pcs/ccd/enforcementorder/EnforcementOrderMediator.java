package uk.gov.hmcts.reform.pcs.ccd.enforcementorder;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.AcceptReject;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static uk.gov.hmcts.reform.pcs.ccd.page.enforcetheorder.confirmeviction.MarkupContent.CONFIRM_EVICTION_SUMMARY_NO_DATES;
import static uk.gov.hmcts.reform.pcs.ccd.page.enforcetheorder.confirmeviction.MarkupContent.CONFIRM_EVICTION_SUMMARY_WITH_DATES;

@Component
@AllArgsConstructor
public class EnforcementOrderMediator {

    private final FeatureToggleService featureToggleService;

    private static final Set<EnforcementState> RISK_ASSESSMENT_STATES = EnumSet.of(
        EnforcementState.CASE_PROGRESSION,
        EnforcementState.BREATHING_SPACE,
        EnforcementState.AWAITING_ENFORCEMENT_OUTCOME,
        EnforcementState.AWAITING_PROPERTY_VISIT,
        EnforcementState.AWAITING_SCHEDULING,
        EnforcementState.AWAITING_BAILIFF_ALLOCATION,
        EnforcementState.JUDICIAL_REFERRAL,
        EnforcementState.HEARING_READINESS,
        EnforcementState.PREPARE_FOR_HEARING_CONDUCT_HEARING,
        EnforcementState.CLOSED,
        EnforcementState.CASE_STAYED
    );

    private static final Set<EnforcementState> UNSUBMITTED_STATES = Set.of(
        EnforcementState.AWAITING_SUBMISSION_TO_HMCTS,
        EnforcementState.REQUESTED_FOR_DELETION,
        EnforcementState.DRAFT_DISCARDED
    );

    private static final Comparator<EnforcementApplicationEntity> SUBMISSION_ORDER = Comparator
        .comparing((EnforcementApplicationEntity application) -> application.getStatementOfTruth().getCompletedDate())
        .thenComparing(EnforcementApplicationEntity::getId, Comparator.nullsFirst(Comparator.naturalOrder()));

    public Optional<EnforcementApplicationEntity> getWarrantApplicationForRiskAssessment(PcsCaseEntity pcsCaseEntity) {
        return submittedWarrantApplications(pcsCaseEntity)
            .filter(application -> RISK_ASSESSMENT_STATES.contains(application.getState()))
            .filter(this::hasAcceptedAndGeneratedWarrant)
            .max(SUBMISSION_ORDER);
    }

    public Optional<EnforcementApplicationEntity> getSubmittedWarrantApplication(PcsCaseEntity pcsCaseEntity) {
        return submittedWarrantApplications(pcsCaseEntity).max(SUBMISSION_ORDER);
    }

    private Stream<EnforcementApplicationEntity> submittedWarrantApplications(PcsCaseEntity pcsCaseEntity) {
        return pcsCaseEntity.getEnforcementApplications().stream()
            .filter(this::isSubmitted)
            .filter(this::isWarrant);
    }

    private boolean isSubmitted(EnforcementApplicationEntity application) {
        return application.getState() != null && !UNSUBMITTED_STATES.contains(application.getState())
            && application.getStatementOfTruth() != null
            && application.getStatementOfTruth().getAccepted() == YesOrNo.YES
            && application.getStatementOfTruth().getCompletedDate() != null;
    }

    private boolean isWarrant(EnforcementApplicationEntity application) {
        return application.getWarrantDetails() != null
            && (application.getType() == null || application.getType() == SelectEnforcementType.WARRANT);
    }

    private boolean hasAcceptedAndGeneratedWarrant(EnforcementApplicationEntity application) {
        var decision = application.getWarrantDetails().getEnforcementApplicationDecision();
        return decision != null && decision.getDecision() == AcceptReject.ACCEPT
            && application.getDocuments().stream()
                .anyMatch(document -> document.getType() == DocumentType.WARRANT_OF_POSSESSION);
    }

    public void handleEnforcementRequirements(PcsCaseEntity pcsCaseEntity, PCSCase pcsCase) {
        if (featureToggleService.isEnabled(FeatureFlag.ENFORCEMENT)
            && pcsCaseEntity != null && pcsCase != null) {
            getEnforcementOrder(pcsCaseEntity).ifPresent(enforcementOrderEntity ->
                Optional.ofNullable(enforcementOrderEntity.getBailiffDate())
                    .ifPresentOrElse(
                        date -> prepareEvictionWithDates(pcsCase, date),
                        () -> prepareEvictionWithNoDates(pcsCase)
                    ));
        }
    }

    public Optional<EnforcementApplicationEntity> getEnforcementOrder(PcsCaseEntity pcsCaseEntity) {
        List<ClaimEntity> claims = pcsCaseEntity.getClaims();
        if (claims != null && !claims.isEmpty()) {
            // At this point we do not know which Enforcement Order the Confirm Eviction is placed against.
            // this to be confirmed beyond this ticket scope (HDPI-4312)
            Set<EnforcementApplicationEntity> enforcementOrderEntities = pcsCaseEntity.getEnforcementApplications();
            if (!enforcementOrderEntities.isEmpty()) {
                return enforcementOrderEntities.stream().findFirst();
            }
        }
        return Optional.empty();
    }

    private void prepareEvictionWithDates(PCSCase pcsCase, LocalDateTime localDateTime) {
        pcsCase.setShowConfirmEvictionJourney(YesOrNo.YES);
        pcsCase.setConfirmEvictionSummaryMarkup(String.format(
            CONFIRM_EVICTION_SUMMARY_WITH_DATES,
            formatDate(localDateTime),
            getEvictionCancellationDeadline(localDateTime)));
    }

    private void prepareEvictionWithNoDates(PCSCase pcsCase) {
        pcsCase.setShowConfirmEvictionJourney(YesOrNo.NO);
        pcsCase.setConfirmEvictionSummaryMarkup(CONFIRM_EVICTION_SUMMARY_NO_DATES);
    }

    public String formatDate(LocalDateTime localDateTime) {
        DateTimeFormatter outputFormatter = DateTimeFormatter
            .ofPattern("EEEE, d MMMM yyyy 'at' h:mma", Locale.UK);
        return localDateTime.format(outputFormatter);
    }

    public String getEvictionCancellationDeadline(LocalDateTime localDateTime) {
        DateTimeFormatter outputFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK);
        return localDateTime.minusHours(72).format(outputFormatter);
    }
}
