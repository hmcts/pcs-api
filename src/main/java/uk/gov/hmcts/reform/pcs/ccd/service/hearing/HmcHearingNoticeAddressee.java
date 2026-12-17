package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import uk.gov.hmcts.ccd.sdk.type.AddressUK;

public record HmcHearingNoticeAddressee(String name, String litigationFriendName, AddressUK address,
                                        String salutationName, String reference) {

}
