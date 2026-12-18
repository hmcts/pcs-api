package uk.gov.hmcts.reform.pcs.ccd.entity;

import com.fasterxml.jackson.annotation.JsonBackReference;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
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
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Builder
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "claim_ground")
public class ClaimGroundEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "claim_id")
    @JsonBackReference
    private ClaimEntity claim;

    @Enumerated(value = EnumType.STRING)
    private ClaimGroundCategory category;

    private String code;

    private String reason;

    private String description;

    private Boolean isRentArrears;

    private String groundsTypeKey;

    // Sub-grounds live in the claim_ground_subtype join table (one ground can have several, e.g. secure
    // ground 1 is both rent arrears and breach). The old single grounds_subtype_key column is unused.
    @ElementCollection
    @CollectionTable(name = "claim_ground_subtype", joinColumns = @JoinColumn(name = "claim_ground_id"))
    @Column(name = "grounds_subtype_key")
    @Builder.Default
    private Set<String> groundsSubtypeKeys = new HashSet<>();

    @UpdateTimestamp
    private LocalDateTime lastModified;

}



