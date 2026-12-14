package uk.gov.hmcts.reform.pcs.reference.commondata;

import feign.FeignException;
import feign.Request;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.reference.api.CommonDataApi;
import uk.gov.hmcts.reform.pcs.reference.dto.ListOfValues;
import uk.gov.hmcts.reform.pcs.reference.dto.ListOfValuesResponse;
import uk.gov.hmcts.reform.pcs.security.IdamTokenProvider;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Runs the sync against the real schema to cover the upsert and deactivation SQL. Uses
 * claim_type, which Flyway creates empty, with every other category answering 404.
 */
@PcsCcdEventTest
class ReferenceDataSyncServiceIT extends AbstractPostgresContainerIT {

    private static final ReferenceDataSource SOURCE = ReferenceDataSource.CLAIM_TYPE;

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private TransactionTemplate transactionTemplate;

    private final CommonDataApi commonDataApi = mock(CommonDataApi.class);
    private ReferenceDataSyncService underTest;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("UPDATE public.claim SET claim_type_key = NULL");
        jdbcTemplate.update("DELETE FROM public.claim_type");

        AuthTokenGenerator authTokenGenerator = mock(AuthTokenGenerator.class);
        IdamTokenProvider idamTokenProvider = mock(IdamTokenProvider.class);
        when(authTokenGenerator.generate()).thenReturn("s2s-token");
        when(idamTokenProvider.getAuthToken()).thenReturn("Bearer idam-token");
        lenient().doThrow(feignException(404)).when(commonDataApi)
            .getListOfValues(anyString(), anyString(), anyString(), anyString());

