package uk.gov.hmcts.reform.pcs;

import lombok.Builder;
import uk.gov.hmcts.rse.ccd.lib.api.IdamUser;

import java.util.List;

public class UserBuilder {

    @SuppressWarnings("unused")
    @Builder(builderMethodName = "idamUserBuilder")
    private static IdamUser builder(String quickLoginLabel,
                                    String forename,
                                    String surname,
                                    String email,
                                    List<String> roles) {

        return new IdamUser(quickLoginLabel, blankIfNull(forename), blankIfNull(surname), email, roles);
    }

    private static String blankIfNull(String value) {
        return value != null ? value : "";
    }

}
