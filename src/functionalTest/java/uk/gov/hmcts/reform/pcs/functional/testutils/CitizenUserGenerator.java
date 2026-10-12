package uk.gov.hmcts.reform.pcs.functional.testutils;

import net.serenitybdd.rest.SerenityRest;
import uk.gov.hmcts.reform.pcs.functional.config.TestConstants;

import java.util.Map;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static uk.gov.hmcts.reform.pcs.functional.testutils.EnvUtils.getEnv;
import static uk.gov.hmcts.reform.pcs.functional.testutils.PcsIdamTokenClient.UserType.systemUser;
import static uk.gov.hmcts.reform.pcs.functional.testutils.PcsIdamTokenClient.getIdamToken;

public class CitizenUserGenerator {

    private static final String BASE_URL = getEnv("IDAM_TESTING_SUPPORT_URL");
    private static final String GENERIC_PASSWORD = TestConstants.GENERIC_PASSWORD;

    public static String createCitizenUser() {
        String email = "pcs-citizen-" + System.currentTimeMillis() + "@test.com";
        return createCitizenUser(email, "PCS", "Citizen");
    }

    public static String createCitizenUser(String email, String forename, String surname) {
        Map<String, Object> user = Map.of(
            "email", email,
            "forename", forename,
            "surname", surname,
            "roleNames", new String[]{"citizen"}
        );

        Map<String, Object> requestBody = Map.of(
            "password", GENERIC_PASSWORD,
            "user", user
        );

        String systemUserToken = getIdamToken(systemUser);
        var response = SerenityRest
            .given()
            .baseUri(BASE_URL)
            .header("Authorization", "Bearer " + systemUserToken)
            .contentType(APPLICATION_JSON_VALUE)
            .body(requestBody)
            .post("/test/idam/users");

        if (response.getStatusCode() != 201 && response.getStatusCode() != 409) {
            throw new RuntimeException(String.format(
                "Failed to generate Citizen User '%s'. Status code: %d.%nResponse: %s",
                email,
                response.getStatusCode(),
                response.prettyPrint()
            ));
        }

        return email;
    }
}
