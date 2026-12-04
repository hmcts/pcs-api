package uk.gov.hmcts.reform.pcs.ccd.entity.hearing;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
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

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static jakarta.persistence.FetchType.LAZY;

/**
 * What was asked for when a hearing was requested through HMC, one row per version of the request:
 * HMC raises the version each time the request is amended.
 */
@Entity
@Builder
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "hearing_requirements")
public class HearingRequirementsEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = LAZY, optional = false)
    @JoinColumn(name = "case_hearing_id", nullable = false)
    private HearingEntity hearing;

    @Column(nullable = false)
    private Integer versionNumber;

    @Column(nullable = false)
    private String hearingTypeKey;

    @Column(nullable = false)
    private String hearingPriorityKey;

    /** The hearing-level channels requested (in person, video, ...), by hearing_channel key. */
    @ElementCollection
    @CollectionTable(name = "hearing_channel_requirements",
        joinColumns = @JoinColumn(name = "hearing_requirements_id"))
    @Column(name = "hearing_channel_key")
    @Builder.Default
    private List<String> hearingChannelKeys = new ArrayList<>();
}
