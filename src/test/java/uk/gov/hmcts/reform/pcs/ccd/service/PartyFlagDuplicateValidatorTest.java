package uk.gov.hmcts.reform.pcs.ccd.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.FlagDetail;
import uk.gov.hmcts.ccd.sdk.type.Flags;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.Party;
import uk.gov.hmcts.reform.pcs.ccd.domain.PartySupport;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.entity.CasePartyFlagEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.FlagRefDataEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.service.PartyFlagDuplicateValidator.DUPLICATE_FLAG_ERROR;
import static uk.gov.hmcts.reform.pcs.ccd.service.PartyFlagDuplicateValidator.OTHER_FLAG_CODE;

@ExtendWith(MockitoExtension.class)
class PartyFlagDuplicateValidatorTest {

    private static final String COMPLEX_CASE_FLAG_CODE = "CF0002";
    private static final String SPOKEN_LANGUAGE_FLAG_CODE = "PF0015";
    private static final String SIGN_LANGUAGE_FLAG_CODE = "RA0042";

    @Mock
    private TextAreaValidationService textAreaValidationService;

    @InjectMocks
    private PartyFlagDuplicateValidator underTest;

    @Test
    void shouldAllowOneFlag() {
        List<String> errors = underTest.validatePartyFlags(List.of(
            party(flags(flag(COMPLEX_CASE_FLAG_CODE, "Active")), null)
        ));

        assertThat(errors).isEmpty();
    }

    @Test
    void shouldRejectTwoActiveFlagsOfTheSameCode() {
        List<String> errors = underTest.validatePartyFlags(List.of(
            party(flags(flag(COMPLEX_CASE_FLAG_CODE, "Active"), flag(COMPLEX_CASE_FLAG_CODE, "Active")), null)
        ));

        assertThat(errors).containsExactly(DUPLICATE_FLAG_ERROR);
    }

    @Test
    void shouldAllowAnActiveFlagNextToAnInactiveOne() {
        List<String> errors = underTest.validatePartyFlags(List.of(
            party(flags(flag(COMPLEX_CASE_FLAG_CODE, "Active"), flag(COMPLEX_CASE_FLAG_CODE, "Inactive")), null)
        ));

        assertThat(errors).isEmpty();
    }

    @Test
    void shouldRejectAnActiveFlagNextToARequestedOne() {
        List<String> errors = underTest.validatePartyFlags(List.of(
            party(flags(flag(COMPLEX_CASE_FLAG_CODE, "Active"), flag(COMPLEX_CASE_FLAG_CODE, "Requested")), null)
        ));

        assertThat(errors).containsExactly(DUPLICATE_FLAG_ERROR);
    }

    @Test
    void shouldAllowDifferentFlagCodesOnTheSamePerson() {
        List<String> errors = underTest.validatePartyFlags(List.of(
            party(flags(
                flag(SPOKEN_LANGUAGE_FLAG_CODE, "Active"),
                flag(SIGN_LANGUAGE_FLAG_CODE, "Active")
            ), null)
        ));

        assertThat(errors).isEmpty();
    }

    @Test
    void shouldRejectTheSameFlagInTheInternalAndExternalLists() {
        List<String> errors = underTest.validatePartyFlags(List.of(
            party(flags(flag(COMPLEX_CASE_FLAG_CODE, "Active")), flags(flag(COMPLEX_CASE_FLAG_CODE, "Requested")))
        ));

        assertThat(errors).containsExactly(DUPLICATE_FLAG_ERROR);
    }

    @Test
    void shouldAllowTheSameFlagOnDifferentPeople() {
        List<String> errors = underTest.validatePartyFlags(List.of(
            party(flags(flag(COMPLEX_CASE_FLAG_CODE, "Active")), null),
            party(flags(flag(COMPLEX_CASE_FLAG_CODE, "Active")), null)
        ));

        assertThat(errors).isEmpty();
    }

