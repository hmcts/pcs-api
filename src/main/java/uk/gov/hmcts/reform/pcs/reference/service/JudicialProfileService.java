package uk.gov.hmcts.reform.pcs.reference.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.pcs.reference.api.RdJudicialApi;
import uk.gov.hmcts.reform.pcs.reference.api.RdJudicialApi.Appointment;
import uk.gov.hmcts.reform.pcs.reference.api.RdJudicialApi.Profile;
import uk.gov.hmcts.reform.pcs.reference.api.RdJudicialApi.ProfileRequest;
import uk.gov.hmcts.reform.pcs.security.IdamTokenProvider;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

@Service
@Slf4j
public class JudicialProfileService {

    private static final Pattern JUDICIAL_STYLE = Pattern.compile(
        "\\b(judge|justice|recorder|master|registrar|magistrate|coroner)\\b", Pattern.CASE_INSENSITIVE);

    private final RdJudicialApi judicialApi;
    private final AuthTokenGenerator serviceTokenGenerator;
    private final IdamTokenProvider systemUserTokenProvider;
    private final Clock ukClock;
    private final boolean enabled;
    private final Cache<String, Optional<Profile>> profiles = Caffeine.newBuilder()
        .maximumSize(10_000)
        .expireAfterWrite(Duration.ofHours(1))
        .build();

    public JudicialProfileService(RdJudicialApi judicialApi, AuthTokenGenerator serviceTokenGenerator,
                                  @Qualifier("systemUpdateUserTokenProvider")
                                  IdamTokenProvider systemUserTokenProvider, @Qualifier("ukClock") Clock ukClock,
                                  @Value("${rd-judicial.enabled}") boolean enabled) {
        this.judicialApi = judicialApi;
        this.serviceTokenGenerator = serviceTokenGenerator;
        this.systemUserTokenProvider = systemUserTokenProvider;
        this.ukClock = ukClock;
        this.enabled = enabled;
    }

    public Optional<String> orderJudgeName(String idamId) {
        return findByIdamId(idamId).flatMap(profile -> judicialTitle(profile)
            .flatMap(title -> judgeName(profile).map(name -> title + " " + name)));
    }

    /** The judge's active Judicial Reference Data profile, cached per judge; empty when it cannot be found. */
    public Optional<Profile> findByIdamId(String idamId) {
        if (!enabled || idamId == null || idamId.isBlank()) {
            return Optional.empty();
        }
        try {
            return profiles.get(idamId, this::loadProfile);
        } catch (RuntimeException ex) {
            // Leave failed requests out of the cache, and do not log exception bodies from IDAM or JRD.
            log.warn("Unable to look up Judicial Reference Data: {}", ex.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private Optional<Profile> loadProfile(String idamId) {
        List<Profile> results;
        try {
            results = judicialApi.getProfiles(new ProfileRequest(List.of(idamId)),
                serviceTokenGenerator.generate(), systemUserTokenProvider.getAuthToken());
        } catch (FeignException.NotFound ex) {
            return Optional.empty();
        }
        return results == null ? Optional.empty() : results.stream()
            .filter(profile -> idamId.equalsIgnoreCase(profile.sidamId()))
            .filter(profile -> !"false".equalsIgnoreCase(profile.activeFlag()))
            .filter(profile -> !Boolean.parseBoolean(profile.deletedFlag()))
            .findFirst();
    }

    private Optional<String> judicialTitle(Profile profile) {
        // A JRD title can be a judicial style such as "His Honour Judge", or a personal title such as "Mr".
        if (StringUtils.hasText(profile.title()) && JUDICIAL_STYLE.matcher(profile.title()).find()) {
            return Optional.of(profile.title().strip());
        }
        if (profile.appointments() == null) {
            return Optional.empty();
        }
        LocalDate today = LocalDate.now(ukClock);
        var current = profile.appointments().stream()
            .filter(appointment -> StringUtils.hasText(appointment.appointment()))
            .filter(appointment -> appointment.startDate() == null || !appointment.startDate().isAfter(today))
            .filter(appointment -> appointment.endDate() == null || !appointment.endDate().isBefore(today))
            .toList();
        var principal = current.stream()
            .filter(appointment -> Boolean.parseBoolean(appointment.isPrincipalAppointment()))
            .toList();
        var titles = (principal.isEmpty() ? current : principal).stream()
            .map(Appointment::appointment)
            .map(String::strip)
            .distinct()
            .limit(2)
            .toList();
        return titles.size() == 1 ? Optional.of(titles.getFirst()) : Optional.empty();
    }

    private static Optional<String> judgeName(Profile profile) {
        if (StringUtils.hasText(profile.knownAs()) && StringUtils.hasText(profile.surname())) {
            return Optional.of(profile.knownAs().strip() + " " + profile.surname().strip());
        }
        // JRD's full name can start with the personal title, for example "Mr".
        String prefix = StringUtils.hasText(profile.title()) ? profile.title().strip() + " " : "";
        return Stream.ofNullable(profile.fullName())
            .map(String::strip)
            .map(name -> name.regionMatches(true, 0, prefix, 0, prefix.length())
                ? name.substring(prefix.length()) : name)
            .filter(StringUtils::hasText)
            .findFirst();
    }
}
