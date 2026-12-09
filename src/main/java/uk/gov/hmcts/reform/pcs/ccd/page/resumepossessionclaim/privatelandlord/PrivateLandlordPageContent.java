package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.PRIVATE_LANDLORD;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.and;

/**
 * Content and show conditions shared by the private landlord grounds pages of the "Make a claim" event.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class PrivateLandlordPageContent {

    static final String TENANCY_TYPE_FIELD = "tenancy_PrivateLandlordTypeOfTenancyLicence";

    static final String ASSURED_TENANCY = and(PRIVATE_LANDLORD, TENANCY_TYPE_FIELD + "=\"ASSURED_TENANCY\"");
    static final String REGULATED_TENANCY = and(PRIVATE_LANDLORD, TENANCY_TYPE_FIELD + "=\"REGULATED_TENANCY\"");

    static final String GROUNDS_INFO = """
        ---
        <p class="govuk-body">You may have already given the defendants notice of your intention to begin
            possession proceedings. If you have, you should have written the grounds you’re making your
            claim under. You should select these grounds here and any extra grounds you’d like to add to
            your claim, if you need to.</p>
        <p class="govuk-body">
          <a href="https://england.shelter.org.uk/professional_resources/legal/possession_and_eviction/grounds_for_possession" class="govuk-link" rel="noreferrer noopener" target="_blank">More information about possession grounds (opens in new tab)</a>.
        </p>
        """;

    static final String PLEASE_SELECT_AT_LEAST_ONE_GROUND = "Please select at least one ground";

    static String reasonHeading(String groundLabel) {
        return """
            <h2 class="govuk-heading-l">%s</h2>
            <h3 class="govuk-heading-m">Why are you making a claim for possession under this ground?</h3>
            """.formatted(groundLabel);
    }

}
