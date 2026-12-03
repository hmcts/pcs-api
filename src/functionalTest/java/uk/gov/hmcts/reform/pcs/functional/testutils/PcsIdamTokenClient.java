package uk.gov.hmcts.reform.pcs.functional.testutils;

import io.restassured.RestAssured;
import io.restassured.response.Response;
import uk.gov.hmcts.reform.pcs.functional.config.TestConstants;

import java.util.EnumMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_FORM_URLENCODED_VALUE;
import static uk.gov.hmcts.reform.pcs.functional.config.AuthConfig.CLIENT_ID;
import static uk.gov.hmcts.reform.pcs.functional.config.AuthConfig.SCOPE;
import static uk.gov.hmcts.reform.pcs.functional.config.AuthConfig.GRANT_TYPE;
import static uk.gov.hmcts.reform.pcs.functional.config.AuthConfig.ENDPOINT;
import static uk.gov.hmcts.reform.pcs.functional.testutils.EnvUtils.getEnv;

public class PcsIdamTokenClient {

    private static final String BASE_URL = getEnv("IDAM_API_URL");
    private static final String IDAM_SYSTEM_USERNAME =
        TestConstants.SIMULATOR_AUTH ? "pcs-system-user@localhost" : getEnv("IDAM_SYSTEM_USERNAME");
    private static final String IDAM_SYSTEM_PASSWORD =
        TestConstants.SIMULATOR_AUTH ? "password" : getEnv("IDAM_SYSTEM_USER_PASSWORD");
    private static final String GENERIC_PASSWORD = TestConstants.GENERIC_PASSWORD;
    private static final String SOLICITOR_USERNAME = TestConstants.PCS_SOLICITOR_USER;
    private static final String CLIENT_SECRET =
        TestConstants.SIMULATOR_AUTH ? "simulator" : getEnv("PCS_API_IDAM_SECRET");

    private static final Map<UserType, String> IDAM_TOKENS = new EnumMap<>(UserType.class);

    public enum UserType {
        systemUser,
        citizenUser,
        solicitorUser
    }

    public static synchronized String getIdamToken(UserType user) {
        String token = IDAM_TOKENS.get(user);
        if (token == null) {
            token = generateToken(user);
            IDAM_TOKENS.put(user, token);
        }
        return token;
    }

    private static String generateToken(UserType user) {

        String username = switch (user) {
            case systemUser -> IDAM_SYSTEM_USERNAME;
            case citizenUser -> CitizenUserGenerator.createCitizenUser();
            case solicitorUser -> SOLICITOR_USERNAME;
        };

        String password = switch (user) {
            case systemUser -> IDAM_SYSTEM_PASSWORD;
            case citizenUser, solicitorUser -> GENERIC_PASSWORD;
        };

        Map<String, String> formData = Map.of(
            "username", username,
            "password", password,
            "client_id", CLIENT_ID,
            "client_secret", CLIENT_SECRET,
            "scope", SCOPE,
            "grant_type", GRANT_TYPE
        );

        Response response = RestAssured
            .given()
            .baseUri(BASE_URL)
            .contentType(APPLICATION_FORM_URLENCODED_VALUE)
            .formParams(formData)
            .post(ENDPOINT);

        if (response.statusCode() != 200) {
            throw new RuntimeException(String.format(
                "Failed to generate IDAM token for %s. Status code: %d%nResponse: %s",
                user,
                response.statusCode(),
                response.prettyPrint()
            ));
        }

        assertThat(response.getStatusCode()).isEqualTo(200);

        return response.jsonPath().getString("access_token");
    }
}
