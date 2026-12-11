package uk.gov.hmcts.reform.pcs.ccd.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.LetterStatus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static jakarta.persistence.FetchType.LAZY;

/**
 * A letter Send Letter accepted, and where it has got to. Who it went to and what it carried are on the
 * {@code PACK_SENT} activity that created it.
 */
@Entity
@Table(name = "letter")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LetterEntity {

    @Id
    @Column(name = "letter_id")
    private UUID letterId;

    @OneToOne(fetch = LAZY, optional = false)
    @JoinColumn(name = "claim_activity_log_id", nullable = false, unique = true)
    private ClaimActivityLogEntity claimActivity;

    @Column(name = "recipient_name")
    private String recipientName;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "recipient_address")
    private List<String> recipientAddress;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private LetterStatus status;

    @Column(name = "sent_to_print_at")
    private LocalDateTime sentToPrintAt;

    @Column(name = "printed_at")
    private LocalDateTime printedAt;

    @Column(name = "last_checked_at")
    private LocalDateTime lastCheckedAt;

    /** The document holding what the letter carried after its coversheet and access code letters, when kept. */
    @Column(name = "contents_document_id")
    private UUID contentsDocumentId;

    /** SHA-256 of the whole letter as posted. */
    @Column(name = "letter_sha256")
    private String letterSha256;

    @Column(name = "contents_sha256")
    private String contentsSha256;
}
