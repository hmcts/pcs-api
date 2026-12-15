package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.api.DisplayContext;
import uk.gov.hmcts.ccd.sdk.api.Field;
import uk.gov.hmcts.ccd.sdk.api.FieldCollection;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@SuppressWarnings({"unchecked", "rawtypes"})
class EventPagesTest {

    @Test
    void shouldMapEachPageToTheKeysOnlyItAsksFor() {
        // Given: unwrapped fields are flat, prefixed ids; a complex field is listed under its own name
        FieldCollection fieldCollection = FieldCollection.builder()
            .fields(List.of(
                Field.builder().id("claimantContactPhoneNumber").page("contactPreferences"),
                Field.builder().id("tenancy_TypeOfTenancyLicence").page("tenancyLicenceDetails"),
                Field.builder().id("additionalReasonsForPossession").page("additionalReasons"),
                Field.builder().id("legislativeCountry").page("contactPreferences"),
                Field.builder().id("legislativeCountry").page("tenancyLicenceDetails"),
                Field.builder().id("noPage")))
            .build();

        // When
        EventPages pages = EventPages.from(fieldCollection);

        // Then
        assertThat(pages.ownedKeys("contactPreferences")).containsExactly("claimantContactPhoneNumber");
        assertThat(pages.ownedKeys("tenancyLicenceDetails")).containsExactly("tenancy_TypeOfTenancyLicence");
        assertThat(pages.ownedKeys("additionalReasons")).containsExactly("additionalReasonsForPossession");
        assertThat(pages.ownedKeys("missing")).isEmpty();
        assertThat(pages.ownedKeys(null)).isEmpty();
    }

    @Test
    void shouldReadShowConditionsFromTheFieldCollection() throws Exception {
        // Given
        FieldCollection fieldCollection = FieldCollection.builder()
            .fields(List.of(Field.builder().id("documents").page("upload")))
            .pageShowConditions(Map.of("upload", "wantToUpload=\"YES\""))
            .build();
        EventPages pages = EventPages.from(fieldCollection);

        // Then
        assertThat(pages.hiddenPages(new ObjectMapper().readTree("{\"wantToUpload\":\"NO\"}"), Set.of()))
            .containsExactly("upload");
        assertThat(pages.hiddenPages(new ObjectMapper().readTree("{\"wantToUpload\":\"YES\"}"), Set.of())).isEmpty();
    }

    @Test
    void shouldNeverReportTheExcludedPageAsHidden() throws Exception {
        EventPages pages = new EventPages(Map.of(), Map.of("upload", "wantToUpload=\"YES\""));

        assertThat(pages.hiddenPages(new ObjectMapper().readTree("{}"), Set.of("upload"))).isEmpty();
    }

    @Test
    void shouldKeepKeysThatOtherPagesConditionsDependOn() {
        // Given: showRentSectionPage belongs to a page that can be hidden, but decides whether another page shows
        EventPages pages = new EventPages(
            Map.of("noArrears", Set.of("showRentSectionPage", "reasons"), "rent", Set.of("rentAmount")),
            Map.of("noArrears", "claimDueToRentArrears=\"No\"", "rent", "showRentSectionPage=\"Yes\""));

        // Then
        assertThat(pages.answerKeysOf(Set.of("noArrears"))).containsExactly("reasons");
    }

    @Test
    void shouldFindPagesThatOwnKeys() {
        EventPages pages = new EventPages(
            Map.of("a", Set.of("k1"), "b", Set.of("k2"), "c", Set.of("k1", "k3")), Map.of());

        assertThat(pages.pagesOwning(Set.of("k1"), "a")).containsExactly("c");
    }

    @Test
    void shouldBeEmptyWithoutAFieldCollection() {
        assertThat(EventPages.from(null).ownedKeys("anything")).isEmpty();
    }

    @Test
    void shouldOnlyTreatEditableFieldsAsAPagesOwn() {
        // Given: routing flags are read-only or never shown, which Manage Case leaves out of a payload
        FieldCollection fieldCollection = FieldCollection.builder()
            .fields(List.of(
                Field.builder().id("reasons").page("p").context(DisplayContext.Optional),
                Field.builder().id("mandatoryAnswer").page("p").context(DisplayContext.Mandatory),
                Field.builder().id("details").page("p").context(DisplayContext.Complex),
                Field.builder().id("showRentSectionPage").page("p").context(DisplayContext.ReadOnly),
                Field.builder().id("hiddenOptional").page("p").context(DisplayContext.Optional)
                    .showCondition(ShowConditions.NEVER_SHOW)))
            .build();

        // When
        EventPages pages = EventPages.from(fieldCollection);

        // Then
        assertThat(pages.ownedKeys("p")).containsExactlyInAnyOrder("reasons", "mandatoryAnswer", "details");
    }

}