    @Test
    void shouldAllowMultipleOtherFlags() {
        List<String> errors = underTest.validatePartyFlags(List.of(
            party(flags(flag(OTHER_FLAG_CODE, "Active"), flag(OTHER_FLAG_CODE, "Active")), null)
        ));

        assertThat(errors).isEmpty();
    }

    @Test
    void shouldAllowOneLanguageFlagAndOneOtherFlag() {
        List<String> errors = underTest.validatePartyFlags(List.of(
            party(flags(
                flag(SPOKEN_LANGUAGE_FLAG_CODE, "Active"),
                flag(OTHER_FLAG_CODE, "Active")
            ), null)
        ));

        assertThat(errors).isEmpty();
    }

    @Test
    void shouldRejectDuplicateLanguageFlags() {
        List<String> errors = underTest.validatePartyFlags(List.of(
            party(flags(flag(SPOKEN_LANGUAGE_FLAG_CODE, "Active"), flag(SPOKEN_LANGUAGE_FLAG_CODE, "Active")), null)
        ));

        assertThat(errors).containsExactly(DUPLICATE_FLAG_ERROR);
    }

    @Test
    void shouldIgnoreMissingValuesWithoutThrowing() {
        List<ListValue<Party>> parties = new ArrayList<>();
        parties.add(null);
        parties.add(ListValue.<Party>builder().id(UUID.randomUUID().toString()).build());
        parties.add(party(Flags.builder().details(null).build(), null));
        parties.add(party(flags(
            null,
            ListValue.<FlagDetail>builder().id(UUID.randomUUID().toString()).build(),
            flag(SPOKEN_LANGUAGE_FLAG_CODE, null),
            flag(SPOKEN_LANGUAGE_FLAG_CODE, null),
            flag(null, "Active")
        ), null));

        assertThat(underTest.validatePartyFlags(null)).isEmpty();
        assertThat(underTest.validatePartyFlags(parties)).isEmpty();
    }

    @Test
    void shouldRejectDuplicateSupportFlags() {
        List<String> errors = underTest.validatePartySupportFlags(List.of(
            partySupport(flags(flag(SIGN_LANGUAGE_FLAG_CODE, "Active"), flag(SIGN_LANGUAGE_FLAG_CODE, "Requested")))
        ), List.of());

        assertThat(errors).containsExactly(DUPLICATE_FLAG_ERROR);
    }

    @Test
    void shouldAllowMultipleOtherSupportFlags() {
        List<String> errors = underTest.validatePartySupportFlags(List.of(
            partySupport(flags(flag(OTHER_FLAG_CODE, "Active"), flag(OTHER_FLAG_CODE, "Active")))
        ), List.of());

        assertThat(errors).isEmpty();
    }

    @Test
    void shouldRejectSupportFlagThatDuplicatesAFlagSavedOnTheParty() {
        PartyEntity storedParty = storedParty(storedFlag(SIGN_LANGUAGE_FLAG_CODE, "Active"));

        List<String> errors = underTest.validatePartySupportFlags(List.of(
            partySupport(storedParty.getId(), flags(flag(SIGN_LANGUAGE_FLAG_CODE, "Requested")))
        ), List.of(storedParty));

        assertThat(errors).containsExactly(DUPLICATE_FLAG_ERROR);
    }

    @Test
    void shouldOnlyCompareSupportFlagsWithTheirOwnParty() {
        PartyEntity otherParty = storedParty(storedFlag(SIGN_LANGUAGE_FLAG_CODE, "Active"));
        PartyEntity supportedParty = storedParty();

        List<String> errors = underTest.validatePartySupportFlags(List.of(
            partySupport(supportedParty.getId(), flags(flag(SIGN_LANGUAGE_FLAG_CODE, "Requested")))
        ), List.of(otherParty, supportedParty));

        assertThat(errors).isEmpty();
    }

