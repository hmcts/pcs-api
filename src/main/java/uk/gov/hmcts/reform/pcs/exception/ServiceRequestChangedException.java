package uk.gov.hmcts.reform.pcs.exception;

/**
 * The fee payment row no longer points at the service request the caller is trying to pay.
 * The pay call is refused so the caller can reload the outstanding payment and use the new reference.
 */
public class ServiceRequestChangedException extends RuntimeException {

    public ServiceRequestChangedException(String serviceRequestReference) {
        super("Service request " + serviceRequestReference + " has changed");
    }
}
