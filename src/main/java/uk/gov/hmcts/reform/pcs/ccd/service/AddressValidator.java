package uk.gov.hmcts.reform.pcs.ccd.service;

import lombok.AllArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation.AddressRules;
import uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation.FieldProblem;
import uk.gov.hmcts.reform.pcs.ccd.util.PostcodeValidator;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.ArrayList;
import java.util.List;

@Service
@AllArgsConstructor
public class AddressValidator {

    private final PostcodeValidator postcodeValidator;
    private final FeatureToggleService featureToggleService;

    public List<String> validateAddressFields(AddressUK address) {
        return validateAddressFields(address, null);
    }

    public List<String> validateAddressFields(AddressUK address, String sectionHint) {
        List<String> validationErrors = requiredPartErrors(address, sectionHint);
        if (StringUtils.isNotBlank(address.getPostCode())
            && !postcodeValidator.isValidPostcode(address.getPostCode())) {
            validationErrors.add(withSectionHint("Enter a valid postcode", sectionHint));
        }
        return validationErrors;
    }

    public List<String> validateCorrespondenceAddress(AddressUK address) {
        return validateCorrespondenceAddress(address, null);
    }

    public List<String> validateCorrespondenceAddress(AddressUK address, String sectionHint) {
        if (!featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)) {
            return validateAddressFields(address, sectionHint);
        }

        return requiredPartErrors(address, sectionHint);
    }

    private static List<String> requiredPartErrors(AddressUK address, String sectionHint) {
        List<String> validationErrors = new ArrayList<>();
        for (FieldProblem problem : AddressRules.requiredParts(address, false, false)) {
            if (problem.is(AddressRules.POST_TOWN, FieldProblem.Kind.REQUIRED)) {
                validationErrors.add(withSectionHint("Town or City is required", sectionHint));
            } else if (problem.is(AddressRules.POST_CODE, FieldProblem.Kind.REQUIRED)) {
                validationErrors.add(withSectionHint("Postcode is required", sectionHint));
            }
        }
        return validationErrors;
    }

    private static String withSectionHint(String errorMessage, String sectionHint) {
        if (sectionHint != null && !sectionHint.isBlank()) {
            return errorMessage + " for " + sectionHint;
        } else {
            return errorMessage;
        }
    }

}
