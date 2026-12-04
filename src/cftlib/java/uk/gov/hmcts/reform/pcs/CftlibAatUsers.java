package uk.gov.hmcts.reform.pcs;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.GroupAccessType;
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
 * <p>Role assignments are made against the id AAT's IDAM gives an account, which is found by signing the account in
 * with the shared test user password and the pcs-api client, both read from the pcs key vault.</p>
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
    private final String userPassword;

    CftlibAatUsers(OrganisationDetailsService organisationDetailsService,
                   @Value("${idam.api.url}") String idamUrl,
                   @Value("${IDAM_CLIENT_ID:pcs-api}") String clientId,
                   @Value("${IDAM_CLIENT_SECRET}") String clientSecret,
                   @Value("${IDAM_PCS_USER_PASSWORD:}") String userPassword) {
        this.organisationDetailsService = organisationDetailsService;
        this.idamUrl = idamUrl;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.userPassword = userPassword;
    }

    void seed(CFTLib lib) throws IOException, InterruptedException {
        if (userPassword.isBlank()) {
            throw new IllegalStateException("IDAM_PCS_USER_PASSWORD is not set, so the AAT test users cannot be found. "
                + "It comes from the idam-pcs-user-password secret of the pcs key vault.");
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
            lib.createProfile(email, "CIVIL", "PCS", State.CASE_ISSUED.name());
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
    private List<Map<String, Object>> professionalRoleAssignments(String email, String id) {
        OrganisationDetailsResponse organisation = organisationDetailsService.getOrganisationDetails(id);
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
     * The id AAT's IDAM gives the account, or null where IDAM refuses it, which retrying does not change. A server
     * error or a throttle is retried, then fails the boot.
     */
    private String idOf(String email) throws IOException, InterruptedException {
        for (int attempt = 1; ; attempt++) {
            var response = signInAndGetUserInfo(email);
            if (response.statusCode() == 200) {
                var id = objectMapper.readTree(response.body()).path("uid").asText(null);
                if (id != null) {
                    return id;
                }
                LOG.warn("IDAM's userinfo for {} has no uid, so it is skipped", email);
                return null;
            }
            boolean retryable = response.statusCode() >= 500 || response.statusCode() == 429;
            if (!retryable) {
                LOG.warn("IDAM would not sign {} in ({}), so it is skipped", email, response.statusCode());
                return null;
            }
            if (attempt == ATTEMPTS) {
                throw new IllegalStateException("IDAM answered " + response.statusCode() + " for " + email);
            }
            Thread.sleep(Duration.ofSeconds(2L * attempt).toMillis());
        }
    }

    private HttpResponse<String> signInAndGetUserInfo(String email) throws IOException, InterruptedException {
        var form = Map.of(
            "grant_type", "password",
            "username", email,
            "password", userPassword,
            "client_id", clientId,
            "client_secret", clientSecret,
            "scope", "openid profile roles"
        );
        var body = form.entrySet().stream()
            .map(e -> e.getKey() + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
            .collect(Collectors.joining("&"));
        var token = http.send(HttpRequest.newBuilder(URI.create(idamUrl + "/o/token"))
                                  .header("Content-Type", "application/x-www-form-urlencoded")
                                  .timeout(REQUEST_TIMEOUT)
                                  .POST(HttpRequest.BodyPublishers.ofString(body))
                                  .build(),
                              HttpResponse.BodyHandlers.ofString());
        if (token.statusCode() != 200) {
            return token;
        }
        var accessToken = objectMapper.readTree(token.body()).path("access_token").asText();
        return http.send(HttpRequest.newBuilder(URI.create(idamUrl + "/o/userinfo"))
                             .header("Authorization", "Bearer " + accessToken)
                             .timeout(REQUEST_TIMEOUT)
                             .GET()
                             .build(),
                         HttpResponse.BodyHandlers.ofString());
    }
}
