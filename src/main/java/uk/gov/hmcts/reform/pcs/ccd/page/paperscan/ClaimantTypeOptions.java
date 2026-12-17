package uk.gov.hmcts.reform.pcs.ccd.page.paperscan;

import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.Arrays;
import java.util.List;

/**
 * The claimant types a caseworker can choose from for a property in a country, as the online claim offers them. The
 * country is not known until the caseworker has checked the property, so every type is offered until then.
 */
public final class ClaimantTypeOptions {

    private ClaimantTypeOptions() {
    }

    public static DynamicStringList forCountry(LegislativeCountry country, DynamicStringList previous) {
        List<DynamicStringListElement> items = Arrays.stream(ClaimantType.values())
            .filter(type -> country == null || type.isApplicableFor(country))
            .map(type -> DynamicStringListElement.builder().code(type.name()).label(type.getLabel()).build())
            .toList();

        DynamicStringListElement selected = previous == null ? null : items.stream()
            .filter(item -> item.getCode().equals(previous.getValueCode()))
            .findFirst()
            .orElse(null);

        return DynamicStringList.builder().value(selected).listItems(items).build();
    }
}
