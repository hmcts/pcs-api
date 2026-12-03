package uk.gov.hmcts.reform.pcs.functional.testutils;

import net.serenitybdd.rest.SerenityRest;
import uk.gov.hmcts.reform.pcs.functional.config.TestConstants;

import java.util.List;
import java.util.Map;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static uk.gov.hmcts.reform.pcs.functional.testutils.EnvUtils.getEnv;
import static uk.gov.hmcts.reform.pcs.functional.testutils.PcsIdamTokenClient.UserType.systemUser;
import static uk.gov.hmcts.reform.pcs.functional.testutils.PcsIdamTokenClient.getIdamToken;

public class CitizenUserGenerator {

    private static final String GENERIC_PASSWORD = TestConstants.GENERIC_PASSWORD;

    public static String createCitizenUser() {

        String email = "pcs-citizen-" + System.currentTimeMillis() + "@test.com";

        if (TestConstants.SIMULATOR_AUTH) {
            createSimulatorUser(email);
        } else {
            createIdamUser(email);
        }

        return email;
    }

    private static void createSimulatorUser(String email) {
        Map<String, Object> user = Map.of(
            "email", email,
            "forename", "PCS",
            "surname", "Citizen",
            "password", GENERIC_PASSWORD,
            "roles", List.of(Map.of("code", "citizen"))
        );

        var response = SerenityRest
            .given()
            .relaxedHTTPSValidation()
            .baseUri(getEnv("IDAM_API_URL"))
            .contentType(APPLICATION_JSON_VALUE)
            .body(user)
            .post("/testing-support/accounts");

        if (response.getStatusCode() != 200) {
            throw new RuntimeException(String.format(
                "Failed to create simulator citizen user '%s'. Status code: %d.%nResponse: %s",
                email,
                response.getStatusCode(),
                response.prettyPrint()
            ));
        }
    }

    private static void createIdamUser(String email) {
        Map<String, Object> user = Map.of(
            "email", email,
            "forename", "PCS",
            "surname", "Citizen",
            "roleNames", new String[]{"citizen"}
        );

        Map<String, Object> requestBody = Map.of(
            "password", GENERIC_PASSWORD,
            "user", user
        );

        String systemUserToken = getIdamToken(systemUser);
        var response = SerenityRest
            .given()
            .baseUri(getEnv("IDAM_TESTING_SUPPORT_URL"))
            .header("Authorization", "Bearer " + systemUserToken)
            .contentType(APPLICATION_JSON_VALUE)
            .body(requestBody)
            .post("/test/idam/users");

        if (response.getStatusCode() != 201) {
            throw new RuntimeException(String.format(
                "Failed to generate Citizen User '%s'. Status code: %d.%nResponse: %s",
                email,
                response.getStatusCode(),
                response.prettyPrint()
            ));
        }
    }
}
