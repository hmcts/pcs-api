package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanValueParser.Frequency;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanValueParser.PersonName;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ScanValueParserTest {

    @Test
    void shouldSplitAMultiLineAddressAndPickOutThePostcode() {
        // When
        AddressUK address = ScanValueParser.address("14 Acacia Avenue\nChorlton\nManchester\nm145tb").orElseThrow();

        // Then
        assertThat(address.getAddressLine1()).isEqualTo("14 Acacia Avenue");
        assertThat(address.getAddressLine2()).isEqualTo("Chorlton");
        assertThat(address.getPostTown()).isEqualTo("Manchester");
        assertThat(address.getPostCode()).isEqualTo("M14 5TB");
    }

    @Test
    void shouldReadACommaSeparatedAddress() {
        // When
        AddressUK address = ScanValueParser.address("Flat 2, 9 High Street, Leeds, LS1 4AB").orElseThrow();

        // Then
        assertThat(address.getAddressLine1()).isEqualTo("Flat 2");
        assertThat(address.getAddressLine2()).isEqualTo("9 High Street");
        assertThat(address.getPostTown()).isEqualTo("Leeds");
        assertThat(address.getPostCode()).isEqualTo("LS1 4AB");
    }

    @ParameterizedTest
    @CsvSource({
        "1 March 2019, 2019-03-01",
        "1st March 2019, 2019-03-01",
        "01/03/2019, 2019-03-01",
        "1/3/19, 2019-03-01",
        "on 12 Dec 2020, 2020-12-12",
        "2018-07-04, 2018-07-04",
        "31.01.2017, 2017-01-31"
    })
    void shouldReadDatesWrittenInCommonWays(String text, LocalDate expected) {
        assertThat(ScanValueParser.date(text)).contains(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "sometime in 2019", "31/02/2019"})
    void shouldNotReadAnInvalidDate(String text) {
        assertThat(ScanValueParser.date(text)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "£120.50|120.50",
        "£1,445.00|1445.00",
        "GBP 80|80.00",
        "£ 95.5 per week|95.50",
        "£ 650.00|650.00",
        "650|650.00",
        "1,250.50|1250.50",
        "'£21.37 per day.'|21.37",
        "'£ 17.21\nper day.'|17.21"
    })
    void shouldReadMoney(String text, BigDecimal expected) {
        assertThat(ScanValueParser.money(text)).contains(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"£1 250", "£12 50.00", "1250.555", "£1,250.505", "£650.00 per 4 weeks", "12,34"})
    void shouldNotReadMoneyFromAnAmbiguousValue(String text) {
        assertThat(ScanValueParser.money(text)).isEmpty();
    }

    @Test
    void shouldNotReadMoneyFromTextWithNoAmount() {
        assertThat(ScanValueParser.money("nil")).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({
        "week, WEEKLY",
        "Weekly, WEEKLY",
        "fortnight, FORTNIGHTLY",
        "month, MONTHLY",
        "Monthly, MONTHLY",
        "':unselected: week :unselected: fortnight :selected: month', MONTHLY",
        "'and is payable each :selected: ✔ week :unselected: fortnight', WEEKLY"
    })
    void shouldReadTheFrequencyOfTheTickedOption(String text, RentPaymentFrequency expected) {
        assertThat(ScanValueParser.frequency(text)).map(Frequency::frequency).contains(expected);
    }

    @Test
    void shouldReadOtherWithItsDescription() {
        // When
        Frequency frequency = ScanValueParser.frequency(":selected: other - every 4 weeks").orElseThrow();
        Frequency plain = ScanValueParser.frequency("other").orElseThrow();

        // Then
        assertThat(frequency.frequency()).isEqualTo(RentPaymentFrequency.OTHER);
        assertThat(frequency.otherDescription()).isEqualTo("every 4 weeks");
        assertThat(plain.otherDescription()).isNull();
        assertThat(ScanValueParser.frequency(":selected: other (please specify)").orElseThrow().otherDescription())
            .isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        ":unselected: weekly :selected: monthly :selected: fortnight",
        ":unselected: week :unselected: month",
        ":selected: week :selected: month",
        "£500", "N/A", "every 4 weeks", "", "  "
    })
    void shouldNotReadAFrequencyWhenNoSingleOptionIsTickedOrTheTextIsNoise(String text) {
        assertThat(ScanValueParser.frequency(text)).isEmpty();
    }

    @Test
    void shouldLetTheOptionThatIsTickedDecideNotTheOrderOfTheOptions() {
        assertThat(ScanValueParser.frequency(":unselected: weekly :selected: monthly"))
            .map(Frequency::frequency).contains(RentPaymentFrequency.MONTHLY);
    }

    @Test
    void shouldReadTheOptionsThatAreSelected() {
        assertThat(ScanValueParser.selectedOptions(":selected: week :unselected: fortnight :selected: month"))
            .containsExactly("week", "month");
    }

    @Test
    void shouldReadEightDigitAndSpacedDates() {
        assertThat(ScanValueParser.date("01032019")).contains(LocalDate.of(2019, 3, 1));
        assertThat(ScanValueParser.date("01 03 2019")).contains(LocalDate.of(2019, 3, 1));
    }

    @Test
    void shouldKeepTheBoxesPositionalWhenTheFirstLineBoxIsBlank() {
        // When
        AddressUK address = ScanValueParser.address(ScanValueParser.addressBoxes("", "Flat 2", "Leeds", "", "LS1 4AB"))
            .orElseThrow();

        // Then
        assertThat(address.getAddressLine1()).isEqualTo("Flat 2");
        assertThat(address.getAddressLine2()).isNull();
        assertThat(address.getPostTown()).isEqualTo("Leeds");
        assertThat(address.getCounty()).isNull();
        assertThat(address.getPostCode()).isEqualTo("LS1 4AB");
        assertThat(ScanValueParser.hasBlankFirstLineBox(
            ScanValueParser.addressBoxes("", "Flat 2", "Leeds", "", "LS1 4AB"))).isTrue();
    }

    @Test
    void shouldKeepATownAndPostcodeInTheirBoxesWhenBothAddressLinesAreBlank() {
        // When
        AddressUK address = ScanValueParser.address(ScanValueParser.addressBoxes("", "", "Leeds", "", "LS14AB"))
            .orElseThrow();

        // Then
        assertThat(address.getAddressLine1()).isNull();
        assertThat(address.getPostTown()).isEqualTo("Leeds");
        assertThat(address.getPostCode()).isEqualTo("LS1 4AB");
    }

    @Test
    void shouldNotFlagAFirstLineThatIsFilledIn() {
        assertThat(ScanValueParser.hasBlankFirstLineBox(
            ScanValueParser.addressBoxes("14 Acacia Avenue", "Chorlton", "Manchester", "", "M219TB"))).isFalse();
        assertThat(ScanValueParser.hasBlankFirstLineBox("14 Acacia Avenue\nChorlton")).isFalse();
    }

    @Test
    void shouldReadTheBoxesOfAnAddressFormAsFirstLineSecondLineTownCountyAndPostcode() {
        // When
        AddressUK address = ScanValueParser.address(
            ScanValueParser.addressBoxes("14 Acacia Avenue", "Chorlton", "Manchester", "Greater Manchester", "M219TB"))
            .orElseThrow();

        // Then
        assertThat(address.getAddressLine1()).isEqualTo("14 Acacia Avenue");
        assertThat(address.getAddressLine2()).isEqualTo("Chorlton");
        assertThat(address.getPostTown()).isEqualTo("Manchester");
        assertThat(address.getCounty()).isEqualTo("Greater Manchester");
        assertThat(address.getPostCode()).isEqualTo("M21 9TB");
    }

    @Test
    void shouldLeaveBlankBoxesOutOfTheAddress() {
        // When
        AddressUK address = ScanValueParser.address(
            ScanValueParser.addressBoxes("1 High Street", null, "Leeds", "", "LS1 4AB")).orElseThrow();

        // Then
        assertThat(address.getAddressLine2()).isNull();
        assertThat(address.getPostTown()).isEqualTo("Leeds");
        assertThat(address.getCounty()).isNull();
    }

    @Test
    void shouldNeverReadFreeTextAsAddressBoxesWhateverItsLineCount() {
        // When
        AddressUK address = ScanValueParser.address("1 High Street\nFlat 2\nLeeds\nWest Yorkshire\nLS1 4AB")
            .orElseThrow();

        // Then
        assertThat(address.getAddressLine1()).isEqualTo("1 High Street");
        assertThat(address.getPostTown()).isEqualTo("West Yorkshire");
        assertThat(address.getCounty()).isNull();
        assertThat(address.getPostCode()).isEqualTo("LS1 4AB");
    }

    @Test
    void shouldKeepALastNameWithASpaceWholeWhenItComesFromItsOwnBox() {
        // When
        List<PersonName> names = ScanValueParser.partyNames(
            ScanValueParser.partyLine("Maria", "Da Silva") + "\n" + ScanValueParser.partyLine("", "Okafor"));

        // Then
        assertThat(names).containsExactly(new PersonName("Maria", "Da Silva"), new PersonName(null, "Okafor"));
    }

    @Test
    void shouldSplitTextWithoutPartyLinesAsNames() {
        assertThat(ScanValueParser.partyNames("Ann Able and Bob Baker")).hasSize(2);
    }

    @Test
    void shouldCarryTheSurnameAcrossATitleThatStandsAlone() {
        assertThat(ScanValueParser.personNames("Mr and Mrs J Smith")).containsExactly(
            new PersonName(null, "Smith"), new PersonName("J", "Smith"));
    }

    @Test
    void shouldReadSurnameCommaForenameAsOnePerson() {
        assertThat(ScanValueParser.personNames("Smith, John")).containsExactly(new PersonName("John", "Smith"));
        assertThat(ScanValueParser.personNames("Smith, John and Jones, Jane")).containsExactly(
            new PersonName("John", "Smith"), new PersonName("Jane", "Jones"));
    }

    @Test
    void shouldNotSplitOnCommasBetweenWholeNames() {
        assertThat(ScanValueParser.personNames("John Smith, Jane Jones")).hasSize(1);
    }

    @Test
    void shouldNeverSplitTheNameOfAnOrganisation() {
        assertThat(ScanValueParser.personNames("Smith & Sons Lettings, Ltd"))
            .containsExactly(new PersonName(null, "Smith & Sons Lettings, Ltd"));
        assertThat(ScanValueParser.personNames("Greenfield Housing Association and Partners"))
            .containsExactly(new PersonName(null, "Greenfield Housing Association and Partners"));
    }

    @Test
    void shouldSplitPeopleOnAmpersandAndSemicolonAndNewLine() {
        assertThat(ScanValueParser.personNames("Ann Able & Bob Baker; Cy Dunn\nEve Fox")).hasSize(4);
    }

    @Test
    void shouldKeepAnInvalidPostcodeInThePostcodeBoxAndNeverInTheTown() {
        // When
        String boxes = ScanValueParser.addressBoxes("14 Acacia Avenue", "Chorlton", "Manchester", "", "M21 9T8");
        AddressUK address = ScanValueParser.address(boxes).orElseThrow();

        // Then
        assertThat(address.getPostTown()).isEqualTo("Manchester");
        assertThat(address.getPostCode()).isEqualTo("M21 9T8");
        assertThat(ScanValueParser.hasInvalidPostcodeBox(boxes)).isTrue();
        assertThat(ScanValueParser.hasInvalidPostcodeBox(
            ScanValueParser.addressBoxes("1 High Street", "", "Leeds", "", "LS1 4AB"))).isFalse();
    }


    @ParameterizedTest
    @CsvSource({
        "1/3/95, 1995-03-01",
        "1/3/25, 2025-03-01",
        "1/3/26, 2026-03-01",
        "1/3/27, 1927-03-01"
    })
    void shouldReadATwoDigitYearAsTheLatestPastDate(String text, LocalDate expected) {
        assertThat(ScanValueParser.date(text, LocalDate.of(2026, 12, 17))).contains(expected);
    }

    @ParameterizedTest
    @CsvSource({
        "1 Sep 2019, 2019-09-01",
        "1 Sept 2019, 2019-09-01",
        "1 SEPTEMBER 2019, 2019-09-01",
        "3 Jan 2020, 2020-01-03",
        "'September 3, 2018', 2018-09-03"
    })
    void shouldReadAbbreviatedMonthNamesIncludingSept(String text, LocalDate expected) {
        assertThat(ScanValueParser.date(text)).contains(expected);
    }

    @Test
    void shouldSplitSeveralDefendantsAndDropTitles() {
        // When
        List<PersonName> names = ScanValueParser.personNames("Mr John Smith and Mrs Jane A Smith & Sam O'Neil");

        // Then
        assertThat(names).containsExactly(
            new PersonName("John", "Smith"),
            new PersonName("Jane A", "Smith"),
            new PersonName("Sam", "O'Neil"));
    }

    @ParameterizedTest
    @CsvSource({
        "M219TB, M21 9TB",
        "M 13 .9PL, M13 9PL",
        "m20.2rn, M20 2RN",
        "SK4  4AB, SK4 4AB",
        "UB7 ODG, UB7 0DG",
        "UB7 0DG, UB7 0DG",
        "0X1 2AB, OX1 2AB",
        "W 3 6RS, W3 6RS",
        "CF116QX, CF11 6QX",
        "SW1A 1AA, SW1A 1AA",
        "LS1 4A0, LS1 4AO"
    })
    void shouldNormalisePostcodesByPosition(String written, String expected) {
        assertThat(ScanValueParser.postcode(written)).contains(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"SK4 GAB", "M3 4L2", "M21 9T8", "1234", "", "PROPERTY"})
    void shouldNotMakeAPostcodeOfWhatIsNotOne(String written) {
        assertThat(ScanValueParser.postcode(written)).isEmpty();
    }

    @Test
    void shouldKeepWhatWasWrittenInAPostcodeBoxThatIsNotAPostcode() {
        assertThat(ScanValueParser.tidyPostcode("SK4  GAB")).isEqualTo("SK4 GAB");
        assertThat(ScanValueParser.tidyPostcode("M 13 .9PL")).isEqualTo("M13 9PL");
        assertThat(ScanValueParser.tidyPostcode(null)).isEmpty();
    }

    @Test
    void shouldReadPostcodesOfBoxedAddressesWithStraySpacesAndDots() {
        // When
        AddressUK address = ScanValueParser.address(
            ScanValueParser.addressBoxes("Flat 2", "", "Manchester", "", "M 13 .9PL")).orElseThrow();

        // Then
        assertThat(address.getPostCode()).isEqualTo("M13 9PL");
    }

    @Test
    void shouldKeepEachPartysAddressAgainstTheNumberOfItsBlock() {
        // Given
        String text = ScanValueParser.partyAddressLine(1, ScanValueParser.addressBoxes(
            "41 High Street", "", "Leeds", "West Yorkshire", "LS6 2QR")) + "\n"
            + ScanValueParser.partyAddressLine(3, ScanValueParser.addressBoxes("9 Low Road", "Flat 1", "York", "",
                                                                                "YO1 7HH"));

        // When
        var addresses = ScanValueParser.partyAddresses(text);

        // Then
        assertThat(addresses).containsOnlyKeys(1, 3);
        assertThat(addresses.get(1).getAddressLine1()).isEqualTo("41 High Street");
        assertThat(addresses.get(3)).returns("Flat 1", AddressUK::getAddressLine2)
            .returns("YO1 7HH", AddressUK::getPostCode);
        assertThat(ScanValueParser.partyAddresses(null)).isEmpty();
        assertThat(ScanValueParser.partyAddresses("not an address")).isEmpty();
    }

    @Test
    void shouldTellTheSamePlaceWrittenTwoWaysFromADifferentOne() {
        // Given
        AddressUK boxes = AddressUK.builder().addressLine1("Flat 2, 17 Fictional Road").addressLine2("Ardwick")
            .postTown("Manchester").county("Greater Manchester").postCode("M13 9PL").build();
        AddressUK oneLine = ScanValueParser.address("flat 2, 17 fictional road, Ardwick, Manchester, M139PL")
            .orElseThrow();
        AddressUK elsewhere = AddressUK.builder().addressLine1("9 Sample Close").postTown("Stockport")
            .postCode("SK4 4AB").build();
        AddressUK otherFlat = AddressUK.builder().addressLine1("Flat 3, 17 Fictional Road").addressLine2("Ardwick")
            .postTown("Manchester").postCode("M13 9PL").build();

        // Then
        assertThat(ScanValueParser.sameAddress(boxes, oneLine)).isTrue();
        assertThat(ScanValueParser.sameAddress(boxes, elsewhere)).isFalse();
        assertThat(ScanValueParser.sameAddress(boxes, otherFlat)).isFalse();
        assertThat(ScanValueParser.sameAddress(boxes, null)).isFalse();
    }

    @Test
    void shouldReadAPersonsNameButNotAnOrganisationsOrALabel() {
        assertThat(ScanValueParser.looksLikePersonName("Harriet Quillfeather")).isTrue();
        assertThat(ScanValueParser.looksLikePersonName("Mary-Jane O’Neil")).isTrue();
        assertThat(ScanValueParser.looksLikePersonName("Okafor Solicitors LLP")).isFalse();
        assertThat(ScanValueParser.looksLikePersonName("Greenfield")).isFalse();
        assertThat(ScanValueParser.looksLikePersonName("14 High Street")).isFalse();
        assertThat(ScanValueParser.looksLikePersonName(null)).isFalse();
    }
}
