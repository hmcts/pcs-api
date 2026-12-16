package uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;

import static org.assertj.core.api.Assertions.assertThat;

class AddressRulesTest {

    @Test
    void shouldNeedAnAddress() {
        assertThat(AddressRules.requiredParts(null, true, true)).containsExactly(FieldProblem.required(null));
    }

    @Test
    void shouldNeedTheTownAndPostcodeAndTheFirstLineOnlyWhenAsked() {
        AddressUK address = AddressUK.builder().addressLine1(" ").postTown("").build();

        assertThat(AddressRules.requiredParts(address, true, true)).containsExactly(
            FieldProblem.required("AddressLine1"), FieldProblem.required("PostTown"),
            FieldProblem.required("PostCode"));
        assertThat(AddressRules.requiredParts(address, false, true)).containsExactly(
            FieldProblem.required("PostTown"), FieldProblem.required("PostCode"));
    }

    @Test
    void shouldCheckThePostcodeFormatOnlyWhenAsked() {
        AddressUK address = AddressUK.builder().addressLine1("1 Street").postTown("Leeds").postCode("12345").build();

        assertThat(AddressRules.requiredParts(address, true, true))
            .containsExactly(FieldProblem.invalidFormat("PostCode"));
        assertThat(AddressRules.requiredParts(address, true, false)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"LS1 1AA", "ls11aa", "SW1A 1AA", "CF10 1AA"})
    void shouldAcceptPostcodesInThePostcodeFormat(String postcode) {
        assertThat(AddressRules.isValidPostcode(postcode)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "1S1 1AA", "LS1", "LS1 1AA 1A", "LS1-1AA"})
    void shouldRefusePostcodesOutsideThePostcodeFormat(String postcode) {
        assertThat(AddressRules.isValidPostcode(postcode)).isFalse();
    }

    @Test
    void shouldRefuseFieldsLongerThanTheAddressColumns() {
        AddressUK address = AddressUK.builder()
            .addressLine1("x".repeat(101)).addressLine2("x".repeat(100)).addressLine3("x".repeat(101))
            .postTown("x".repeat(101)).county("x".repeat(101)).country("x".repeat(101))
            .postCode("x".repeat(15))
            .build();

        assertThat(AddressRules.lengths(address)).containsExactly(
            FieldProblem.tooLong("AddressLine1"), FieldProblem.tooLong("AddressLine3"),
            FieldProblem.tooLong("PostTown"), FieldProblem.tooLong("County"), FieldProblem.tooLong("Country"),
            FieldProblem.tooLong("PostCode"));
        assertThat(AddressRules.lengths(null)).isEmpty();
    }
}
