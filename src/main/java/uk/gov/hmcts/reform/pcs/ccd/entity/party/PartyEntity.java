package uk.gov.hmcts.reform.pcs.ccd.entity.party;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.CasePartyFlagEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimActivityLogEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PartyAccessCodeEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingNoticePartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.ClaimPartyOrganisationEntity;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.List;
import java.util.ArrayList;

import static jakarta.persistence.CascadeType.ALL;
import static jakarta.persistence.FetchType.LAZY;

/**
 * JPA Entity representing a party involved in a case.
 */
@Entity
@Builder
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "party")
public class PartyEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Version
    private Integer version;

    @ManyToOne(fetch = LAZY)
    @JoinColumn(name = "case_id")
    @JsonBackReference
    private PcsCaseEntity pcsCase;

    @OneToMany(fetch = LAZY, mappedBy = "party")
    @Builder.Default
    @JsonManagedReference
    private Set<ClaimPartyEntity> claimParties = new HashSet<>();

    @OneToMany(mappedBy = "party", fetch = LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private Set<PartyAccessCodeEntity> accessCodes = new HashSet<>();

    @OneToMany(mappedBy = "party", fetch = LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private Set<ClaimActivityLogEntity> claimActivityLogs = new HashSet<>();

    private String idamId;

    private String firstName;

    private String lastName;

    private String orgName;

    private String entityRoleCodeKey;

    private String organisationId;
    private String organisationProfileId;

    /** The claimant the case was created for, marked at creation as there is no claim role to read yet. */
    private boolean claimCreator;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo nameKnown;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private YesOrNo nameOverridden;

    @OneToOne(cascade = ALL, orphanRemoval = true)
    private AddressEntity address;

    /**
     * A client claimant's registered address, kept apart from {@link #address}, which stays the address for service.
     */
    @OneToOne(cascade = ALL, orphanRemoval = true)
    @JoinColumn(name = "registered_address_id")
    private AddressEntity registeredAddress;

    @OneToOne(cascade = ALL)
    private ContactPreferencesEntity contactPreferences;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo addressKnown;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo addressSameAsProperty;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo phoneNumberProvided;

    private String phoneNumber;

    private String textMessageNumber;

    private String emailAddress;

    private String pcqId;

    private boolean removed;

    @Column(name = "dob")
    private LocalDate dateOfBirth;

    @OneToMany(fetch = LAZY, mappedBy = "party")
    @Builder.Default
    @JsonManagedReference
    @Fetch(FetchMode.SUBSELECT)
    private List<ClaimPartyOrganisationEntity> claimPartyOrganisationList = new ArrayList<>();

    @OneToMany(mappedBy = "party",
        cascade = ALL,
        orphanRemoval = true)
    @Builder.Default
    @Fetch(FetchMode.SUBSELECT)
    private List<CasePartyFlagEntity> defendantFlags = new ArrayList<>();

    @OneToMany(fetch = LAZY, mappedBy = "party")
    @Builder.Default
    @JsonManagedReference
    private List<HearingNoticePartyEntity> hearingNoticeParties = new ArrayList<>();

}
