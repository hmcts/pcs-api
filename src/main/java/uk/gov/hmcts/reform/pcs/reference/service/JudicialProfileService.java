package uk.gov.hmcts.reform.pcs.reference.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.pcs.reference.api.RdJudicialApi;
import uk.gov.hmcts.reform.pcs.reference.api.RdJudicialApi.Profile;
import uk.gov.hmcts.reform.pcs.reference.api.RdJudicialApi.ProfileRequest;
import uk.gov.hmcts.reform.pcs.security.IdamTokenProvider;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

@Service
@Slf4j
public class JudicialProfileService {

    private final RdJudicialApi judicialApi;
    private final AuthTokenGenerator serviceTokenGenerator;
    private final IdamTokenProvider systemUserTokenProvider;
    private final Cache<String, Optional<Profile>> profiles = Caffeine.newBuilder()
        .maximumSize(10_000)
        .expireAfterWrite(Duration.ofMinutes(15))
        .build();

    public JudicialProfileService(RdJudicialApi judicialApi, AuthTokenGenerator serviceTokenGenerator,
                                  @Qualifier("systemUpdateUserTokenProvider")
                                  IdamTokenProvider systemUserTokenProvider) {
        this.judicialApi = judicialApi;
        this.serviceTokenGenerator = serviceTokenGenerator;
        this.systemUserTokenProvider = systemUserTokenProvider;
    }

    public Optional<Profile> findByIdamId(String idamId) {
        if (idamId == null || idamId.isBlank()) {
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
            .findFirst();
    }
}
