package uk.gov.hmcts.reform.pcs.ccd.service.refdata;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.domain.refdata.ReferenceDataCategory;

import java.util.List;
import java.util.Optional;

/**
 * Resolves a Master Reference Data (MRD) key to its display label by reading the local reference-data
 * cache tables populated by ticket HDPI-9562's sync (PR #3163).
 *
 * <p>The cache tables do not share an identical column set (most expose {@code value_cy}, some do not),
 * so rather than a JPA entity per table this reads via a native query whose table name comes only from
 * the fixed {@link ReferenceDataCategory} whitelist — never from caller input — keeping it injection-safe.
 *
 * <p>Lookups return {@link Optional#empty()} whenever the key is null/blank, the row is missing (e.g. an
 * old un-backfilled case, or a key the sync has not yet loaded), or the label is null, so every caller
 * can fall back to the legacy stored string.
 *
 * <p>COORDINATION (HDPI-8826): confirm with the author of PR #3163 (Furqan) that ticket 02 is NOT also
 * adding a lookup/read layer, to avoid duplication.
 */
@Service
@Slf4j
public class ReferenceDataLookupService {

    @PersistenceContext
    private EntityManager entityManager;

    /**
     * Looks up the label for a reference-data key.
     *
     * @param category the reference-data category (selects the cache table)
     * @param key      the MRD key stored on the entity
     * @param welsh    when true, returns the Welsh ({@code value_cy}) label; otherwise English ({@code value_en})
     * @return the label, or empty when the key is null/blank, unresolved, or the label is null
     */
    public Optional<String> lookupLabel(ReferenceDataCategory category, String key, boolean welsh) {
        if (key == null || key.isBlank()) {
            return Optional.empty();
        }

        String labelColumn = welsh && category.isWelshSupported() ? "value_cy" : "value_en";
        String sql = "SELECT " + labelColumn + " FROM " + category.getTableName()
            + " WHERE key = :key AND active = 'YES'";

        List<?> results = entityManager.createNativeQuery(sql)
            .setParameter("key", key)
            .getResultList();

        if (results.isEmpty()) {
            log.debug("No reference data row for category {} key {}", category, key);
            return Optional.empty();
        }

        return Optional.ofNullable((String) results.getFirst());
    }

}
