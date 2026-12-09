package uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog;

import java.time.Instant;
import java.util.UUID;

/**
 * Audit detail for a {@code DOCUMENTS_CREATED} SUCCESS row recording a new hearing notice issued for a hearing
 * listed through HMC (HDPI-9890 AC05). The row's party is the recipient notified; this says which hearing and
 * listing the notice was for, which document was issued, when it was generated and how it was delivered.
 */
public record HearingNoticeIssuedDetails(String hmcHearingId,
                                         Integer requestVersion,
                                         Integer noticeNumber,
                                         UUID documentId,
                                         String documentName,
                                         Instant generatedAt,
                                         DeliveryMethod deliveryMethod) implements ActivityDetails {

    public enum DeliveryMethod {
        CASE_FILE_VIEW
    }
}
