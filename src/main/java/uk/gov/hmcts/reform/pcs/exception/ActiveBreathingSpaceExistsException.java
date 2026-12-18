package uk.gov.hmcts.reform.pcs.exception;

public class ActiveBreathingSpaceExistsException extends RuntimeException {

    public ActiveBreathingSpaceExistsException(long caseReference) {
        super("An active breathing space already exists for case reference: " + caseReference);
    }

}
