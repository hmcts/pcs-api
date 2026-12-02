package uk.gov.hmcts.reform.pcs.ccd.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppState;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface GenAppRepository extends JpaRepository<GenAppEntity, UUID> {

    boolean existsByPcsCaseAndClientReference(PcsCaseEntity pcsCaseEntity, String clientReference);

    boolean existsByPcsCaseCaseReferenceAndPartyIdAndStateIn(
        long caseReference,
        UUID partyId,
        Collection<GenAppState> states
    );

    @Query("select g.pcsCase.caseReference from GenAppEntity g where g.id = :id")
    Long findCaseReferenceById(UUID id);

    Optional<GenAppEntity> findFirstByPcsCaseCaseReferenceAndPartyIdAndStateOrderByApplicationSubmittedDateDesc(
        long caseReference,
        UUID partyId,
        GenAppState state
    );

}
