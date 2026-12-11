package uk.gov.hmcts.reform.pcs.reference.commondata;

import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.pcs.reference.api.CommonDataApi;
import uk.gov.hmcts.reform.pcs.reference.dto.ListOfValues;
import uk.gov.hmcts.reform.pcs.reference.dto.ListOfValuesResponse;
import uk.gov.hmcts.reform.pcs.security.IdamTokenProvider;

import java.sql.Types;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Copies each CRD list of values into its reference-data table. Postgres does the comparison:
 * unchanged rows are not touched, so last_modified_date only moves when a value changed.
 * Keys that CRD no longer returns are deactivated, never deleted, as domain tables reference them.
 */
@Slf4j
@Service
public class ReferenceDataSyncService {

    private static final String UPSERT = """
        INSERT INTO public.%s AS t (key, value_en, value_cy, lov_order, parent_category, parent_key, active)
        VALUES (?, ?, ?, ?, ?, ?, ?)
        ON CONFLICT (key) DO UPDATE
        SET value_en = EXCLUDED.value_en,
            value_cy = EXCLUDED.value_cy,
            lov_order = EXCLUDED.lov_order,
            parent_category = EXCLUDED.parent_category,
            parent_key = EXCLUDED.parent_key,
            active = EXCLUDED.active,
            last_modified_date = now()
        WHERE (t.value_en, t.value_cy, t.lov_order, t.parent_category, t.parent_key, t.active)
              IS DISTINCT FROM
              (EXCLUDED.value_en, EXCLUDED.value_cy, EXCLUDED.lov_order,
               EXCLUDED.parent_category, EXCLUDED.parent_key, EXCLUDED.active)
        """;

    private static final String DEACTIVATE_MISSING = """
        UPDATE public.%s
        SET active = 'N', last_modified_date = now()
        WHERE active <> 'N' AND key <> ALL (?)
        """;

    // Table names can't be bind parameters, so each statement is built once here from the fixed set of
    // table names in ReferenceDataSource. No external input ever reaches the SQL text.
    private static final Map<ReferenceDataSource, String> UPSERT_SQL = sqlPerTable(UPSERT);
    private static final Map<ReferenceDataSource, String> DEACTIVATE_MISSING_SQL = sqlPerTable(DEACTIVATE_MISSING);

    // [\s ] is \s plus the non-breaking space. Possessive quantifiers, and the lookbehind that only
    // lets the trailing match start where a whitespace run starts, keep both patterns linear.
    private static final Pattern LEADING_WHITESPACE = Pattern.compile("^[\\s\\u00A0]++");
    private static final Pattern TRAILING_WHITESPACE = Pattern.compile("(?<![\\s\\u00A0])[\\s\\u00A0]++$");

    private final CommonDataApi commonDataApi;
    private final AuthTokenGenerator authTokenGenerator;
    private final IdamTokenProvider systemUpdateUserTokenProvider;
    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;
    private final String serviceId;

    public ReferenceDataSyncService(
        CommonDataApi commonDataApi,
        AuthTokenGenerator authTokenGenerator,
        @Qualifier("systemUpdateUserTokenProvider") IdamTokenProvider systemUpdateUserTokenProvider,
        JdbcTemplate jdbcTemplate,
        TransactionTemplate transactionTemplate,
        @Value("${rd-common-data.service-id}") String serviceId
    ) {
        this.commonDataApi = commonDataApi;
        this.authTokenGenerator = authTokenGenerator;
        this.systemUpdateUserTokenProvider = systemUpdateUserTokenProvider;
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = transactionTemplate;
        this.serviceId = serviceId;
    }

    /** Syncs every table; one failing table doesn't stop the others, but fails the run. */
    public void synchronise() {
        List<String> failed = new ArrayList<>();
        for (ReferenceDataSource source : ReferenceDataSource.values()) {
            try {
                synchronise(source);
            } catch (RuntimeException ex) {
                log.error("Reference data sync failed for {}", source.getTableName(), ex);
                failed.add(source.getCategoryId());
            }
        }
        if (!failed.isEmpty()) {
            throw new ReferenceDataSyncException(failed);
        }
    }

