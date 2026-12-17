package uk.gov.hmcts.reform.pcs.ccd.service;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.domain.bailiff.WarrantReturn;
import uk.gov.hmcts.reform.pcs.ccd.domain.bailiff.WarrantReturnType;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.WarrantReturnEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WarrantEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.WarrantRepository;
import uk.gov.hmcts.reform.pcs.notify.service.WarrantOutcomeNotificationService;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

@AllArgsConstructor
@Service
@Slf4j
public class WarrantReturnService {

    private final WarrantRepository warrantRepository;
    private final WarrantOutcomeNotificationService warrantOutcomeNotificationService;

    public void addWarrantReturn(WarrantEntity warrantEntity,
                                 WarrantReturn warrantReturn,
                                 PcsCaseEntity pcsCaseEntity) {

        WarrantReturnEntity warrantReturnEntity = createWarrantReturnEntity(warrantReturn);
        warrantEntity.addWarrantReturn(warrantReturnEntity);

        getEnforcementStateChange(warrantReturn)
            .ifPresent(state -> warrantEntity.getEnfApplication().setState(state));

        warrantOutcomeNotificationService.sendWarrantOutcomeEmail(warrantReturn, pcsCaseEntity);

        warrantRepository.save(warrantEntity);
    }

    private WarrantReturnEntity createWarrantReturnEntity(WarrantReturn warrantReturn) {
        return WarrantReturnEntity
            .builder()
            .returnType(warrantReturn.getReturnType())
            .outcome(warrantReturn.getEvictionOutcome())
            .returnName(warrantReturn.getReturnName())
            .additionalDetails(warrantReturn.getAdditionalDetails())
            .outcomeDate(toInstant(warrantReturn.getOutcomeDate()))
            .build();
    }

    private static Instant toInstant(LocalDateTime utcDateTime) {
        return utcDateTime == null ? null : utcDateTime.toInstant(ZoneOffset.UTC);
    }

    private Optional<EnforcementState> getEnforcementStateChange(WarrantReturn warrantReturn) {

        if (warrantReturn.getReturnType() == WarrantReturnType.FINAL) {
            return switch (warrantReturn.getReturnName()) {
                case WARRANT_SUSPENDED, POSSESSION_ORDER_SET_ASIDE, WARRANT_WITHDRAWN,
                     NO_REPLY_TO_ADDITIONAL_INFORMATION_REQUEST, EVICTION_UNSUCCESSFUL_OTHER, EVICTION_SUCCESSFUL,
                     NO_CLAIMANT_OR_AGENT, WARRANT_ISSUED_IN_ERROR, WARRANT_EXPIRED, UNABLE_TO_GAIN_ACCESS,
                     EVICTION_NOT_CONFIRMED, NO_LOCKSMITH, NO_ANIMAL_HANDLER -> Optional.of(EnforcementState.CLOSED);
                default -> {
                    log.warn("Unexpected return name {} for final warrant return type. Not changing state.",
                             warrantReturn.getReturnName());
                    yield Optional.empty();
                }
            };
        } else if (warrantReturn.getReturnType() == WarrantReturnType.INTERIM) {
            return switch (warrantReturn.getReturnName()) {
                case CLAIMANT_ADVISED_DEFENDANT_BREATHING_SPACE, DEFENDANT_STATES_IN_BREATHING_SPACE ->
                    Optional.of(EnforcementState.BREATHING_SPACE);
                case NO_ANIMAL_HANDLER, NO_POLICE_PRESENCE, CHILDREN_UNATTENDED, CROWDS_OR_PROTESTS,
                     OBSTRUCTION_BY_DEFENDANTS, SAFEGUARDING_OR_VULNERABILITY_CONCERNS ->
                    Optional.of(EnforcementState.AWAITING_SCHEDULING);
                case REOPEN_WARRANT -> Optional.of(EnforcementState.AWAITING_BAILIFF_ALLOCATION);
                case APPLICATION_UNSUCCESSFUL, ADDITIONAL_INFORMATION_REQUEST, OTHER_INTERIM_RETURN -> Optional.empty();
                default -> {
                    log.warn(
                        "Unexpected return name {} for interim warrant return type. Not changing state.",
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

}
