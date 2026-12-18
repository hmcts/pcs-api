package uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WritEntity;

import java.util.Optional;


public interface WritRepository extends JpaRepository<WritEntity, Integer> {

    @Modifying
    @NativeQuery("""
        UPDATE public.enf_writ
            SET writ_number = GenerateWarrantOrWritNumber(:initialDigit, :typeCharacter)
            WHERE id = :writId AND writ_number IS NULL
        """)
    int assignWritNumber(@Param("writId") int writId,
                         @Param("initialDigit") String initialDigit,
                         @Param("typeCharacter") String typeCharacter);


    @Query("""
        SELECT w.writNumber from WritEntity w
            WHERE w.id = :writId
        """)
    Optional<String> findWritNumberById(@Param("writId") int writId);

}
