package uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Audit detail for a {@code DOCUMENTS_CREATED} SUCCESS row recording a new hearing notice issued for a hearing
 * listed through HMC (HDPI-9890 AC05). The row's party is the recipient notified; this says which hearing and
 * listing the notice was for, which document was issued, when it was generated and how it was delivered. List Assist
 * can relist a hearing without a new request version, so the time HMC received the listing says which listing of the
 * request version it was.
 */
public record HearingNoticeIssuedDetails(String hmcHearingId,
                                         Integer requestVersion,
                                         LocalDateTime receivedDateTime,
                                         Integer noticeNumber,
                                         UUID documentId,
                                         String documentName,
                                         Instant generatedAt,
                                         DeliveryMethod deliveryMethod) implements ActivityDetails {

    public enum DeliveryMethod {
        CASE_FILE_VIEW
    }
}
