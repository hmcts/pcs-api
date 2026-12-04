package uk.gov.hmcts.reform.pcs;

import java.util.Arrays;
import java.util.Locale;

/**
 * What cftlib was started with, as the environment of its JVM reports it.
 */
final class CftlibFeatures {

    private CftlibFeatures() {
    }

    /**
     * Whether the run uses AAT's IDAM and S2S, rather than the simulators. Cftlib creates no users then.
     */
    static boolean aatAuth() {
        return "aat".equalsIgnoreCase(System.getenv("RSE_LIB_AUTH_MODE"));
    }

    /**
     * Whether the feature, or a feature that brings it in, was switched on for this run.
     */
    static boolean enabled(String feature) {
        var features = System.getenv("RSE_LIB_FEATURES");
        return features != null && Arrays.stream(features.split(","))
            .map(name -> name.trim().toLowerCase(Locale.ROOT))
            .anyMatch(feature::equals);
    }
}
