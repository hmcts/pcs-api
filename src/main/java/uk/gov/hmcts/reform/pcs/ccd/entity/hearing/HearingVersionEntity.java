package uk.gov.hmcts.reform.pcs.ccd.entity.hearing;

import com.fasterxml.jackson.annotation.JsonBackReference;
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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingNoticeWording;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingType;
import uk.gov.hmcts.reform.pcs.ccd.entity.UserNameEntity;

import java.time.Instant;
import java.time.LocalDateTime;

import static jakarta.persistence.FetchType.LAZY;

/** A hearing's details as they stood after it was added or edited, with who recorded them, when and why. */
@Entity
@Builder
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "hearing_version")
public class HearingVersionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = LAZY)
    @JoinColumn(name = "hearing_id")
    @JsonBackReference
    private HearingEntity hearing;

    @ManyToOne(fetch = LAZY)
    @JoinColumn(name = "user_id")
    private UserNameEntity user;

    private Instant recordedAt;

    @ManyToOne(fetch = LAZY)
    @JoinColumn(name = "change_reason_key")
    private ChangeReasonEntity changeReason;

    @Enumerated(EnumType.STRING)
    private HearingType type;

    private String otherHearingType;

    @Enumerated(EnumType.STRING)
    private HearingNoticeWording noticeWording;

    private LocalDateTime hearingDate;

    private Integer durationDays;

    private Integer durationHours;

    private Integer durationMinutes;

    private String notes;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo issueNotice;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo isWithoutNotice;

    private String additionalInformation;

    /** The hearing's details as they stand now. */
    public static HearingVersionEntity of(HearingEntity hearing) {
        return HearingVersionEntity.builder()
            .type(hearing.getType())
            .otherHearingType(hearing.getOtherHearingType())
            .noticeWording(hearing.getNoticeWording())
            .hearingDate(hearing.getHearingDate())
            .durationDays(hearing.getDurationDays())
            .durationHours(hearing.getDurationHours())
            .durationMinutes(hearing.getDurationMinutes())
            .notes(hearing.getNotes())
            .issueNotice(hearing.getIssueNotice())
            .isWithoutNotice(hearing.getIsWithoutNotice())
            .additionalInformation(hearing.getAdditionalInformation())
            .build();
    }
}
