package uk.gov.hmcts.reform.pcs;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.GroupAccessType;
import uk.gov.hmcts.reform.pcs.ccd.CaseType;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.reference.dto.OrganisationDetailsResponse;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationDetailsService;
import uk.gov.hmcts.rse.ccd.lib.api.CFTLib;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Gives the AAT accounts that the functional and Playwright tests sign in as the role assignments that AAT's
 * organisational role mapping and professional refresh give them in AAT's own Access Management. The pod's
 * Access Management is cftlib's, which has neither, and with AAT auth cftlib creates no users.
 *
 * <p>Role assignments are made against the id AAT's IDAM gives an account, which is read from IDAM's testing-support
 * API by email, as the PCS system user. No test user is signed in, as their passwords differ and failed sign-ins on
 * accounts other teams share risk locking them.</p>
 */
@Component
class CftlibAatUsers {

    private static final Logger LOG = LoggerFactory.getLogger(CftlibAatUsers.class);

    private static final String ASSIGNMENTS_RESOURCE = "cftlib-aat-role-assignments.json";
    private static final int ATTEMPTS = 4;
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);

    private final OrganisationDetailsService organisationDetailsService;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient http = HttpClient.newHttpClient();
    private final String idamUrl;
    private final String clientId;
    private final String clientSecret;
    private final String testingSupportUrl;
    private final String systemUsername;
    private final String systemPassword;
    private String systemToken;

    CftlibAatUsers(OrganisationDetailsService organisationDetailsService,
                   @Value("${idam.api.url}") String idamUrl,
                   @Value("${IDAM_CLIENT_ID:pcs-api}") String clientId,
                   @Value("${IDAM_CLIENT_SECRET}") String clientSecret,
                   @Value("${IDAM_TESTING_SUPPORT_URL:}") String testingSupportUrl,
                   @Value("${idam.system-user.username}") String systemUsername,
                   @Value("${idam.system-user.password}") String systemPassword) {
        this.organisationDetailsService = organisationDetailsService;
        this.idamUrl = idamUrl;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.testingSupportUrl = testingSupportUrl;
        this.systemUsername = systemUsername;
        this.systemPassword = systemPassword;
    }

    void seed(CFTLib lib) throws IOException, InterruptedException {
        if (testingSupportUrl.isBlank()) {
            throw new IllegalStateException("IDAM_TESTING_SUPPORT_URL is not set, so the AAT test users "
                + "cannot be found. It comes from the idam-testing-support-url secret of the pcs key vault.");
        }

        JsonNode config;
        try (InputStream in = new ClassPathResource(ASSIGNMENTS_RESOURCE).getInputStream()) {
            config = objectMapper.readTree(in);
        }

        var entries = new ArrayList<Map<String, Object>>();
        var emails = new LinkedHashSet<String>();
        int skipped = 0;

        for (var user : config.get("users").properties()) {
            var id = idOf(user.getKey());
            if (id == null) {
                skipped++;
                continue;
            }
            emails.add(user.getKey());
            entries.add(entry(id, staffRoleAssignments(config.get("roleSets"), user.getValue())));
        }

        for (var email : config.get("professionalUsers")) {
            var id = idOf(email.asText());
            if (id == null) {
                skipped++;
                continue;
            }
            emails.add(email.asText());
            var roles = professionalRoleAssignments(email.asText(), id);
            if (!roles.isEmpty()) {
                entries.add(entry(id, roles));
            }
        }

        for (var email : emails) {
            lib.createProfile(email, "PCS", CaseType.getCaseType(), State.CASE_ISSUED.name());
        }
        lib.configureRoleAssignments(objectMapper.writeValueAsString(entries));
        LOG.info("Seeded role assignments for {} AAT users, skipped {} that IDAM would not sign in",
                 entries.size(), skipped);
    }

    private Map<String, Object> entry(String id, List<?> roleAssignments) {
        var entry = new LinkedHashMap<String, Object>();
        entry.put("id", id);
        entry.put("replaceOrganisationRoles", true);
        entry.put("roleAssignments", roleAssignments);
        return entry;
    }

    private List<JsonNode> staffRoleAssignments(JsonNode roleSets, JsonNode setNames) {
        var roleAssignments = new LinkedHashSet<JsonNode>();
        setNames.forEach(setName -> roleSets.get(setName.asText()).forEach(roleAssignments::add));
        return List.copyOf(roleAssignments);
    }

    /**
     * What professional refresh gives a member of the organisation: a group role for each party role the
     * organisation's profile has an access type for, named as the group access type names it.
     */
    private List<Map<String, Object>> professionalRoleAssignments(String email, String id)
        throws InterruptedException {
        OrganisationDetailsResponse organisation;
        try {
            organisation = retrying(
                "rd-professional for " + email, () -> organisationDetailsService.requireOrganisationDetails(id));
        } catch (IllegalStateException e) {
            LOG.warn("{}, so {} gets no organisation role", e.getMessage(), email);
            return List.of();
        }
        if (organisation == null) {
            LOG.warn("{} has no organisation in rd-professional, so gets no organisation role", email);
            return List.of();
        }

        var profileId = organisation.getOrgProfileId();
        var groupIds = new LinkedHashSet<String>();
        for (var partyRole : List.of(PartyRole.CLAIMANT, PartyRole.DEFENDANT)) {
            GroupAccessType.caseAccessGroupIdFor(profileId, partyRole, organisation.getOrganisationIdentifier())
                .ifPresent(groupIds::add);
        }

        return groupIds.stream()
            .map(groupId -> Map.<String, Object>of(
                "roleType", "ORGANISATION",
                "roleName", groupId.split(":")[3],
                "grantType", "STANDARD",
                "roleCategory", "PROFESSIONAL",
                "classification", "RESTRICTED",
                "readOnly", false,
                "attributes", Map.of("jurisdiction", "PCS", "caseType", "PCS", "caseAccessGroupId", groupId),
                "authorisations", Set.of()))
            .collect(Collectors.toList());
    }

    /**
     * The id AAT's IDAM gives the account, or null where IDAM does not know it, which retrying does not change.
     */
    private String idOf(String email) throws InterruptedException {
        var response = retrying("IDAM testing support for " + email, () -> lookUp(email));
        if (response.statusCode() == 401 || response.statusCode() == 403) {
            throw new IllegalStateException("IDAM testing support refused the system user (" + response.statusCode()
                                                + "), so no AAT user can be looked up");
        }
        if (response.statusCode() != 200) {
            LOG.warn("IDAM testing support has no user {} ({}), so it is skipped", email, response.statusCode());
            return null;
        }
        try {
            var body = objectMapper.readTree(response.body());
            var id = (body.isArray() ? body.path(0) : body).path("id").asText(null);
            if (id == null) {
                LOG.warn("IDAM testing support has no id for {}, so it is skipped", email);
            }
            return id;
        } catch (IOException e) {
            throw new IllegalStateException("IDAM testing support answered " + email + " with unreadable JSON", e);
        }
    }

    private HttpResponse<String> lookUp(String email) throws IOException, InterruptedException {
        var uri = URI.create(testingSupportUrl + "/test/idam/users?email="
                                 + URLEncoder.encode(email, StandardCharsets.UTF_8));
        return http.send(HttpRequest.newBuilder(uri)
                             .header("Authorization", "Bearer " + systemToken())
                             .timeout(REQUEST_TIMEOUT)
                             .GET()
                             .build(),
                         HttpResponse.BodyHandlers.ofString());
    }

    private String systemToken() throws IOException, InterruptedException {
        if (systemToken == null) {
            var form = Map.of(
                "grant_type", "password",
                "username", systemUsername,
                "password", systemPassword,
                "client_id", clientId,
                "client_secret", clientSecret,
                "scope", "openid profile roles"
            );
            var body = form.entrySet().stream()
                .map(e -> e.getKey() + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
            var response = http.send(HttpRequest.newBuilder(URI.create(idamUrl + "/o/token"))
                                         .header("Content-Type", "application/x-www-form-urlencoded")
                                         .timeout(REQUEST_TIMEOUT)
                                         .POST(HttpRequest.BodyPublishers.ofString(body))
                                         .build(),
                                     HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IllegalStateException("IDAM would not give the system user a token: "
                                                    + response.statusCode());
            }
            systemToken = objectMapper.readTree(response.body()).path("access_token").asText();
        }
        return systemToken;
    }

    private interface Call<T> {
        T run() throws IOException, InterruptedException;
    }

    /**
     * Runs the call, retrying with backoff on I/O failures (timeouts, refused connections) and, for an HTTP response,
     * on 5xx and 429. Other responses are returned for the caller to judge. A failure that outlasts the attempts fails
     * the boot.
     */
    private <T> T retrying(String what, Call<T> call) throws InterruptedException {
        for (int attempt = 1; ; attempt++) {
            String failure;
            try {
                var result = call.run();
                if (!(result instanceof HttpResponse<?> response) || !retryable(response.statusCode())) {
                    return result;
                }
                failure = "answered " + response.statusCode();
            } catch (IOException | RuntimeException e) {
                failure = "failed: " + e;
            }
            if (attempt == ATTEMPTS) {
                throw new IllegalStateException(what + " " + failure);
            }
            Thread.sleep(Duration.ofSeconds(2L * attempt).toMillis());
        }
    }

    private static boolean retryable(int status) {
        return status >= 500 || status == 429;
    }
}
