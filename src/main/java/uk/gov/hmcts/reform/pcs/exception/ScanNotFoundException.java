package uk.gov.hmcts.reform.pcs.exception;

import java.util.UUID;

public class ScanNotFoundException extends RuntimeException {

    public ScanNotFoundException(UUID scanId) {
        super("No paper scan found with id " + scanId);
    }
}