    @Test
    void shouldRejectARequestedFlagWhenTheSameFlagIsActiveOnTheParty() {
        PartyEntity storedParty = storedParty(storedFlag(SIGN_LANGUAGE_FLAG_CODE, "Active"));

        List<String> errors = underTest.validateAgainstStoredFlags(
            storedParty, flags(flag(SIGN_LANGUAGE_FLAG_CODE, "Requested")));

        assertThat(errors).containsExactly(DUPLICATE_FLAG_ERROR);
    }

    @Test
    void shouldCountASavedFlagThatIsSentBackOnlyOnce() {
        CasePartyFlagEntity savedFlag = storedFlag(SIGN_LANGUAGE_FLAG_CODE, "Requested");
        PartyEntity storedParty = storedParty(savedFlag);

        List<String> errors = underTest.validateAgainstStoredFlags(
            storedParty, flags(flag(savedFlag.getId(), SIGN_LANGUAGE_FLAG_CODE, "Requested")));

        assertThat(errors).isEmpty();
    }

    @Test
    void shouldUseTheSubmittedStatusOfASavedFlagThatIsSentBack() {
        CasePartyFlagEntity savedFlag = storedFlag(SIGN_LANGUAGE_FLAG_CODE, "Requested");
        PartyEntity storedParty = storedParty(savedFlag);

        List<String> errors = underTest.validateAgainstStoredFlags(storedParty, flags(
            flag(savedFlag.getId(), SIGN_LANGUAGE_FLAG_CODE, "Inactive"),
            flag(SIGN_LANGUAGE_FLAG_CODE, "Requested")
        ));

        assertThat(errors).isEmpty();
    }

    @Test
    void shouldAllowAFlagWhenTheSavedOneIsInactive() {
        PartyEntity storedParty = storedParty(storedFlag(SIGN_LANGUAGE_FLAG_CODE, "Inactive"));

        List<String> errors = underTest.validateAgainstStoredFlags(
            storedParty, flags(flag(SIGN_LANGUAGE_FLAG_CODE, "Requested")));

        assertThat(errors).isEmpty();
    }

    @Test
    void shouldAllowOtherWhenOtherIsAlreadySavedOnTheParty() {
        PartyEntity storedParty = storedParty(storedFlag(OTHER_FLAG_CODE, "Active"));

        List<String> errors = underTest.validateAgainstStoredFlags(
            storedParty, flags(flag(OTHER_FLAG_CODE, "Requested")));

        assertThat(errors).isEmpty();
    }

    @Test
    void shouldCheckSubmittedFlagsWhenThereIsNoSavedParty() {
        assertThat(underTest.validateAgainstStoredFlags(null, flags(
            flag(SIGN_LANGUAGE_FLAG_CODE, "Requested"), flag(SIGN_LANGUAGE_FLAG_CODE, "Requested")
        ))).containsExactly(DUPLICATE_FLAG_ERROR);
        assertThat(underTest.validateAgainstStoredFlags(null, null)).isEmpty();
    }

    @Test
    void shouldReturnValidationResponseForFlagsPage() {
        PCSCase caseData = PCSCase.builder()
            .parties(List.of(party(
                flags(flag(COMPLEX_CASE_FLAG_CODE, "Active"), flag(COMPLEX_CASE_FLAG_CODE, "Active")),
                null)))
            .build();
        List<String> duplicateErrors = List.of(DUPLICATE_FLAG_ERROR);
        AboutToStartOrSubmitResponse<PCSCase, State> validationResponse =
            AboutToStartOrSubmitResponse.<PCSCase, State>builder().build();
        when(textAreaValidationService.<PCSCase, State>createValidationResponse(caseData, duplicateErrors))
            .thenReturn(validationResponse);

        AboutToStartOrSubmitResponse<PCSCase, State> response = underTest.validateFlagsPage(
            CaseDetails.<PCSCase, State>builder().data(caseData).build(), null);

        assertThat(response).isSameAs(validationResponse);
        verify(textAreaValidationService).createValidationResponse(caseData, duplicateErrors);
    }

