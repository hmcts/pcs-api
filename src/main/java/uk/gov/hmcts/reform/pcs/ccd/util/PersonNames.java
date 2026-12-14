package uk.gov.hmcts.reform.pcs.ccd.util;

import org.apache.commons.lang3.StringUtils;

import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class PersonNames {

    private PersonNames() {
    }

    public static String joinName(String firstName, String lastName) {
        return Stream.of(firstName, lastName)
            .map(StringUtils::trimToNull)
            .filter(Objects::nonNull)
            .collect(Collectors.joining(" "));
    }

}
