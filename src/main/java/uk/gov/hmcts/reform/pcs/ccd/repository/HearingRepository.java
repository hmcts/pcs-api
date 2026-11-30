package uk.gov.hmcts.reform.pcs.ccd.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;

import java.util.Optional;

public interface HearingRepository extends JpaRepository<HearingEntity, Integer> {

    Optional<HearingEntity> findByHmcHearingId(String hmcHearingId);

}