    private void synchronise(ReferenceDataSource source) {
        Collection<ListOfValues> values = fetch(source);
        if (values.isEmpty()) {
            // An empty or missing list is treated as a CRD problem, not as "every key removed".
            log.warn("No values returned for {}; {} left unchanged", source.getCategoryId(), source.getTableName());
            return;
        }

        transactionTemplate.executeWithoutResult(status -> {
            int changed = upsert(source, values);
            int deactivated = deactivateMissing(source, values);
            log.info("Reference data {}: {} inserted or updated, {} deactivated",
                     source.getTableName(), changed, deactivated);
        });
    }

    private Collection<ListOfValues> fetch(ReferenceDataSource source) {
        ListOfValuesResponse response;
        try {
            response = commonDataApi.getListOfValues(
                source.getCategoryId(),
                systemUpdateUserTokenProvider.getAuthToken(),
                authTokenGenerator.generate(),
                serviceId
            );
        } catch (FeignException.NotFound ex) {
            return List.of();
        }
        if (response == null || response.listOfValues() == null) {
            return List.of();
        }

        // CRD can return the same key more than once; keep the active entry.
        return response.listOfValues().stream()
            .filter(Objects::nonNull)
            .map(ReferenceDataSyncService::clean)
            .filter(value -> value.key() != null)
            .collect(Collectors.toMap(
                ListOfValues::key, Function.identity(),
                (a, b) -> isActive(a) ? a : b, LinkedHashMap::new))
            .values();
    }

    private int upsert(ReferenceDataSource source, Collection<ListOfValues> values) {
        String sql = UPSERT_SQL.get(source);
        int[][] counts = jdbcTemplate.batchUpdate(sql, values, values.size(), (ps, value) -> {
            ps.setString(1, value.key());
            ps.setString(2, value.valueEn());
            ps.setString(3, value.valueCy());
            ps.setObject(4, value.lovOrder() == null ? null : value.lovOrder().intValue(), Types.INTEGER);
            ps.setString(5, value.parentCategory());
            ps.setString(6, value.parentKey());
            // CRD also sends other flags, such as 'D'; anything but 'Y' is stored as inactive.
            ps.setString(7, isActive(value) ? "Y" : "N");
        });
        int total = 0;
        for (int[] batch : counts) {
            for (int count : batch) {
                total += count;
            }
        }
        return total;
    }

    private int deactivateMissing(ReferenceDataSource source, Collection<ListOfValues> values) {
        String sql = DEACTIVATE_MISSING_SQL.get(source);
        String[] keys = values.stream().map(ListOfValues::key).toArray(String[]::new);
        return jdbcTemplate.update(sql, ps ->
            ps.setArray(1, ps.getConnection().createArrayOf("varchar", keys)));
    }

    private static Map<ReferenceDataSource, String> sqlPerTable(String template) {
        Map<ReferenceDataSource, String> sql = new EnumMap<>(ReferenceDataSource.class);
        for (ReferenceDataSource source : ReferenceDataSource.values()) {
            sql.put(source, template.formatted(source.getTableName()));
        }
        return Collections.unmodifiableMap(sql);
    }

    private static boolean isActive(ListOfValues value) {
        return "Y".equalsIgnoreCase(value.activeFlag());
    }

    // CRD values can carry leading/trailing whitespace, including non-breaking spaces.
    private static ListOfValues clean(ListOfValues value) {
        return new ListOfValues(
            trim(value.key()), trim(value.valueEn()), trim(value.valueCy()), value.lovOrder(),
            trim(value.parentCategory()), trim(value.parentKey()), trim(value.activeFlag())
        );
    }

    private static String trim(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = TRAILING_WHITESPACE.matcher(LEADING_WHITESPACE.matcher(value).replaceFirst(""))
            .replaceFirst("");
        return trimmed.isEmpty() ? null : trimmed;
    }
}
