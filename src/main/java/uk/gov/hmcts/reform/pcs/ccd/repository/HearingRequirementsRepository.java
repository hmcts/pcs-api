package uk.gov.hmcts.reform.pcs.ccd.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingRequirementsEntity;

import java.util.Optional;
import java.util.UUID;

public interface HearingRequirementsRepository extends JpaRepository<HearingRequirementsEntity, UUID> {

    Optional<HearingRequirementsEntity> findFirstByHearingOrderByHmcHearingRequestVersionDesc(HearingEntity hearing);

    boolean existsByHearingAndHmcHearingRequestVersion(HearingEntity hearing, Integer hmcHearingRequestVersion);

}
