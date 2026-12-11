package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.EligibilityResult;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.EligibilityStatus;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.postcodecourt.service.EligibilityService;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenPropertyCheckService.LEGISLATIVE_COUNTRY_REQUIRED;
import static uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenPropertyCheckService.POSTCODE_NOT_ASSIGNED_TO_COURT;
import static uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenPropertyCheckService.PROPERTY_NOT_IN_ENGLAND_OR_WALES;

@ExtendWith(MockitoExtension.class)
class CitizenPropertyCheckServiceTest {

    private static final String POSTCODE = "SW1A 1AA";

    @Mock
    private EligibilityService eligibilityService;

    private CitizenPropertyCheckService underTest;

    @BeforeEach
    void setUp() {
        underTest = new CitizenPropertyCheckService(eligibilityService);
    }

    @Test
    void shouldAcceptAnEnglishPropertyAndGiveItsCountry() {
        eligibility(null, EligibilityStatus.ELIGIBLE, LegislativeCountry.ENGLAND);

        assertThat(underTest.checkPostcode(POSTCODE, null))
            .isEqualTo(CitizenPropertyCheck.accepted(LegislativeCountry.ENGLAND));
    }

    @Test
    void shouldAcceptAWelshPropertyAndGiveItsCountry() {
        eligibility(null, EligibilityStatus.ELIGIBLE, LegislativeCountry.WALES);

        assertThat(underTest.checkPostcode(POSTCODE, null))
            .isEqualTo(CitizenPropertyCheck.accepted(LegislativeCountry.WALES));
    }

    @ParameterizedTest
    @EnumSource(value = LegislativeCountry.class, names = {"ENGLAND", "WALES"})
    void shouldAcceptAPropertyWhoseCourtIsNotInThePilot(LegislativeCountry country) {
        eligibility(null, EligibilityStatus.NOT_ELIGIBLE, country);

        assertThat(underTest.checkPostcode(POSTCODE, null)).isEqualTo(CitizenPropertyCheck.accepted(country));
    }

    @ParameterizedTest
    @EnumSource(value = LegislativeCountry.class, names = {"SCOTLAND", "NORTHERN_IRELAND", "ISLE_OF_MAN",
        "CHANNEL_ISLANDS"})
    void shouldRefuseAPropertyOutsideEnglandAndWales(LegislativeCountry country) {
        eligibility(null, EligibilityStatus.ELIGIBLE, country);

        assertThat(underTest.checkPostcode(POSTCODE, null).refusal()).isEqualTo(PROPERTY_NOT_IN_ENGLAND_OR_WALES);
    }

    @Test
    void shouldRefuseAPostcodeWithNoCourt() {
        eligibility(null, EligibilityStatus.NO_MATCH_FOUND, null);

        assertThat(underTest.checkPostcode(POSTCODE, null).refusal()).isEqualTo(POSTCODE_NOT_ASSIGNED_TO_COURT);
    }

    @ParameterizedTest
    @EnumSource(value = EligibilityStatus.class, names = {"NO_MATCH_FOUND", "MULTIPLE_MATCHES_FOUND"})
    void shouldLogTheOutwardCodeAndStatusOfAPostcodeWithNoCourtButNotTheFullPostcode(EligibilityStatus status) {
        Logger serviceLogger = (Logger) LoggerFactory.getLogger(CitizenPropertyCheckService.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        serviceLogger.addAppender(appender);
        try {
            eligibility(null, status, null);

            underTest.checkPostcode(POSTCODE, null);

            assertThat(appender.list).singleElement().satisfies(event -> {
                assertThat(event.getLevel()).isEqualTo(Level.WARN);
                assertThat(event.getFormattedMessage()).contains("SW1A").contains(status.name())
                    .doesNotContain(POSTCODE).doesNotContain("1AA");
            });
        } finally {
            serviceLogger.detachAppender(appender);
        }
    }

    @ParameterizedTest
    @CsvSource({"SW1A 1AA, SW1A", "sw1a1aa, SW1A", "LE3 0AA, LE3", " le30aa , LE3", "LE3, LE3"})
    void shouldDeriveTheOutwardCodeWithOrWithoutASpace(String postcode, String expected) {
        assertThat(CitizenPropertyCheckService.outwardCode(postcode)).isEqualTo(expected);
    }

    @Test
    void shouldCarryTheCountriesOfACrossBorderPostcodeWhenOneMustBeChosen() {
        crossBorder(LegislativeCountry.ENGLAND, LegislativeCountry.WALES);

        assertThat(underTest.checkPostcode(POSTCODE, null).postcodeCountries())
            .containsExactly(LegislativeCountry.ENGLAND, LegislativeCountry.WALES);
    }

    @Test
    void shouldAskForTheCountryOfACrossBorderPostcode() {
        crossBorder(LegislativeCountry.ENGLAND, LegislativeCountry.WALES);

        assertThat(underTest.checkPostcode(POSTCODE, null).refusal()).isEqualTo(LEGISLATIVE_COUNTRY_REQUIRED);
    }

    @ParameterizedTest
    @EnumSource(value = LegislativeCountry.class, names = {"ENGLAND", "WALES"})
    void shouldCheckACrossBorderPropertyAgainstTheCourtOfTheChosenCountry(LegislativeCountry chosen) {
        crossBorder(LegislativeCountry.ENGLAND, LegislativeCountry.WALES);
        eligibility(chosen, EligibilityStatus.ELIGIBLE, chosen);

        assertThat(underTest.checkPostcode(POSTCODE, chosen)).isEqualTo(CitizenPropertyCheck.accepted(chosen));
    }

    @Test
    void shouldRefuseACrossBorderPropertyChosenAsACountryThePostcodeIsNotIn() {
        crossBorder(LegislativeCountry.ENGLAND, LegislativeCountry.SCOTLAND);

        assertThat(underTest.checkPostcode(POSTCODE, LegislativeCountry.WALES).refusal())
            .isEqualTo(PROPERTY_NOT_IN_ENGLAND_OR_WALES);
        assertThat(underTest.checkPostcode(POSTCODE, LegislativeCountry.SCOTLAND).refusal())
            .isEqualTo(PROPERTY_NOT_IN_ENGLAND_OR_WALES);
    }

    @Test
    void shouldRefuseACrossBorderPostcodeOutsideEnglandAndWales() {
        crossBorder(LegislativeCountry.SCOTLAND, LegislativeCountry.NORTHERN_IRELAND);

        assertThat(underTest.checkPostcode(POSTCODE, null).refusal()).isEqualTo(PROPERTY_NOT_IN_ENGLAND_OR_WALES);
    }

    private void eligibility(LegislativeCountry provided, EligibilityStatus status, LegislativeCountry country) {
        when(eligibilityService.checkEligibility(POSTCODE, provided)).thenReturn(
            EligibilityResult.builder().status(status).legislativeCountry(country).build());
    }

    private void crossBorder(LegislativeCountry... countries) {
        when(eligibilityService.checkEligibility(POSTCODE, null)).thenReturn(
            EligibilityResult.builder()
                .status(EligibilityStatus.LEGISLATIVE_COUNTRY_REQUIRED)
                .legislativeCountries(List.of(countries))
                .build());
    }

}
