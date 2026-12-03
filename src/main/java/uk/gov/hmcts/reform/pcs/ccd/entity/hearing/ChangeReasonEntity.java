package uk.gov.hmcts.reform.pcs.ccd.entity.hearing;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

/** A reason from the HMC change reasons list, which staff choose from when they amend a hearing. */
@Entity
@Immutable
@Builder
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "change_reasons")
public class ChangeReasonEntity {

    @Id
    private String key;

    private String valueEn;
}
