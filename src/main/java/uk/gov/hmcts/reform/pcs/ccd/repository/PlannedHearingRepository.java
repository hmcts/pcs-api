package uk.gov.hmcts.reform.pcs.ccd.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.PlannedHearingEntity;

import java.util.Optional;
import java.util.UUID;

public interface PlannedHearingRepository extends JpaRepository<PlannedHearingEntity, UUID> {

    Optional<PlannedHearingEntity> findFirstByHearingOrderByPcsPlannedHearingVersionDesc(HearingEntity hearing);

}
