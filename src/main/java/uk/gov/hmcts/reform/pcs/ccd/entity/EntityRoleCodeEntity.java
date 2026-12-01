package uk.gov.hmcts.reform.pcs.ccd.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;

import java.time.LocalDateTime;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SourceType;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

/**
 * Read-only reference data for a party's role on the case, referenced by party.entity_role_code_key.
 */
@Entity
@Immutable
@Table(name = "entity_role_code")
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EntityRoleCodeEntity {

    @Id
    @Column(name = "key")
    private String key;

    @Column(name = "value_en")
    private String valueEn;

    @Column(name = "value_cy")
    private String valueCy;

    @Column(name = "lov_order")
    private Integer lovOrder;

    @Column(name = "parent_category")
    private String parentCategory;

    @Column(name = "parent_key")
    private String parentKey;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "active", nullable = false)
    private VerticalYesNo active;

    @CreationTimestamp(source = SourceType.DB)
    @Column(name = "created_date", nullable = false, updatable = false)
    private LocalDateTime createdDate;

    @UpdateTimestamp
    @Column(name = "last_modified_date")
    private LocalDateTime lastModifiedDate;
}
