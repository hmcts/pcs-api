package uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder;

/**
 * Display details resolved from Reference Data. Only the IDAM ID is persisted in the bailiff allocation.
 */
public record AllocatedBailiff(String idamId, String firstName, String lastName, String email) {

    public String fullName() {
        return firstName + " " + lastName;
    }
}