        underTest = new ReferenceDataSyncService(
            commonDataApi, authTokenGenerator, idamTokenProvider, jdbcTemplate, transactionTemplate, "AAA3"
        );
    }

    @Test
    void shouldInsertNewValues() {
        // given
        stub(lov("AAA3-SLD", "Social landlord", "Landlord cymdeithasol", 1L, "Y"),
             lov("AAA3-OLD", "Retired", null, 2L, "N"));

        // when
        underTest.synchronise();

        // then
        assertThat(row("AAA3-SLD")).containsEntry("value_en", "Social landlord")
            .containsEntry("value_cy", "Landlord cymdeithasol")
            .containsEntry("lov_order", 1)
            .containsEntry("active", "Y");
        assertThat(row("AAA3-OLD")).containsEntry("active", "N");
    }

    @Test
    void shouldStoreFlagsOtherThanYAsInactive() {
        // given: CRD sends 'D' as well as 'Y' / 'N'
        stub(lov("AAA3-SLD", "Social landlord", null, 1L, "D"),
             lov("AAA3-WSL", "Wales", null, 2L, "y"));

        // when
        underTest.synchronise();

        // then
        assertThat(row("AAA3-SLD")).containsEntry("active", "N");
        assertThat(row("AAA3-WSL")).containsEntry("active", "Y");
    }

    @Test
    void shouldHaveMigratedSeededActiveValuesToCrdFlags() {
        // then: V038 seeded judge_type with 9 rows, all 'YES' while active was the yes_no enum
        assertThat(jdbcTemplate.queryForList("SELECT DISTINCT active FROM public.judge_type", String.class))
            .containsExactly("Y");
        assertThat(jdbcTemplate.queryForMap(
            "SELECT data_type, character_maximum_length, is_nullable FROM information_schema.columns "
                + "WHERE table_schema = 'public' AND table_name = 'judge_type' AND column_name = 'active'"))
            .containsEntry("data_type", "character varying")
            .containsEntry("character_maximum_length", 1)
            .containsEntry("is_nullable", "NO");
        // V070 had already changed entity_role_code to 'Y' / 'N', so its 'Y' rows must stay 'Y'
        assertThat(jdbcTemplate.queryForObject(
            "SELECT active FROM public.entity_role_code WHERE key = 'CLAI'", String.class))
            .isEqualTo("Y");
    }

    @Test
    void shouldKeepSeededValuesWhileCrdDoesNotReturnTheCategory() {
        // when: every category except claim_type answers 404
        underTest.synchronise();

        // then: V080 seeded these from the agreed MRD values
        assertThat(activeKeys("claim_outcome_type")).containsExactly(
            "AAA3-outright", "AAA3-suspend", "AAA3-accelerated", "AAA3-trespass", "AAA3-struck-out",
            "AAA3-withdrawn");
        assertThat(activeKeys("general_application_type")).containsExactly(
            "ga-suspend", "ga-adjourn", "ga-set-aside", "ga-transfer-hc", "ga-other");
        assertThat(activeKeys("enforcement_type")).containsExactly(
            "warr-possession", "writ-possession", "warr-restitution", "writ-restitution", "writ-possession-mort",
            "writ-possession-tres");
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM public.track_type", Integer.class))
            .isZero();
    }

    @Test
    void shouldReferenceTheNewReferenceTablesFromTheDomainTables() {
        // when
        List<Map<String, Object>> foreignKeys = jdbcTemplate.queryForList(
            "SELECT kcu.table_name, kcu.column_name, ccu.table_name AS referenced_table "
                + "FROM information_schema.table_constraints tc "
                + "JOIN information_schema.key_column_usage kcu ON kcu.constraint_name = tc.constraint_name "
                + "JOIN information_schema.constraint_column_usage ccu ON ccu.constraint_name = tc.constraint_name "
                + "WHERE tc.constraint_type = 'FOREIGN KEY' AND tc.table_schema = 'public' "
                + "AND ccu.table_name IN ('claim_outcome_type', 'general_application_type', 'enforcement_type')");

        // then
        assertThat(foreignKeys).containsExactlyInAnyOrder(
            Map.of("table_name", "claim", "column_name", "claim_outcome_type_key",
                   "referenced_table", "claim_outcome_type"),
            Map.of("table_name", "general_application", "column_name", "general_application_type_key",
                   "referenced_table", "general_application_type"),
            Map.of("table_name", "enf_application", "column_name", "enforcement_type_key",
                   "referenced_table", "enforcement_type"));
    }

    @Test
    void shouldLeaveUnchangedRowsUntouched() {
        // given
        stub(lov("AAA3-SLD", "Social landlord", null, 1L, "Y"));
        underTest.synchronise();

        // when
        underTest.synchronise();

        // then
        assertThat(lastModified("AAA3-SLD")).isNull();
    }

    @Test
    void shouldUpdateChangedRowsAndStampThem() {
        // given
        stub(lov("AAA3-SLD", "Social landlord", null, 1L, "Y"));
        underTest.synchronise();
        stub(lov("AAA3-SLD", "Social landlord (England)", null, 1L, "Y"));

        // when
        underTest.synchronise();

        // then
        assertThat(row("AAA3-SLD")).containsEntry("value_en", "Social landlord (England)");
        assertThat(lastModified("AAA3-SLD")).isNotNull();
    }

    @Test
    void shouldDeactivateKeysNoLongerReturned() {
        // given
        stub(lov("AAA3-SLD", "Social landlord", null, 1L, "Y"), lov("AAA3-WSL", "Wales", null, 2L, "Y"));
        underTest.synchronise();
        stub(lov("AAA3-SLD", "Social landlord", null, 1L, "Y"));

        // when
        underTest.synchronise();

        // then
        assertThat(row("AAA3-WSL")).containsEntry("active", "N");
        assertThat(row("AAA3-SLD")).containsEntry("active", "Y");
    }

    @Test
    void shouldLeaveTableUnchangedWhenCategoryComesBackEmpty() {
        // given
        stub(lov("AAA3-SLD", "Social landlord", null, 1L, "Y"));
        underTest.synchronise();
        doReturn(new ListOfValuesResponse(List.of())).when(commonDataApi)
            .getListOfValues(eq(SOURCE.getCategoryId()), anyString(), anyString(), anyString());

        // when
        underTest.synchronise();

        // then
        assertThat(row("AAA3-SLD")).containsEntry("active", "Y");
    }

    @Test
    void shouldKeepTheActiveEntryForDuplicateKeysAndTrimPadding() {
        // given
        stub(lov(" AAA3-SLD\u00A0", "\u00A0Social landlord ", null, 1L, "Y"),
             lov("AAA3-SLD", "Old", null, 1L, "N"));

        // when
        underTest.synchronise();

        // then
        assertThat(row("AAA3-SLD")).containsEntry("value_en", "Social landlord").containsEntry("active", "Y");
    }

    private void stub(ListOfValues... values) {
        doReturn(new ListOfValuesResponse(List.of(values))).when(commonDataApi)
            .getListOfValues(eq(SOURCE.getCategoryId()), anyString(), anyString(), anyString());
    }

    private Map<String, Object> row(String key) {
        return jdbcTemplate.queryForMap(
            "SELECT value_en, value_cy, lov_order, active FROM public.claim_type WHERE key = ?", key);
    }

    private List<String> activeKeys(String table) {
        // table is one of the fixed names in this test, never external input
        return jdbcTemplate.queryForList(
            "SELECT key FROM public." + table + " WHERE active = 'Y' ORDER BY lov_order", String.class);
    }

    private Timestamp lastModified(String key) {
        return jdbcTemplate.queryForObject(
            "SELECT last_modified_date FROM public.claim_type WHERE key = ?", Timestamp.class, key);
    }

    private static ListOfValues lov(String key, String valueEn, String valueCy, Long order, String activeFlag) {
        return new ListOfValues(key, valueEn, valueCy, order, null, null, activeFlag);
    }

    private static FeignException feignException(int status) {
        Request request = Request.create(Request.HttpMethod.GET, "http://localhost", Map.of(), null,
                                         StandardCharsets.UTF_8, null);
        return FeignException.errorStatus("getListOfValues", feign.Response.builder()
            .status(status).reason("error").request(request).headers(Map.of()).build());
    }
}
