package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.api.Field;
import uk.gov.hmcts.ccd.sdk.api.FieldCollection;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@SuppressWarnings({"unchecked", "rawtypes"})
class PageFieldIndexTest {

    @Test
    void shouldMapEachPageToTheKeysOnlyItAsksFor() {
        // Given: unwrapped fields are flat, prefixed ids; a complex field is listed under its own name
        FieldCollection fieldCollection = FieldCollection.builder()
            .fields(List.of(
                Field.builder().id("claimantContactPhoneNumber").page("contactPreferences"),
                Field.builder().id("tenancy_TypeOfTenancyLicence").page("tenancyLicenceDetails"),
                Field.builder().id("additionalReasonsForPossession").page("additionalReasonsForPossession"),
                Field.builder().id("legislativeCountry").page("contactPreferences"),
                Field.builder().id("legislativeCountry").page("tenancyLicenceDetails")))
            .build();

        // When
        Map<String, Set<String>> ownedByPage = PageFieldIndex.ownedByPage(fieldCollection);

        // Then
        assertThat(ownedByPage).containsOnly(
            Map.entry("contactPreferences", Set.of("claimantContactPhoneNumber")),
            Map.entry("tenancyLicenceDetails", Set.of("tenancy_TypeOfTenancyLicence")),
            Map.entry("additionalReasonsForPossession", Set.of("additionalReasonsForPossession")));
    }

    @Test
    void shouldCountAKeyOnTheSamePageTwiceAsOnePage() {
        FieldCollection fieldCollection = FieldCollection.builder()
            .fields(List.of(
                Field.builder().id("a").page("p"),
                Field.builder().id("a").page("p")))
            .build();

        assertThat(PageFieldIndex.ownedByPage(fieldCollection)).containsOnly(Map.entry("p", Set.of("a")));
    }

    @Test
    void shouldIgnoreFieldsWithoutAPage() {
        FieldCollection fieldCollection = FieldCollection.builder()
            .fields(List.of(Field.builder().id("a")))
            .build();

        assertThat(PageFieldIndex.ownedByPage(fieldCollection)).isEmpty();
    }

    @Test
    void shouldReturnNothingWithoutAFieldCollection() {
        assertThat(PageFieldIndex.ownedByPage(null)).isEmpty();
    }
}
