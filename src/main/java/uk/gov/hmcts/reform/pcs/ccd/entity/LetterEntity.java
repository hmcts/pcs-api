package uk.gov.hmcts.reform.pcs.ccd.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.LetterStatus;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.LetterType;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static jakarta.persistence.FetchType.LAZY;

/**
 * A letter to one recipient, from PCS's first attempt to send it, and where it has got to. Each attempt is a
 * {@code PACK_SENT}/{@code PACK_FAILED} activity pointing at it; {@code sendLetterId} is empty until Send Letter
 * accepts one.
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
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "send_letter_id", unique = true)
    private UUID sendLetterId;

    @ManyToOne(fetch = LAZY, optional = false)
    @JoinColumn(name = "case_id", nullable = false)
    private PcsCaseEntity pcsCase;

    @ManyToOne(fetch = LAZY)
    @JoinColumn(name = "party_id")
    private PartyEntity party;

    @Enumerated(EnumType.STRING)
    @Column(name = "letter_type", nullable = false)
    private LetterType letterType;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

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
}
