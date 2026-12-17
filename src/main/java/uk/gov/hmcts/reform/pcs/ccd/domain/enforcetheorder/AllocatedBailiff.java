package uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder;

public record AllocatedBailiff(String idamId, String firstName, String lastName, String email) {

    public String fullName() {
        return firstName + " " + lastName;
    }
}
