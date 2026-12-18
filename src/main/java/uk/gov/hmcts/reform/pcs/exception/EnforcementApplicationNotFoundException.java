package uk.gov.hmcts.reform.pcs.exception;

import java.util.UUID;

public class EnforcementApplicationNotFoundException extends RuntimeException {

    public EnforcementApplicationNotFoundException(String message) {
        super(message);
    }

    public EnforcementApplicationNotFoundException(UUID enforcementApplicationId) {
        super("No enforcement application found with ID " + enforcementApplicationId);
    }

}
