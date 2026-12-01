package uk.gov.hmcts.reform.pcs.functional.config;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static uk.gov.hmcts.reform.pcs.functional.testutils.EnvUtils.getEnv;

public class TestConstants {
    /**
     * True when the target is a single-pod cftlib preview, whose IDAM and S2S are the in-pod simulators. They accept
     * any password and client secret, only know the users cftlib creates, and take new users from
     * {@code /testing-support/accounts}.
     */
    public static final boolean SIMULATOR_AUTH = "true".equals(System.getenv("CFTLIB_ENABLED"));
    public static final String PCS_API = "pcs_api";
    public static final String PCS_FRONTEND = "pcs_frontend";
    public static final String CIVIL_SERVICE = "civil_service";
    public static final String AUTHORIZATION = "Authorization";
    public static final String SERVICE_AUTHORIZATION = "ServiceAuthorization";
    // The S2S simulator reads the subject from any token it can decode and never checks expiry, so there it is given a
    // token it cannot decode, which the pod rejects with the same 401.
    public static final String EXPIRED_S2S_TOKEN = SIMULATOR_AUTH ? "not.a.token" : getEnv("S2S_EXPIRED_TOKEN");
    public static final String EXPIRED_IDAM_TOKEN = getEnv("IDAM_EXPIRED_USER_TOKEN");
    public static final String PCS_SOLICITOR_USER =
        SIMULATOR_AUTH ? "pcs-solicitor1@test.com" : "pcs-solicitor-automation@test.com";
    public static final String PCS_SOLICITOR_AUTOMATION_IDAM_UID = SIMULATOR_AUTH
        ? UUID.nameUUIDFromBytes(PCS_SOLICITOR_USER.getBytes(StandardCharsets.UTF_8)).toString()
        : getEnv("PCS_SOLICITOR_AUTOMATION_UID");
    public static final String GENERIC_PASSWORD = SIMULATOR_AUTH ? "password" : getEnv("IDAM_PCS_USER_PASSWORD");
}
