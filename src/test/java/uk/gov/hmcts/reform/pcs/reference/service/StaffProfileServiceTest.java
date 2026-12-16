package uk.gov.hmcts.reform.pcs.reference.service;

import feign.FeignException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.pcs.exception.StaffLookupException;
import uk.gov.hmcts.reform.pcs.reference.api.RdCaseworkerApi;
import uk.gov.hmcts.reform.pcs.reference.api.RdCaseworkerApi.Profile;
import uk.gov.hmcts.reform.pcs.reference.api.RdCaseworkerApi.ProfileRequest;
import uk.gov.hmcts.reform.pcs.reference.api.RdCaseworkerApi.WorkArea;
import uk.gov.hmcts.reform.pcs.security.IdamTokenProvider;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StaffProfileServiceTest {

    private static final String STAFF_ID = "11111111-1111-4111-8111-111111111111";
    private static final ProfileRequest REQUEST = new ProfileRequest(List.of(STAFF_ID));
    private static final Profile ALEX = profile(STAFF_ID, "false", "AAA3");

    @Mock
    private RdCaseworkerApi api;
    @Mock
    private AuthTokenGenerator serviceTokenGenerator;
    @Mock
    private IdamTokenProvider systemUserTokenProvider;

    private StaffProfileService service;

    @BeforeEach
    void setUp() {
        service = new StaffProfileService(api, serviceTokenGenerator, systemUserTokenProvider, "AAA3");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = " ")
    void doesNotCallRdWithoutASelectedId(String id) {
        assertThat(service.findByIdamId(id)).isEmpty();
        verifyNoInteractions(api, serviceTokenGenerator, systemUserTokenProvider);
    }

    @Test
    void usesSelectedIdAndBothSystemAuthenticationTokens() {
        tokens();
        when(api.getProfiles(REQUEST, "service-token", "Bearer system-token"))
            .thenReturn(List.of(profile("other", "false", "AAA3"), ALEX));

        assertThat(service.findByIdamId(STAFF_ID)).contains(ALEX);
        verify(api).getProfiles(REQUEST, "service-token", "Bearer system-token");
    }

    @Test
    void doesNotCacheEmailBetweenContinues() {
        tokens();
        var updated = new Profile(STAFF_ID, "Alex", "Smith", "updated@example.test", "false", ALEX.workAreas());
        when(api.getProfiles(REQUEST, "service-token", "Bearer system-token"))
            .thenReturn(List.of(ALEX)).thenReturn(List.of(updated));

        assertThat(service.findByIdamId(STAFF_ID)).contains(ALEX);
        assertThat(service.findByIdamId(STAFF_ID)).contains(updated);
        verify(api, times(2)).getProfiles(REQUEST, "service-token", "Bearer system-token");
    }

    @Test
    void rejectsSuspendedStaffAndOtherServices() {
        tokens();
        when(api.getProfiles(REQUEST, "service-token", "Bearer system-token"))
            .thenReturn(List.of(profile(STAFF_ID, "true", "AAA3"), profile(STAFF_ID, "false", "OTHER"),
                profile("different-id", "false", "AAA3")));
        assertThat(service.findByIdamId(STAFF_ID)).isEmpty();
    }

    @Test
    void rejectsDuplicateMatchingProfiles() {
        tokens();
        when(api.getProfiles(REQUEST, "service-token", "Bearer system-token")).thenReturn(List.of(ALEX, ALEX));
        assertThat(service.findByIdamId(STAFF_ID)).isEmpty();
    }

    @Test
    void handlesAnEmptyResponse() {
        tokens();
        when(api.getProfiles(REQUEST, "service-token", "Bearer system-token")).thenReturn(null).thenReturn(List.of());
        assertThat(service.findByIdamId(STAFF_ID)).isEmpty();
        assertThat(service.findByIdamId(STAFF_ID)).isEmpty();
    }

    @Test
    void returnsEmptyWhenRdCannotFindTheStaffMember() {
        tokens();
        when(api.getProfiles(REQUEST, "service-token", "Bearer system-token"))
            .thenThrow(mock(FeignException.NotFound.class));
        assertThat(service.findByIdamId(STAFF_ID)).isEmpty();
    }

    @Test
    void doesNotExposeUpstreamFailuresAndAllowsRetry() {
        tokens();
        when(api.getProfiles(REQUEST, "service-token", "Bearer system-token"))
            .thenThrow(mock(FeignException.Forbidden.class)).thenReturn(List.of(ALEX));
        assertThatThrownBy(() -> service.findByIdamId(STAFF_ID))
            .isInstanceOf(StaffLookupException.class)
            .hasMessage("Unable to retrieve the selected bailiff's details")
            .hasNoCause();
        assertThat(service.findByIdamId(STAFF_ID)).contains(ALEX);
    }

    @Test
    void doesNotCallRdWhenAuthenticationFails() {
        when(serviceTokenGenerator.generate()).thenThrow(new IllegalStateException("sensitive upstream details"));
        assertThatThrownBy(() -> service.findByIdamId(STAFF_ID)).isInstanceOf(StaffLookupException.class)
            .hasMessageNotContaining("sensitive").hasNoCause();
        verifyNoInteractions(api);
    }

    private void tokens() {
        when(serviceTokenGenerator.generate()).thenReturn("service-token");
        when(systemUserTokenProvider.getAuthToken()).thenReturn("Bearer system-token");
    }

    private static Profile profile(String id, String suspended, String serviceCode) {
        return new Profile(id, "Alex", "Smith", "alex.smith@example.test", suspended,
            List.of(new WorkArea(serviceCode)));
    }
}
