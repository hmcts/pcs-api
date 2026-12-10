package uk.gov.hmcts.reform.pcs.location.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CourtVenueTest {

    @Test
    void shouldCaseTheCourtNameAsItsSiteNameWhereTheyAreTheSameName() {
        CourtVenue venue = venue(
            "Huddersfield County Court and Family Court", "Huddersfield County Court And Family Court", "Huddersfield");

        assertThat(venue.displayName()).isEqualTo("Huddersfield County Court and Family Court");
    }

    @Test
    void shouldKeepTheCourtNameWhereTheSiteHasAnotherName() {
        CourtVenue venue = venue("Telford Justice Centre", "Telford County Court", "Telford");

        assertThat(venue.displayName()).isEqualTo("Telford County Court");
    }

    @Test
    void shouldUseTheVenueNameWithoutACourtName() {
        CourtVenue venue = venue("Bradford Combined Court Centre", " ", "Bradford");

        assertThat(venue.displayName()).isEqualTo("Bradford");
    }

    private static CourtVenue venue(String siteName, String courtName, String venueName) {
        return new CourtVenue(
            null, null, siteName, null, null, null, null, null, null, null,
            null, null, null, null, null, null, null, null, null, null,
            courtName, venueName, null, null, null, null, null, null, null, null,
            null, null, null, null, null, null, null, null
        );
    }
}
