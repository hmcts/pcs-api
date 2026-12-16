package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimMadeFor;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.page.CommonPageContent;
import uk.gov.hmcts.reform.pcs.ccd.service.AddressValidator;
import uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation.ClaimantNameRules;
import uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation.FieldProblem;

import java.util.ArrayList;
import java.util.List;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.PRIVATE_LANDLORD;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.and;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.fieldEquals;
import static uk.gov.hmcts.reform.pcs.ccd.util.StringUtils.joinIfNotEmpty;

/**
 * Asks a legal representative claiming for a private landlord client whether anyone else is claiming with the
 * client, such as a co-owner, and takes each one's name and address (DEC-077).
 */
@Component
@AllArgsConstructor
public class AdditionalClaimantsPage implements CcdPageConfiguration {

    public static final String PAGE_ID = "additionalClaimants";

    static final String ANSWER_REQUIRED = "Select whether there are any other claimants";
    static final String AT_LEAST_ONE_REQUIRED = "Add at least one other claimant, or select \"No\"";
    static final String TYPE_REQUIRED =
        "Select whether additional claimant %d is an individual or a registered company";
    static final String FIRST_NAME_REQUIRED = "Enter the first name for additional claimant %d";
    static final String LAST_NAME_REQUIRED = "Enter the last name for additional claimant %d";
    static final String ORGANISATION_NAME_REQUIRED =
        "Enter the company or organisation name for additional claimant %d";
    static final String ADDRESS_SECTION_HINT = "additional claimant %d";

    private final AddressValidator addressValidator;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page(PAGE_ID, this::midEvent)
            .pageLabel("Additional claimants")
            .showCondition(and(PRIVATE_LANDLORD, fieldEquals("claimMadeFor", ClaimMadeFor.A_CLIENT)))
            .label(PAGE_ID + "-lineSeparator", "---")
            .complex(PCSCase::getPrivateLandlordClaim)
                .optional(PrivateLandlordClaim::getHasAdditionalClaimants)
                .optional(PrivateLandlordClaim::getAdditionalClaimants, "hasAdditionalClaimants=\"YES\"")
            .done()
            .label(PAGE_ID + "-saveAndReturn", CommonPageContent.SAVE_AND_RETURN);
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> detailsBefore) {
        PCSCase caseData = details.getData();
        PrivateLandlordClaim privateLandlordClaim = caseData.privateLandlordClaim();

        List<String> errors = validate(privateLandlordClaim);
        if (!errors.isEmpty()) {
            return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
                .errorMessageOverride(joinIfNotEmpty("\n", errors))
                .build();
        }

        if (privateLandlordClaim.getHasAdditionalClaimants() == VerticalYesNo.NO) {
            privateLandlordClaim.setAdditionalClaimants(null);
        } else {
            privateLandlordClaim.getAdditionalClaimants().stream()
                .map(ListValue::getValue)
                .forEach(AdditionalClaimantsPage::dropTheOtherKindOfName);
        }

        return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
            .data(caseData)
            .build();
    }

    private List<String> validate(PrivateLandlordClaim privateLandlordClaim) {
        List<String> errors = new ArrayList<>();
        VerticalYesNo hasAdditionalClaimants = privateLandlordClaim.getHasAdditionalClaimants();
        if (hasAdditionalClaimants == null) {
            errors.add(ANSWER_REQUIRED);
            return errors;
        }
        if (hasAdditionalClaimants == VerticalYesNo.NO) {
            return errors;
        }

        List<ListValue<AdditionalClaimantDetails>> claimants = privateLandlordClaim.getAdditionalClaimants();
        if (claimants == null || claimants.isEmpty()) {
            errors.add(AT_LEAST_ONE_REQUIRED);
            return errors;
        }

        for (int index = 0; index < claimants.size(); index++) {
            errors.addAll(validate(claimants.get(index).getValue(), index + 1));
        }
        return errors;
    }

    private List<String> validate(AdditionalClaimantDetails claimant, int number) {
        List<String> errors = new ArrayList<>();
        AdditionalClaimantType type = claimant == null ? null : claimant.getClaimantType();
        if (type == null) {
            errors.add(TYPE_REQUIRED.formatted(number));
        } else {
            // Names longer than their column are refused by the definition's field limits
            ClaimantNameRules.check(claimant).stream()
                .filter(problem -> problem.kind() == FieldProblem.Kind.REQUIRED)
                .map(problem -> nameRequiredMessage(problem).formatted(number))
                .forEach(errors::add);
        }

        AddressUK address = claimant == null || claimant.getAddress() == null
            ? AddressUK.builder().build() : claimant.getAddress();
        errors.addAll(addressValidator.validateAddressFields(address, ADDRESS_SECTION_HINT.formatted(number)));
        return errors;
    }

    private static String nameRequiredMessage(FieldProblem problem) {
        return switch (problem.field()) {
            case ClaimantNameRules.FIRST_NAME -> FIRST_NAME_REQUIRED;
            case ClaimantNameRules.LAST_NAME -> LAST_NAME_REQUIRED;
            default -> ORGANISATION_NAME_REQUIRED;
        };
    }

    private static void dropTheOtherKindOfName(AdditionalClaimantDetails claimant) {
        if (claimant.getClaimantType() == AdditionalClaimantType.INDIVIDUAL) {
            claimant.setOrganisationName(null);
        } else {
            claimant.setFirstName(null);
            claimant.setLastName(null);
        }
    }

}
