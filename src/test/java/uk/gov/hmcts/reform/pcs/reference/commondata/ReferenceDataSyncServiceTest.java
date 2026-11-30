package uk.gov.hmcts.reform.pcs.reference.commondata;

import feign.FeignException;
import feign.Request;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.pcs.reference.api.CommonDataApi;
import uk.gov.hmcts.reform.pcs.reference.dto.ListOfValues;
import uk.gov.hmcts.reform.pcs.reference.dto.ListOfValuesResponse;
import uk.gov.hmcts.reform.pcs.security.IdamTokenProvider;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Covers fetching and failure handling. The upsert and deactivation SQL is covered against
 * Postgres in ReferenceDataSyncServiceIT.
 */
@ExtendWith(MockitoExtension.class)
class ReferenceDataSyncServiceTest {

    private static final String SERVICE_ID = "AAA3";
    private static final String IDAM_TOKEN = "Bearer idam-token";
    private static final String S2S_TOKEN = "s2s-token";

    @Mock
    private CommonDataApi commonDataApi;
    @Mock
    private AuthTokenGenerator authTokenGenerator;
    @Mock
    private IdamTokenProvider systemUpdateUserTokenProvider;
    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private TransactionTemplate transactionTemplate;

    private ReferenceDataSyncService underTest;

    @BeforeEach
    void setUp() {
        when(systemUpdateUserTokenProvider.getAuthToken()).thenReturn(IDAM_TOKEN);
        when(authTokenGenerator.generate()).thenReturn(S2S_TOKEN);
        underTest = new ReferenceDataSyncService(
            commonDataApi, authTokenGenerator, systemUpdateUserTokenProvider,
            jdbcTemplate, transactionTemplate, SERVICE_ID
        );
        lenient().doThrow(feignException(404)).when(commonDataApi)
            .getListOfValues(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void shouldRequestEveryCategoryForTheConfiguredService() {
        // when
        underTest.synchronise();

        // then
        for (ReferenceDataSource source : ReferenceDataSource.values()) {
            verify(commonDataApi).getListOfValues(source.getCategoryId(), IDAM_TOKEN, S2S_TOKEN, SERVICE_ID);
        }
    }

    @Test
    void shouldLeaveTablesUnchangedWhenCategoryIsMissingOrEmpty() {
        // given
        respond(ReferenceDataSource.HEARING_TYPE, new ListOfValuesResponse(List.of()));
        respond(ReferenceDataSource.CLAIM_TYPE, new ListOfValuesResponse(null));

        // when
        underTest.synchronise();

        // then
        verifyNoInteractions(transactionTemplate, jdbcTemplate);
    }

    @Test
    void shouldIgnoreValuesWithoutAKey() {
        // given
        respond(ReferenceDataSource.HEARING_TYPE, new ListOfValuesResponse(List.of(lov(" \u00A0", "Blank key"))));

        // when
        underTest.synchronise();

        // then
        verifyNoInteractions(transactionTemplate, jdbcTemplate);
    }

    @Test
    void shouldCarryOnAfterAFailingCategoryAndThenFailTheRun() {
        // given
        doThrow(feignException(500)).when(commonDataApi).getListOfValues(
            eq(ReferenceDataSource.HEARING_TYPE.getCategoryId()), anyString(), anyString(), anyString());

        // when / then
        assertThatThrownBy(() -> underTest.synchronise())
            .isInstanceOf(ReferenceDataSyncException.class)
            .hasMessageContaining(ReferenceDataSource.HEARING_TYPE.getCategoryId());

        for (ReferenceDataSource source : ReferenceDataSource.values()) {
            verify(commonDataApi).getListOfValues(source.getCategoryId(), IDAM_TOKEN, S2S_TOKEN, SERVICE_ID);
        }
    }

    private void respond(ReferenceDataSource source, ListOfValuesResponse response) {
        doReturn(response).when(commonDataApi)
            .getListOfValues(eq(source.getCategoryId()), anyString(), anyString(), anyString());
    }

    private static ListOfValues lov(String key, String valueEn) {
        return new ListOfValues(key, valueEn, null, null, null, null, "Y");
    }

    private static FeignException feignException(int status) {
        Request request = Request.create(Request.HttpMethod.GET, "http://localhost", Map.of(), null,
                                         StandardCharsets.UTF_8, null);
        return FeignException.errorStatus("getListOfValues", feign.Response.builder()
            .status(status).reason("error").request(request).headers(Map.of()).build());
    }
}
