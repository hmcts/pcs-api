package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import org.apache.commons.lang3.StringUtils;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;

import java.util.List;
import java.util.stream.Stream;

/** What makes an address one a letter can be posted to, and the lines it is printed with. */
public final class PostalAddresses {

    private PostalAddresses() {
    }

    public static boolean isPostable(AddressUK address) {
        return address != null && StringUtils.isNotBlank(address.getAddressLine1());
    }

    public static List<String> lines(AddressUK address) {
        return Stream.of(address.getAddressLine1(), address.getAddressLine2(), address.getAddressLine3(),
                address.getPostTown(), address.getPostCode())
            .filter(StringUtils::isNotBlank)
            .toList();
    }
}
