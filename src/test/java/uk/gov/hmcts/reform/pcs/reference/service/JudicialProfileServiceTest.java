package uk.gov.hmcts.reform.pcs.reference.service;

import feign.FeignException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.pcs.reference.api.RdJudicialApi;
import uk.gov.hmcts.reform.pcs.reference.api.RdJudicialApi.Appointment;
import uk.gov.hmcts.reform.pcs.reference.api.RdJudicialApi.Profile;
import uk.gov.hmcts.reform.pcs.reference.api.RdJudicialApi.ProfileRequest;
import uk.gov.hmcts.reform.pcs.security.IdamTokenProvider;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.config.ClockConfiguration.UK_ZONE_ID;

@ExtendWith(MockitoExtension.class)
class JudicialProfileServiceTest {

    private static final String JUDGE = "test-judge-id";
    private static final String SERVICE_TOKEN = "service-token";
    private static final String IDAM_TOKEN = "Bearer system-user-token";
    private static final ProfileRequest REQUEST = new ProfileRequest(List.of(JUDGE));
    private static final LocalDate TODAY = LocalDate.of(2026, 6, 1);
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-06-01T10:00:00Z"), UK_ZONE_ID);

    @Mock
    private RdJudicialApi judicialApi;
    @Mock
    private AuthTokenGenerator serviceTokenGenerator;
    @Mock
    private IdamTokenProvider systemUserTokenProvider;

    @Test
    void skipsReferenceDataWhenDisabled() {
        assertThat(service(false).orderJudgeName(JUDGE)).isEmpty();
        verifyNoInteractions(judicialApi, serviceTokenGenerator, systemUserTokenProvider);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = " ")
    void skipsReferenceDataWithoutAnIdamId(String idamId) {
        assertThat(service(true).orderJudgeName(idamId)).isEmpty();
        verifyNoInteractions(judicialApi, serviceTokenGenerator, systemUserTokenProvider);
    }

    @Test
    void prefersTheExplicitJudicialStyleAndKnownName() {
        tokens();
        when(judicialApi.getProfiles(REQUEST, SERVICE_TOKEN, IDAM_TOKEN)).thenReturn(List.of(
            new Profile("different-id", "Recorder", "Different Person", null, null, "true", "false", null),
            new Profile(JUDGE, "His Honour Judge", "His Honour Judge Legal Name", "Preferred", "Name",
                "true", "false", List.of(appointment("Circuit Judge", true, null, null)))));

        assertThat(service(true).orderJudgeName(JUDGE)).contains("His Honour Judge Preferred Name");
    }

    @Test
    void usesTheCurrentPrincipalAppointmentAndRemovesThePersonalTitleFromTheFullName() {
        tokens();
        when(judicialApi.getProfiles(REQUEST, SERVICE_TOKEN, IDAM_TOKEN)).thenReturn(List.of(
            new Profile(JUDGE, "Mr", "Mr Test Name", null, "Name", "true", "null", List.of(
                appointment("Retired title", true, null, TODAY.minusDays(1)),
                appointment("Future title", true, TODAY.plusDays(1), null),
                appointment(" ", false, null, null),
                appointment("Other title", false, null, null),
                appointment("Deputy District Judge", true, TODAY, TODAY)))));

        var profiles = service(true);
        assertThat(profiles.orderJudgeName(JUDGE)).contains("Deputy District Judge Test Name");
        assertThat(profiles.orderJudgeName(JUDGE)).contains("Deputy District Judge Test Name");
        verify(judicialApi).getProfiles(REQUEST, SERVICE_TOKEN, IDAM_TOKEN);
    }

    @Test
    void usesTheOnlyCurrentAppointmentWhenNoPrincipalIsRecorded() {
        tokens();
        when(judicialApi.getProfiles(REQUEST, SERVICE_TOKEN, IDAM_TOKEN)).thenReturn(List.of(
            new Profile(JUDGE, null, "Test Name", "Test", null, "true", "false",
                List.of(appointment("Recorder", false, null, null)))));

        assertThat(service(true).orderJudgeName(JUDGE)).contains("Recorder Test Name");
    }

