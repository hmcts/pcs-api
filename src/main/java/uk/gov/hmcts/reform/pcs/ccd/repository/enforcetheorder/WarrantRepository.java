package uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WarrantEntity;

import java.util.Optional;


public interface WarrantRepository extends JpaRepository<WarrantEntity, Integer> {

    @Modifying
    @NativeQuery("""
        UPDATE public.enf_warrant
            SET warrant_number = GenerateWarrantOrWritNumber(:initialDigit, :typeCharacter)
            WHERE id = :warrantId AND warrant_number IS NULL
        """)
    int assignWarrantNumber(@Param("warrantId") int warrantId,
                            @Param("initialDigit") String initialDigit,
                            @Param("typeCharacter") String typeCharacter);

    @Query("""
        SELECT w.warrantNumber from WarrantEntity w
            WHERE w.id = :warrantId
        """)
    Optional<String> findWarrantNumberById(@Param("warrantId") int warrantId);

}
