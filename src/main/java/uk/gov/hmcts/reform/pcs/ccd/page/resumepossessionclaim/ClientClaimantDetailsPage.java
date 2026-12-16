package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimMadeFor;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantCircumstances;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.page.CommonPageContent;
import uk.gov.hmcts.reform.pcs.ccd.service.AddressValidator;
import uk.gov.hmcts.reform.pcs.ccd.service.PossessiveNameService;
import uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation.AddressRules;
import uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation.ClaimantNameRules;
import uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation.FieldProblem;

import java.util.ArrayList;
import java.util.List;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.and;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.featureFlagsEnabled;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.fieldEquals;
import static uk.gov.hmcts.reform.pcs.ccd.util.StringUtils.joinIfNotEmpty;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.LR_PRIVATE_LANDLORD_MAKE_A_CLAIM;

@Component
@AllArgsConstructor
public class ClientClaimantDetailsPage implements CcdPageConfiguration {

    public static final String PAGE_ID = "clientClaimantDetailsPage";

    static final String CLAIMANT_TYPE_REQUIRED = "Select whether the claimant is an individual or an organisation";
    static final String FIRST_NAME_REQUIRED = "Enter the claimant’s first name";
    static final String LAST_NAME_REQUIRED = "Enter the claimant’s last name";
    static final String ORGANISATION_NAME_REQUIRED = "Enter the claimant’s organisation name";
    static final String BUILDING_AND_STREET_REQUIRED = "Building and Street is required for the claimant";
    static final String ADDRESS_REQUIRED = "Enter the claimant’s registered address";
    static final String ADDRESS_SECTION_HINT = "the claimant";

    private final AddressValidator addressValidator;
    private final PossessiveNameService possessiveNameService;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page(PAGE_ID, this::midEvent)
            .pageLabel("Enter Claimants Details")
            .showCondition(and(
                featureFlagsEnabled(LR_PRIVATE_LANDLORD_MAKE_A_CLAIM),
                fieldEquals("claimMadeFor", ClaimMadeFor.A_CLIENT)
            ))
            .label("clientClaimantDetailsPage-info", """
                ---
                Enter the claimant’s name (individual or organisation).
                """)
            .complex(PCSCase::getPrivateLandlordClaim)
                .complex(PrivateLandlordClaim::getClientClaimantDetails)
                    .mandatory(ClientClaimantDetails::getClientClaimantType)
                    .mandatory(ClientClaimantDetails::getFirstName)
                    .mandatory(ClientClaimantDetails::getLastName)
                    .mandatory(ClientClaimantDetails::getOrganisationName)
                    .readonly(ClientClaimantDetails::getAddressSectionLabel)
                    .complex(ClientClaimantDetails::getRegisteredAddress)
                        .mandatory(AddressUK::getAddressLine1)
                        .optional(AddressUK::getAddressLine2)
                        .optional(AddressUK::getAddressLine3)
                        .mandatory(AddressUK::getPostTown)
                        .optional(AddressUK::getCounty)
                        .optional(AddressUK::getCountry)
                        .mandatoryWithLabel(AddressUK::getPostCode, "Postcode")
                    .done()
                .done()
            .done()
            .label("clientClaimantDetailsPage-saveAndReturn", CommonPageContent.SAVE_AND_RETURN);
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> detailsBefore) {
        PCSCase caseData = details.getData();
        ClientClaimantDetails client = caseData.privateLandlordClaim().getClientClaimantDetails();

        List<String> validationErrors = validate(client);
        if (!validationErrors.isEmpty()) {
            return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
                .errorMessageOverride(joinIfNotEmpty("\n", validationErrors))
                .build();
        }

        if (client.getClientClaimantType() == ClientClaimantType.INDIVIDUAL) {
            client.setOrganisationName(null);
        } else {
            client.setFirstName(null);
            client.setLastName(null);
        }

        ClaimantCircumstances claimantCircumstances = caseData.getClaimantCircumstances();
        if (claimantCircumstances == null) {
            claimantCircumstances = ClaimantCircumstances.builder().build();
            caseData.setClaimantCircumstances(claimantCircumstances);
        }
        claimantCircumstances.setClaimantNamePossessiveForm(
            possessiveNameService.applyApostrophe(client.displayName()));

        return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
            .data(caseData)
            .build();
    }

    private static String nameRequiredMessage(FieldProblem problem) {
        return switch (problem.field()) {
            case ClaimantNameRules.FIRST_NAME -> FIRST_NAME_REQUIRED;
            case ClaimantNameRules.LAST_NAME -> LAST_NAME_REQUIRED;
            default -> ORGANISATION_NAME_REQUIRED;
        };
    }

    private List<String> validate(ClientClaimantDetails client) {
        List<String> errors = new ArrayList<>();
        if (client == null || client.getClientClaimantType() == null) {
            errors.add(CLAIMANT_TYPE_REQUIRED);
            return errors;
        }

        // Names longer than their column are refused by the definition's field limits
        ClaimantNameRules.check(client).stream()
            .filter(problem -> problem.kind() == FieldProblem.Kind.REQUIRED)
            .map(ClientClaimantDetailsPage::nameRequiredMessage)
            .forEach(errors::add);

        AddressUK address = client.getRegisteredAddress();
        if (address == null) {
            errors.add(ADDRESS_REQUIRED);
        } else {
            if (AddressRules.requiredParts(address, true, false).stream()
                .anyMatch(problem -> problem.is(AddressRules.ADDRESS_LINE_1, FieldProblem.Kind.REQUIRED))) {
                errors.add(BUILDING_AND_STREET_REQUIRED);
            }
            errors.addAll(addressValidator.validateAddressFields(address, ADDRESS_SECTION_HINT));
        }
        return errors;
    }

}