    @Test
    void shouldReturnValidationResponseForFlagsPageUsingAllDefendants() {
        PCSCase caseData = PCSCase.builder()
            .allDefendants(List.of(party(
                flags(flag(COMPLEX_CASE_FLAG_CODE, "Active"), flag(COMPLEX_CASE_FLAG_CODE, "Active")),
                null)))
            .build();
        List<String> duplicateErrors = List.of(DUPLICATE_FLAG_ERROR);
        AboutToStartOrSubmitResponse<PCSCase, State> validationResponse =
            AboutToStartOrSubmitResponse.<PCSCase, State>builder().build();
        when(textAreaValidationService.<PCSCase, State>createValidationResponse(caseData, duplicateErrors))
            .thenReturn(validationResponse);

        AboutToStartOrSubmitResponse<PCSCase, State> response = underTest.validateFlagsPage(
            CaseDetails.<PCSCase, State>builder().data(caseData).build(), null);

        assertThat(response).isSameAs(validationResponse);
        verify(textAreaValidationService).createValidationResponse(caseData, duplicateErrors);
    }

    @Test
    void shouldReturnValidationResponseWithNoErrorsForFlagsPage() {
        PCSCase caseData = PCSCase.builder().build();
        List<String> noErrors = List.of();
        AboutToStartOrSubmitResponse<PCSCase, State> validationResponse =
            AboutToStartOrSubmitResponse.<PCSCase, State>builder().data(caseData).build();
        when(textAreaValidationService.<PCSCase, State>createValidationResponse(caseData, noErrors))
            .thenReturn(validationResponse);

        AboutToStartOrSubmitResponse<PCSCase, State> response = underTest.validateFlagsPage(
            CaseDetails.<PCSCase, State>builder().data(caseData).build(), null);

        assertThat(response).isSameAs(validationResponse);
        verify(textAreaValidationService).createValidationResponse(caseData, noErrors);
    }

    private ListValue<Party> party(Flags internalFlags, Flags externalFlags) {
        return ListValue.<Party>builder()
            .id(UUID.randomUUID().toString())
            .value(Party.builder()
                       .defendantFlags(internalFlags)
                       .partyFlagsExternal(externalFlags)
                       .build())
            .build();
    }

    private ListValue<PartySupport> partySupport(Flags supportFlags) {
        return partySupport(UUID.randomUUID(), supportFlags);
    }

    private ListValue<PartySupport> partySupport(UUID partyId, Flags supportFlags) {
        return ListValue.<PartySupport>builder()
            .id(partyId.toString())
            .value(PartySupport.builder().supportFlags(supportFlags).build())
            .build();
    }

    private PartyEntity storedParty(CasePartyFlagEntity... savedFlags) {
        return PartyEntity.builder()
            .id(UUID.randomUUID())
            .defendantFlags(new ArrayList<>(Arrays.asList(savedFlags)))
            .build();
    }

    private CasePartyFlagEntity storedFlag(String flagCode, String status) {
        CasePartyFlagEntity savedFlag = new CasePartyFlagEntity();
        savedFlag.setId(UUID.randomUUID());
        savedFlag.setFlagRefData(FlagRefDataEntity.builder().flagCode(flagCode).build());
        savedFlag.setDefaultStatus(status);
        return savedFlag;
    }

    @SafeVarargs
    private Flags flags(ListValue<FlagDetail>... details) {
        return Flags.builder()
            .details(new ArrayList<>(Arrays.asList(details)))
            .build();
    }

    private ListValue<FlagDetail> flag(String flagCode, String status) {
        return flag(UUID.randomUUID(), flagCode, status);
    }

    private ListValue<FlagDetail> flag(UUID id, String flagCode, String status) {
        return ListValue.<FlagDetail>builder()
            .id(id.toString())
            .value(FlagDetail.builder()
                       .flagCode(flagCode)
                       .status(status)
                       .build())
            .build();
    }
}
