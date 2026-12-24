package uk.gov.hmcts.reform.pcs.ccd.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.modelmapper.ModelMapper;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.Flags;
import uk.gov.hmcts.reform.pcs.ccd.domain.Party;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.DefendantContactDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.DefendantResponses;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.PossessionClaimResponse;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ContactPreferencesEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.respondpossessionclaim.ClaimResponseService;
import uk.gov.hmcts.reform.pcs.model.JourneyType;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClaimResponseServiceTest {

    private static final String TEST_IDAM_ID = UUID.randomUUID().toString();
    private static final UUID TEST_PARTY_ID = UUID.randomUUID();
    private static final AddressUK TEST_ADDRESS = AddressUK.builder()
        .addressLine1("123 Test Street")
        .postTown("London")
        .postCode("SW1A 1AA")
        .build();
    private static final long CASE_REFERENCE = 1234L;

    @Mock
    private ModelMapper modelMapper;
    @Mock
    private CaseFlagService caseFlagService;

    private ClaimResponseService underTest;

    private PartyEntity testParty;

    @BeforeEach
    void setUp() {
        testParty = new PartyEntity();
        testParty.setId(TEST_PARTY_ID);
        testParty.setIdamId(TEST_IDAM_ID);

        underTest = new ClaimResponseService(modelMapper, caseFlagService);
    }

    @Test
    void shouldSaveDraftDataWithAllFieldsProvided() {
        // Given
        final PossessionClaimResponse response = buildResponse(
            Party.builder()
                .phoneNumber("07123456789")
                .emailAddress("defendant@example.com")
                .address(TEST_ADDRESS)
                .build(),
            DefendantResponses.builder()
                .contactByEmail(VerticalYesNo.YES)
                .contactByPost(VerticalYesNo.NO)
                .contactByPhone(VerticalYesNo.YES)
                .contactByText(VerticalYesNo.YES)
                .propertyAddressConfirmation(VerticalYesNo.YES)
                .build()
        );

        final AddressEntity addressEntity = new AddressEntity();
        when(modelMapper.map(TEST_ADDRESS, AddressEntity.class)).thenReturn(addressEntity);

        // When
        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE);

        // Then
        assertThat(testParty.getPhoneNumber()).isEqualTo("07123456789");
        assertThat(testParty.getEmailAddress()).isEqualTo("defendant@example.com");
        assertThat(testParty.getAddress()).isEqualTo(addressEntity);

        ContactPreferencesEntity savedPrefs = testParty.getContactPreferences();
        assertThat(savedPrefs.getContactByPhone()).isEqualTo(VerticalYesNo.YES);
        assertThat(savedPrefs.getContactByText()).isEqualTo(VerticalYesNo.YES);
        assertThat(savedPrefs.getContactByEmail()).isEqualTo(VerticalYesNo.YES);
        assertThat(savedPrefs.getContactByPost()).isEqualTo(VerticalYesNo.NO);
    }

    @Test
    void saveDraftDataWithDateOfBirth() {
        // Given
        LocalDate dob = LocalDate.now();
        PossessionClaimResponse response = buildResponse(
            Party.builder()
                .phoneNumber("07123456789")
                .emailAddress("defendant@example.com")
                .address(TEST_ADDRESS)
                .build(),
            DefendantResponses.builder()
                .contactByEmail(VerticalYesNo.YES)
                .contactByPost(VerticalYesNo.NO)
                .contactByPhone(VerticalYesNo.YES)
                .contactByText(VerticalYesNo.YES)
                .dateOfBirth(dob)
                .propertyAddressConfirmation(VerticalYesNo.YES)
                .build()
        );

        AddressEntity addressEntity = new AddressEntity();
        when(modelMapper.map(TEST_ADDRESS, AddressEntity.class)).thenReturn(addressEntity);

        // When
        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE);

        // Then
        assertThat(testParty.getPhoneNumber()).isEqualTo("07123456789");
        assertThat(testParty.getEmailAddress()).isEqualTo("defendant@example.com");
        assertThat(testParty.getAddress()).isEqualTo(addressEntity);
        assertThat(testParty.getDateOfBirth()).isEqualTo(dob);

        ContactPreferencesEntity savedPrefs = testParty.getContactPreferences();
        assertThat(savedPrefs.getContactByPhone()).isEqualTo(VerticalYesNo.YES);
        assertThat(savedPrefs.getContactByText()).isEqualTo(VerticalYesNo.YES);
        assertThat(savedPrefs.getContactByEmail()).isEqualTo(VerticalYesNo.YES);
        assertThat(savedPrefs.getContactByPost()).isEqualTo(VerticalYesNo.NO);
    }

    @Test
    void shouldSaveOnlyPhoneNumber() {
        // Given
        final PossessionClaimResponse response = buildResponse(
            Party.builder()
                .phoneNumber("07123456789")
                .address(TEST_ADDRESS)
                .build(),
            DefendantResponses.builder()
                .contactByPhone(VerticalYesNo.YES)
                .build()
        );

        // When
        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE);

        // Then
        assertThat(testParty.getPhoneNumber()).isEqualTo("07123456789");
        assertThat(testParty.getEmailAddress()).isNull();
    }

    @Test
    void shouldSaveOnlyEmail() {
        // Given
        final PossessionClaimResponse response = buildResponse(
            Party.builder()
                .emailAddress("defendant@example.com")
                .build(),
            DefendantResponses.builder()
                .contactByEmail(VerticalYesNo.YES)
                .build()
        );

        // When
        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE);

        // Then
        assertThat(testParty.getEmailAddress()).isEqualTo("defendant@example.com");
        assertThat(testParty.getPhoneNumber()).isNull();
    }

    @Test
    void shouldNotUpdatePartyWhenContactDetailsAreBlank() {
        // Given
        final PossessionClaimResponse response = buildResponse(
            Party.builder()
                .phoneNumber("")
                .emailAddress("   ")
                .build(),
            DefendantResponses.builder()
                .contactByEmail(VerticalYesNo.YES)
                .build()
        );

        // When
        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE);

        // Then
        assertThat(testParty.getContactPreferences()).isNotNull();
        assertThat(testParty.getContactPreferences().getContactByEmail()).isEqualTo(VerticalYesNo.YES);
    }

    @Test
    void shouldThrowExceptionWhenPartyIsNull() {
        // Given
        PossessionClaimResponse response = buildResponse(
            Party.builder().build(),
            DefendantResponses.builder().build()
        );

        // When / Then
        assertThatThrownBy(() -> underTest.saveDraftDataForParty(response, null, CASE_REFERENCE))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("defendant party is null");
    }

    @Test
    void shouldHandleAllPreferencesSetToNo() {
        // Given
        final PossessionClaimResponse response = buildResponse(Party.builder()
                .build(),
            DefendantResponses.builder()
                .contactByEmail(VerticalYesNo.YES)
                .contactByPhone(VerticalYesNo.NO)
                //no text option is possible when contact by phone = no
                .contactByPost(VerticalYesNo.YES)
                .build()
        );

        // When
        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE);

        // Then
        ContactPreferencesEntity savedPrefs = testParty.getContactPreferences();
        assertThat(savedPrefs.getContactByPhone()).isEqualTo(VerticalYesNo.NO);
        assertThat(savedPrefs.getContactByText()).isEqualTo(null);
        assertThat(savedPrefs.getContactByEmail()).isEqualTo(VerticalYesNo.YES);
        assertThat(savedPrefs.getContactByPost()).isEqualTo(VerticalYesNo.YES);
    }

    @Test
    void shouldHandleAllPreferencesSetToYes() {
        // Given
        final PossessionClaimResponse response = buildResponse(
            Party.builder()
                .phoneNumber("07123456789")
                .emailAddress("test@example.com")
                .address(TEST_ADDRESS)
                .build(),
            DefendantResponses.builder()
                .contactByEmail(VerticalYesNo.YES)
                .contactByPhone(VerticalYesNo.YES)
                .contactByText(VerticalYesNo.YES)
                .contactByPost(VerticalYesNo.YES)
                .propertyAddressConfirmation(VerticalYesNo.YES)
                .build()
        );

        final AddressEntity addressEntity = AddressEntity.builder()
            .addressLine1("123 Test Street")
            .postTown("London")
            .postcode("SW1A 1AA")
            .build();
        when(modelMapper.map(TEST_ADDRESS, AddressEntity.class)).thenReturn(addressEntity);

        // When
        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE);

        // Then
        assertThat(testParty.getAddress()).isNotNull();
        assertThat(testParty.getAddress()).isEqualTo(addressEntity);
        assertThat(testParty.getAddress().getAddressLine1()).isEqualTo("123 Test Street");
        assertThat(testParty.getAddress().getPostTown()).isEqualTo("London");
        assertThat(testParty.getAddress().getPostcode()).isEqualTo("SW1A 1AA");

        assertThat(testParty.getPhoneNumber()).isEqualTo("07123456789");
        assertThat(testParty.getEmailAddress()).isEqualTo("test@example.com");

        ContactPreferencesEntity savedPrefs = testParty.getContactPreferences();
        assertThat(savedPrefs.getContactByPhone()).isEqualTo(VerticalYesNo.YES);
        assertThat(savedPrefs.getContactByText()).isEqualTo(VerticalYesNo.YES);
        assertThat(savedPrefs.getContactByEmail()).isEqualTo(VerticalYesNo.YES);
        assertThat(savedPrefs.getContactByPost()).isEqualTo(VerticalYesNo.YES);
    }

    @Test
    void shouldUpdateNameWhenClaimantDidNotProvideIt() {
        // Given
        final PossessionClaimResponse response = buildResponse(
            Party.builder().firstName("John").lastName("Doe").build(),
            DefendantResponses.builder().contactByEmail(VerticalYesNo.YES).build()
        );

        // When
        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE);

        // Then
        assertThat(testParty.getFirstName()).isEqualTo("John");
        assertThat(testParty.getLastName()).isEqualTo("Doe");
    }

    @Test
    void shouldNotUpdateNameWhenClaimantProvided() {
        // Given
        testParty.setFirstName("ClaimantFirst");
        testParty.setLastName("ClaimantLast");

        final PossessionClaimResponse response = buildResponse(
            Party.builder().firstName("DefendantFirst").lastName("DefendantLast").build(),
            DefendantResponses.builder()
                .contactByEmail(VerticalYesNo.YES)
                .defendantNameConfirmation(VerticalYesNo.YES)
                .build()
        );

        // When
        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE);

        // Then
        assertThat(testParty.getFirstName()).isEqualTo("ClaimantFirst");
        assertThat(testParty.getLastName()).isEqualTo("ClaimantLast");
    }

    @Test
    void shouldNotOverwriteClaimantProvidedNameWhenDefendantDisputesIt() {
        // Given
        testParty.setNameKnown(VerticalYesNo.YES);
        testParty.setFirstName("ClaimantFirst");
        testParty.setLastName("ClaimantLast");

        final PossessionClaimResponse response = buildResponse(
            Party.builder().firstName("DefendantFirst").lastName("DefendantLast").build(),
            DefendantResponses.builder()
                .contactByEmail(VerticalYesNo.YES)
                .defendantNameConfirmation(VerticalYesNo.NO)
                .build()
        );

        // When
        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE);

        // Then
        assertThat(testParty.getFirstName()).isEqualTo("ClaimantFirst");
        assertThat(testParty.getLastName()).isEqualTo("ClaimantLast");
        assertThat(testParty.getNameKnown()).isEqualTo(VerticalYesNo.YES);
    }

    @Test
    void shouldNotOverwriteClaimantProvidedNameWhenConfirmationNotAnswered() {
        // Given
        testParty.setFirstName("ClaimantFirst");
        testParty.setLastName("ClaimantLast");

        final PossessionClaimResponse response = buildResponse(
            Party.builder().firstName("DefendantFirst").lastName("DefendantLast").build(),
            DefendantResponses.builder().contactByEmail(VerticalYesNo.YES).build()
        );

        // When
        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE);

        // Then
        assertThat(testParty.getFirstName()).isEqualTo("ClaimantFirst");
        assertThat(testParty.getLastName()).isEqualTo("ClaimantLast");
    }

    @Test
    void shouldFillInNameWhenClaimantDidNotProvideItAndConfirmationIsNo() {
        // Given
        testParty.setNameKnown(VerticalYesNo.NO);

        final PossessionClaimResponse response = buildResponse(
            Party.builder().firstName("John").lastName("Doe").build(),
            DefendantResponses.builder()
                .contactByEmail(VerticalYesNo.YES)
                .defendantNameConfirmation(VerticalYesNo.NO)
                .build()
        );

        // When
        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE);

        // Then
        assertThat(testParty.getFirstName()).isEqualTo("John");
        assertThat(testParty.getLastName()).isEqualTo("Doe");
        assertThat(testParty.getNameKnown()).isEqualTo(VerticalYesNo.YES);
    }

    @Test
    void shouldUpdateAddressWhenClaimantDidNotProvideIt() {
        // Given
        final PossessionClaimResponse response = buildResponse(
            Party.builder().address(TEST_ADDRESS).build(),
            DefendantResponses.builder()
                .contactByEmail(VerticalYesNo.YES)
                .propertyAddressConfirmation(VerticalYesNo.NO)
                .build()
        );

        final AddressEntity addressEntity = new AddressEntity();
        when(modelMapper.map(TEST_ADDRESS, AddressEntity.class)).thenReturn(addressEntity);

        // When
        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE);

        // Then
        assertThat(testParty.getAddress()).isEqualTo(addressEntity);
        assertThat(testParty.getAddressKnown()).isEqualTo(VerticalYesNo.YES);
    }

    @Test
    void shouldNotUpdateAddressWhenClaimantProvided() {
        // Given
        AddressEntity existingAddress = AddressEntity.builder().addressLine1("Claimant Street").build();
        testParty.setAddress(existingAddress);

        final PossessionClaimResponse response = buildResponse(
            Party.builder().address(AddressUK.builder().addressLine1("Defendant Street").build()).build(),
            DefendantResponses.builder()
                .contactByEmail(VerticalYesNo.YES)
                .correspondenceAddressConfirmation(VerticalYesNo.YES)
                .build()
        );

        // When
        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE);

        // Then
        assertThat(testParty.getAddress().getAddressLine1()).isEqualTo("Claimant Street");
    }

    @Test
    void shouldUpdateClaimantProvidedAddressWhenDefendantDisputesIt() {
        // Given
        AddressEntity existingAddress = AddressEntity.builder().addressLine1("Claimant Street").build();
        testParty.setAddress(existingAddress);

        final PossessionClaimResponse response = buildResponse(
            Party.builder().address(AddressUK.builder().addressLine1("Defendant Street").build()).build(),
            DefendantResponses.builder()
                .contactByEmail(VerticalYesNo.YES)
                .correspondenceAddressConfirmation(VerticalYesNo.NO)
                .build()
        );

        // When
        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE);

        // Then
        assertThat(testParty.getAddress().getAddressLine1()).isEqualTo("Defendant Street");
        assertThat(testParty.getAddressKnown()).isEqualTo(VerticalYesNo.YES);
    }

    @Test
    void shouldSetAddressSameAsPropertyToNoWhenCorrespondenceAddressConfirmationIsNo() {
        testParty.setAddressSameAsProperty(VerticalYesNo.YES);

        final PossessionClaimResponse response = buildResponse(
            Party.builder().address(TEST_ADDRESS).build(),
            DefendantResponses.builder().correspondenceAddressConfirmation(VerticalYesNo.NO).build()
        );

        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE);

        assertThat(testParty.getAddressSameAsProperty()).isEqualTo(VerticalYesNo.NO);
    }

    @Test
    void shouldLeaveAddressSameAsPropertyAsYesWhenCorrespondenceAddressConfirmationIsYes() {
        testParty.setAddressSameAsProperty(VerticalYesNo.YES);

        final PossessionClaimResponse response = buildResponse(
            Party.builder().build(),
            DefendantResponses.builder().correspondenceAddressConfirmation(VerticalYesNo.YES).build()
        );

        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE);

        assertThat(testParty.getAddressSameAsProperty()).isEqualTo(VerticalYesNo.YES);
    }

    @Test
    void shouldLeaveAddressSameAsPropertyAsNoWhenClaimantTypedAddressAndCorrespondenceAddressConfirmationIsYes() {
        testParty.setAddressSameAsProperty(VerticalYesNo.NO);

        final PossessionClaimResponse response = buildResponse(
            Party.builder().build(),
            DefendantResponses.builder().correspondenceAddressConfirmation(VerticalYesNo.YES).build()
        );

        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE);

        assertThat(testParty.getAddressSameAsProperty()).isEqualTo(VerticalYesNo.NO);
    }

    @Test
    void shouldLeaveAddressSameAsPropertyUnchangedWhenCorrespondenceAddressConfirmationIsAbsent() {
        testParty.setAddressSameAsProperty(VerticalYesNo.YES);

        final PossessionClaimResponse response = buildResponse(
            Party.builder().build(),
            DefendantResponses.builder().build()
        );

        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE);

        assertThat(testParty.getAddressSameAsProperty()).isEqualTo(VerticalYesNo.YES);
    }

    @Test
    void shouldSaveTextMessageNumberWhenOptedInToText() {
        // Given
        final PossessionClaimResponse response = buildResponse(
            Party.builder()
                .phoneNumber("07123456789")
                .textMessageNumber("07700900982")
                .build(),
            DefendantResponses.builder()
                .contactByPhone(VerticalYesNo.YES)
                .contactByText(VerticalYesNo.YES)
                .build()
        );

        // When
        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE);

        // Then
        assertThat(testParty.getTextMessageNumber()).isEqualTo("07700900982");
        assertThat(testParty.getContactPreferences().getContactByText()).isEqualTo(VerticalYesNo.YES);
    }

    @Test
    void shouldSavePcqId() {
        // Given
        final PossessionClaimResponse response = buildResponse(
            Party.builder()
                .pcqId("f1d2c3b4-a596-4877-9d1e-2b3c4d5e6f70")
                .build(),
            DefendantResponses.builder()
                .contactByEmail(VerticalYesNo.YES)
                .build()
        );

        // When
        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE);

        // Then
        assertThat(testParty.getPcqId()).isEqualTo("f1d2c3b4-a596-4877-9d1e-2b3c4d5e6f70");
    }

    @Test
    void shouldClearTextMessageNumberWhenTextAnswerIsNo() {
        // Given a party that already has a stored mobile number
        testParty.setTextMessageNumber("07700900982");

        final PossessionClaimResponse response = buildResponse(
            Party.builder().phoneNumber("07123456789").build(),
            DefendantResponses.builder()
                .contactByPhone(VerticalYesNo.YES)
                .contactByText(VerticalYesNo.NO)
                .build()
        );

        // When
        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE);

        // Then
        assertThat(testParty.getTextMessageNumber()).isNull();
    }

    @Test
    void shouldNotClearExistingPcqIdWhenResponseOmitsIt() {
        // Given
        testParty.setPcqId("f1d2c3b4-a596-4877-9d1e-2b3c4d5e6f70");

        final PossessionClaimResponse response = buildResponse(
            Party.builder()
                .emailAddress("defendant@example.com")
                .build(),
            DefendantResponses.builder()
                .contactByEmail(VerticalYesNo.YES)
                .build()
        );

        // When
        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE);

        // Then
        assertThat(testParty.getPcqId()).isEqualTo("f1d2c3b4-a596-4877-9d1e-2b3c4d5e6f70");
    }

    @Test
    void shouldClearTextMessageNumberWhenTelephoneChangedToNo() {
        // Given a party that already has a stored mobile number
        testParty.setTextMessageNumber("07700900982");

        // Telephone is now No, which also disables text messaging
        final PossessionClaimResponse response = buildResponse(
            Party.builder().build(),
            DefendantResponses.builder()
                .contactByPhone(VerticalYesNo.NO)
                .contactByText(VerticalYesNo.YES)
                .build()
        );

        // When
        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE);

        // Then
        assertThat(testParty.getTextMessageNumber()).isNull();
    }

    @Test
    void shouldNotWriteBackTextMessageNumberWhenTelephoneIsNo() {
        // Given a party that already has a stored mobile number
        testParty.setTextMessageNumber("07700900982");

        // Telephone is No (which disables text), but the payload still carries a mobile number
        // alongside contactByText Yes. The number must stay cleared and not be written back.
        final PossessionClaimResponse response = buildResponse(
            Party.builder()
                .textMessageNumber("07700900982")
                .build(),
            DefendantResponses.builder()
                .contactByPhone(VerticalYesNo.NO)
                .contactByText(VerticalYesNo.YES)
                .build()
        );

        // When
        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE);

        // Then
        assertThat(testParty.getTextMessageNumber()).isNull();
    }

    @Test
    void saveDraftDataForParty_WithPartyId() {
        // Given
        PossessionClaimResponse response = buildResponse(
            Party.builder()
                .phoneNumber("07123456789")
                .emailAddress("defendant@example.com")
                .address(TEST_ADDRESS)
                .build(),
            DefendantResponses.builder()
                .contactByEmail(VerticalYesNo.YES)
                .contactByPost(VerticalYesNo.NO)
                .contactByPhone(VerticalYesNo.YES)
                .contactByText(VerticalYesNo.YES)
                .propertyAddressConfirmation(VerticalYesNo.YES)
                .build()
        );

        AddressEntity addressEntity = new AddressEntity();

        when(modelMapper.map(TEST_ADDRESS, AddressEntity.class)).thenReturn(addressEntity);

        // When
        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE);

        // Then
        assertThat(testParty.getPhoneNumber()).isEqualTo("07123456789");
        assertThat(testParty.getEmailAddress()).isEqualTo("defendant@example.com");
        assertThat(testParty.getAddress()).isEqualTo(addressEntity);

        ContactPreferencesEntity savedPrefs = testParty.getContactPreferences();
        assertThat(savedPrefs.getContactByPhone()).isEqualTo(VerticalYesNo.YES);
        assertThat(savedPrefs.getContactByText()).isEqualTo(VerticalYesNo.YES);
        assertThat(savedPrefs.getContactByEmail()).isEqualTo(VerticalYesNo.YES);
        assertThat(savedPrefs.getContactByPost()).isEqualTo(VerticalYesNo.NO);
    }

    @Test
    void saveDraftDataForParty_WithPartyIdAndDateOfBirth() {
        // Given
        LocalDate dob = LocalDate.now();
        PossessionClaimResponse response = buildResponse(
            Party.builder()
                .phoneNumber("07123456789")
                .emailAddress("defendant@example.com")
                .address(TEST_ADDRESS)
                .build(),
            DefendantResponses.builder()
                .contactByEmail(VerticalYesNo.YES)
                .contactByPost(VerticalYesNo.NO)
                .contactByPhone(VerticalYesNo.YES)
                .contactByText(VerticalYesNo.YES)
                .dateOfBirth(dob)
                .propertyAddressConfirmation(VerticalYesNo.YES)
                .build()
        );

        AddressEntity addressEntity = new AddressEntity();
        when(modelMapper.map(TEST_ADDRESS, AddressEntity.class)).thenReturn(addressEntity);

        // When
        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE);

        // Then
        assertThat(testParty.getPhoneNumber()).isEqualTo("07123456789");
        assertThat(testParty.getEmailAddress()).isEqualTo("defendant@example.com");
        assertThat(testParty.getAddress()).isEqualTo(addressEntity);
        assertThat(testParty.getDateOfBirth()).isEqualTo(dob);

        ContactPreferencesEntity savedPrefs = testParty.getContactPreferences();
        assertThat(savedPrefs.getContactByPhone()).isEqualTo(VerticalYesNo.YES);
        assertThat(savedPrefs.getContactByText()).isEqualTo(VerticalYesNo.YES);
        assertThat(savedPrefs.getContactByEmail()).isEqualTo(VerticalYesNo.YES);
        assertThat(savedPrefs.getContactByPost()).isEqualTo(VerticalYesNo.NO);
    }

    @Test
    void shouldSaveDefendantFlagsAgainstParty() {
        // Given
        Flags defendantFlags = Flags.builder().partyName("Jack Smith").roleOnCase("Defendant").build();
        PossessionClaimResponse response = buildResponse(
            Party.builder().build(),
            DefendantResponses.builder().contactByEmail(VerticalYesNo.YES).build()
        ).toBuilder()
            .defendantFlags(defendantFlags)
            .build();

        // When
        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE);

        // Then
        verify(caseFlagService).saveReasonableAdjustmentFlags(testParty, defendantFlags, CASE_REFERENCE);
    }

    @Test
    void shouldKeepExistingPostPhoneAndTextPreferencesOnLegalRepSubmit() {
        // Given a defendant who previously opted out of post and into phone and text
        testParty.setTextMessageNumber("07700900982");
        testParty.setContactPreferences(ContactPreferencesEntity.builder()
            .contactByEmail(VerticalYesNo.NO)
            .contactByPost(VerticalYesNo.NO)
            .contactByPhone(VerticalYesNo.YES)
            .contactByText(VerticalYesNo.YES)
            .build());

        // The legal rep journey only asks about email
        final PossessionClaimResponse response = buildResponse(
            Party.builder().emailAddress("defendant@example.com").build(),
            DefendantResponses.builder().contactByEmail(VerticalYesNo.YES).build()
        );

        // When
        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE, JourneyType.LEGAL_REPRESENTATIVE);

        // Then
        ContactPreferencesEntity preferences = testParty.getContactPreferences();
        assertThat(preferences.getContactByEmail()).isEqualTo(VerticalYesNo.YES);
        assertThat(preferences.getContactByPost()).isEqualTo(VerticalYesNo.NO);
        assertThat(preferences.getContactByPhone()).isEqualTo(VerticalYesNo.YES);
        assertThat(preferences.getContactByText()).isEqualTo(VerticalYesNo.YES);
        assertThat(testParty.getTextMessageNumber()).isEqualTo("07700900982");
    }

    @Test
    void shouldOnlySetEmailPreferenceOnLegalRepSubmitWithoutExistingPreferences() {
        // Given
        final PossessionClaimResponse response = buildResponse(
            Party.builder().build(),
            DefendantResponses.builder().contactByEmail(VerticalYesNo.NO).build()
        );

        // When
        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE, JourneyType.LEGAL_REPRESENTATIVE);

        // Then
        ContactPreferencesEntity preferences = testParty.getContactPreferences();
        assertThat(preferences.getContactByEmail()).isEqualTo(VerticalYesNo.NO);
        assertThat(preferences.getContactByPost()).isNull();
        assertThat(preferences.getContactByPhone()).isNull();
        assertThat(preferences.getContactByText()).isNull();
    }

    @Test
    void shouldOverwritePostPhoneAndTextPreferencesOnCitizenSubmit() {
        // Given
        testParty.setTextMessageNumber("07700900982");
        testParty.setContactPreferences(ContactPreferencesEntity.builder()
            .contactByPost(VerticalYesNo.NO)
            .contactByPhone(VerticalYesNo.YES)
            .contactByText(VerticalYesNo.YES)
            .build());

        final PossessionClaimResponse response = buildResponse(
            Party.builder().build(),
            DefendantResponses.builder()
                .contactByEmail(VerticalYesNo.YES)
                .contactByPost(VerticalYesNo.YES)
                .contactByPhone(VerticalYesNo.NO)
                .build()
        );

        // When
        underTest.saveDraftDataForParty(response, testParty, CASE_REFERENCE, JourneyType.CITIZEN);

        // Then
        ContactPreferencesEntity preferences = testParty.getContactPreferences();
        assertThat(preferences.getContactByPost()).isEqualTo(VerticalYesNo.YES);
        assertThat(preferences.getContactByPhone()).isEqualTo(VerticalYesNo.NO);
        assertThat(testParty.getTextMessageNumber()).isNull();
    }

    private PossessionClaimResponse buildResponse(Party party, DefendantResponses defendantResponses) {
        return PossessionClaimResponse.builder()
            .defendantContactDetails(DefendantContactDetails.builder().party(party).build())
            .defendantResponses(defendantResponses)
            .build();
    }
}
