package uk.gov.hmcts.reform.pcs.reference.service;

import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.pcs.exception.StaffLookupException;
import uk.gov.hmcts.reform.pcs.reference.api.RdCaseworkerApi;
import uk.gov.hmcts.reform.pcs.reference.api.RdCaseworkerApi.Profile;
import uk.gov.hmcts.reform.pcs.reference.api.RdCaseworkerApi.ProfileRequest;
import uk.gov.hmcts.reform.pcs.security.IdamTokenProvider;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Service
@Slf4j
public class StaffProfileService {

    private final RdCaseworkerApi caseworkerApi;
    private final AuthTokenGenerator serviceTokenGenerator;
    private final IdamTokenProvider systemUserTokenProvider;
    private final String serviceCode;

    public StaffProfileService(RdCaseworkerApi caseworkerApi, AuthTokenGenerator serviceTokenGenerator,
                               @Qualifier("systemUpdateUserTokenProvider") IdamTokenProvider systemUserTokenProvider,
                               @Value("${hmc.serviceId}") String serviceCode) {
        this.caseworkerApi = caseworkerApi;
        this.serviceTokenGenerator = serviceTokenGenerator;
        this.systemUserTokenProvider = systemUserTokenProvider;
        this.serviceCode = serviceCode;
    }

    public Optional<Profile> findByIdamId(String idamId) {
        if (idamId == null || idamId.isBlank()) {
            return Optional.empty();
        }
        List<Profile> profiles;
        try {
            profiles = caseworkerApi.getProfiles(new ProfileRequest(List.of(idamId)),
                serviceTokenGenerator.generate(), systemUserTokenProvider.getAuthToken());
        } catch (FeignException.NotFound ex) {
            return Optional.empty();
        } catch (RuntimeException ex) {
            // Neither the RD response body nor authentication errors are safe to expose to a caseworker or logs.
            log.warn("Unable to look up staff Reference Data: {}", ex.getClass().getSimpleName());
            throw new StaffLookupException("Unable to retrieve the selected bailiff's details");
        }
        if (profiles == null) {
            return Optional.empty();
        }
        var matches = profiles.stream()
            .filter(Objects::nonNull)
            .filter(profile -> idamId.equalsIgnoreCase(profile.id()))
            .filter(profile -> "false".equalsIgnoreCase(profile.suspended()))
            .filter(profile -> profile.workAreas() != null && profile.workAreas().stream()
                .filter(Objects::nonNull)
                .anyMatch(area -> serviceCode.equals(area.serviceCode())))
            .toList();
        return matches.size() == 1 ? Optional.of(matches.getFirst()) : Optional.empty();
    }
}
