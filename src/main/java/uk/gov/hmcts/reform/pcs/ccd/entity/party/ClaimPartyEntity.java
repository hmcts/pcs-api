package uk.gov.hmcts.reform.pcs.ccd.entity.party;

import com.fasterxml.jackson.annotation.JsonBackReference;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UpdateTimestamp;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;

import java.time.LocalDateTime;

@Entity
@Builder
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "claim_party")
public class ClaimPartyEntity {

    @EmbeddedId
    @Builder.Default
    private ClaimPartyId id = new ClaimPartyId();

    private Integer rank;

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("claimId")
    @JsonBackReference
    private ClaimEntity claim;

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("partyId")
    @JsonBackReference
    private PartyEntity party;

    @Enumerated(EnumType.STRING)
    private PartyRole role;

    private String claimantTypeKey;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "acting_for_party_id")
    private PartyEntity actingForParty;

    @UpdateTimestamp
    private LocalDateTime lastModified;

    /**
     * The party's role on this claim, read from the party's MRD entity role code key
     * ({@code party.entity_role_code_key}). Falls back to the legacy {@code claim_party.role} column when there is
     * no key: older cases not yet backfilled, and roles that have no MRD key (underlessee or mortgagee).
     */
    public PartyRole getRole() {
        String entityRoleCodeKey = party != null ? party.getEntityRoleCodeKey() : null;
        return PartyRole.fromMrdKey(entityRoleCodeKey).orElse(role);
    }

}