    @Test
    void doesNotGuessWhenSeveralCurrentAppointmentsHaveEqualPriority() {
        tokens();
        when(judicialApi.getProfiles(REQUEST, SERVICE_TOKEN, IDAM_TOKEN)).thenReturn(List.of(
            new Profile(JUDGE, "Dr", "Test Name", null, null, "true", "false", List.of(
                appointment("Recorder", false, null, null),
                appointment("District Judge", false, null, null)))));

        assertThat(service(true).orderJudgeName(JUDGE)).isEmpty();
    }

    @Test
    void returnsNoHeadingWithoutBothANameAndAJudicialTitle() {
        tokens();
        when(judicialApi.getProfiles(REQUEST, SERVICE_TOKEN, IDAM_TOKEN)).thenReturn(List.of(
            new Profile(JUDGE, "Ms", "Ms Test Name", null, null, "true", "false", null)));
        assertThat(service(true).orderJudgeName(JUDGE)).isEmpty();

        when(judicialApi.getProfiles(REQUEST, SERVICE_TOKEN, IDAM_TOKEN)).thenReturn(List.of(
            new Profile(JUDGE, "District Judge", null, null, null, "true", "false", null)));
        assertThat(service(true).orderJudgeName(JUDGE)).isEmpty();
    }

    @Test
    void ignoresInactiveOrDeletedProfiles() {
        tokens();
        when(judicialApi.getProfiles(REQUEST, SERVICE_TOKEN, IDAM_TOKEN)).thenReturn(List.of(
            new Profile(JUDGE, "District Judge", "Test Name", null, null, "false", "false", null),
            new Profile(JUDGE, "Recorder", "Test Name", null, null, "true", "true", null)));

        assertThat(service(true).orderJudgeName(JUDGE)).isEmpty();
    }

    @Test
    void cachesAMissingProfile() {
        tokens();
        when(judicialApi.getProfiles(REQUEST, SERVICE_TOKEN, IDAM_TOKEN))
            .thenThrow(mock(FeignException.NotFound.class));

        var profiles = service(true);
        assertThat(profiles.orderJudgeName(JUDGE)).isEmpty();
        assertThat(profiles.orderJudgeName(JUDGE)).isEmpty();
        verify(judicialApi).getProfiles(REQUEST, SERVICE_TOKEN, IDAM_TOKEN);
    }

    @Test
    void retriesOnTheNextStartAfterAnUpstreamFailure() {
        tokens();
        when(judicialApi.getProfiles(REQUEST, SERVICE_TOKEN, IDAM_TOKEN))
            .thenThrow(mock(FeignException.ServiceUnavailable.class))
            .thenReturn(List.of(new Profile(JUDGE, "Recorder", "Test Name", null, null, "true", "false", null)));

        var profiles = service(true);
        assertThat(profiles.orderJudgeName(JUDGE)).isEmpty();
        assertThat(profiles.orderJudgeName(JUDGE)).contains("Recorder Test Name");
        verify(judicialApi, times(2)).getProfiles(REQUEST, SERVICE_TOKEN, IDAM_TOKEN);
    }

    private void tokens() {
        when(serviceTokenGenerator.generate()).thenReturn(SERVICE_TOKEN);
        when(systemUserTokenProvider.getAuthToken()).thenReturn(IDAM_TOKEN);
    }

    private JudicialProfileService service(boolean enabled) {
        return new JudicialProfileService(judicialApi, serviceTokenGenerator, systemUserTokenProvider, CLOCK, enabled);
    }

    private static Appointment appointment(String title, boolean principal, LocalDate from, LocalDate to) {
        return new Appointment(title, Boolean.toString(principal), null, from, to);
    }
}
