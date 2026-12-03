package uk.gov.hmcts.reform.pcs.ccd.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ClaimOutcome;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.GenAppDecision;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderCosts;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderSeal;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderState;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;

import java.util.HashMap;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static jakarta.persistence.CascadeType.ALL;
import static jakarta.persistence.FetchType.LAZY;

/**
 * An order on a case. Its content is on its steps ({@link OrderStepEntity}), the latest of which is the
 * order as it stands; that step's id is the order's version, so there is no {@code @Version} here.
 */
@Entity
@Table(name = "orders")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = LAZY)
    @JoinColumn(name = "case_id", nullable = false)
    private PcsCaseEntity pcsCase;

    @Column(nullable = false, updatable = false)
    private String authorIdamUserId;

    /**
     * The hearing the judge made the order at, if they made it at one. The judge can change it while the order is
     * theirs to change, as a draft or returned to them; while it is with court staff, and once issued, it keeps it.
     */
    @ManyToOne(fetch = LAZY)
    @JoinColumn(name = "hearing_id")
    private HearingEntity hearing;

    /** The parties court staff served the order on without notice; none means it is served on all parties. */
    @ManyToMany
    @JoinTable(name = "order_served_party", joinColumns = @JoinColumn(name = "order_id"),
        inverseJoinColumns = @JoinColumn(name = "party_id"))
    @Builder.Default
    @Setter(AccessLevel.NONE)
    private Set<PartyEntity> servedParties = new HashSet<>();

    /** Which applications the order disposed of or listed, by application id, recorded when it is issued. */
    @ElementCollection
    @CollectionTable(name = "order_gen_app", joinColumns = @JoinColumn(name = "order_id"))
    @MapKeyColumn(name = "gen_app_id")
    @Column(name = "decision")
    @Enumerated(EnumType.STRING)
    @Builder.Default
    @Setter(AccessLevel.NONE)
    private Map<UUID, GenAppDecision> genAppDecisions = new HashMap<>();

    /** What the order decided about each claim it makes an order on, by claim id, recorded when it is issued. */
    @ElementCollection
    @CollectionTable(name = "order_claim", joinColumns = @JoinColumn(name = "order_id"))
    @MapKeyColumn(name = "claim_id")
    @Builder.Default
    @Setter(AccessLevel.NONE)
    private Map<UUID, ClaimOutcome> claimOutcomes = new HashMap<>();

    /** The counterclaims the order finally resolves, by id, recorded when court staff issue it. */
    @ElementCollection
    @CollectionTable(name = "order_counter_claim", joinColumns = @JoinColumn(name = "order_id"))
    @Column(name = "counter_claim_id")
    @Builder.Default
    @Setter(AccessLevel.NONE)
    private Set<UUID> resolvedCounterClaims = new HashSet<>();

    /** The enforcement applications the order finally resolves, by id, recorded when court staff issue it. */
    @ElementCollection
    @CollectionTable(name = "order_enf_application", joinColumns = @JoinColumn(name = "order_id"))
    @Column(name = "enf_app_id")
    @Builder.Default
    @Setter(AccessLevel.NONE)
    private Set<UUID> resolvedEnforcements = new HashSet<>();

    /** The sums the order says one side pays the other, recorded when it is issued. */
    @OneToMany(mappedBy = "order", cascade = ALL)
    @Builder.Default
    @Setter(AccessLevel.NONE)
    private List<MoneyJudgmentEntity> moneyJudgments = new ArrayList<>();

    /** The day the order was made, which its document bears, recorded when it is issued. */
    private LocalDate madeOn;

    /** Whether the order permits a warrant or writ of restitution, recorded when it is issued. */
    private Boolean restitutionPermitted;

    /**
     * Whether court staff recorded that the order finally resolves any part of the case, naming at least one. Orders
     * issued before they answered have none.
     */
    private Boolean finalOrder;

    /** Court staff's answer on transfer of enforcement to the High Court for a free-form outright order. */
    private Boolean enforcementTransferred;

    /** What the order says about costs, recorded when it is issued; none if it says nothing. */
    @Enumerated(EnumType.STRING)
    private OrderCosts costs;

    /** The judge's name as IDAM had it when they started the order, for the order's document. */
    @Column(updatable = false)
    private String authorName;

    // The latest step's state, kept here for lookups and audit; only OrderSteps.append moves it.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Setter(AccessLevel.NONE)
    private OrderState state;

    @Enumerated(EnumType.STRING)
    private OrderSeal seal;

    @OneToOne(fetch = LAZY)
    @JoinColumn(name = "document_id")
    private DocumentEntity document;

    public void moveTo(OrderState state) {
        this.state = state;
    }
}
