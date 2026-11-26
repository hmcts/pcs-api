package uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;

/**
 * Domain model for the "people who will be evicted" page.
 * Contains the selection for whether to evict everyone or specific people.
 *
 * @deprecated This model is retained only for backwards compatibility.
 */
@Builder
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@NoArgsConstructor
@AllArgsConstructor
@JsonNaming(PropertyNamingStrategies.UpperCamelCaseStrategy.class)
@SuppressWarnings({"java:S1133", "java:S6355"})
@Deprecated
public class PeopleToEvict {

    public static final String EVICT_EVERYONE_LABEL = "Do you want to evict everyone at the property?";

    @CCD(
        label = EVICT_EVERYONE_LABEL,
        hint = "This includes all of the defendants and anyone else living at the property"
    )
    private VerticalYesNo evictEveryone;

}

