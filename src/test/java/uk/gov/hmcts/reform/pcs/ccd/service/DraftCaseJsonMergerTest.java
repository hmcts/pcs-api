package uk.gov.hmcts.reform.pcs.ccd.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.instancio.Instancio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimDraftDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.NoRentArrearsGroundsReasons;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class DraftCaseJsonMergerTest {

    private ObjectMapper objectMapper;

    private DraftCaseJsonMerger underTest;

    @BeforeEach
    void setUp() {
        // Use the real object mapper, (without the Mixin), to ensure that it is also configured correctly
        objectMapper = new JacksonConfiguration().draftCaseDataObjectMapper();
        objectMapper.addMixIn(PCSCase.class, null);
        objectMapper.addMixIn(ClaimDraftDetails.class, null);

        underTest = new DraftCaseJsonMerger(objectMapper);
    }

    @Test
    void shouldKeepExistingFieldsWhenMerging() throws JsonProcessingException {
        // Given
        PCSCase existingCaseData = Instancio.create(PCSCase.class);
        existingCaseData.setDashboardData(null);
        existingCaseData.setApplicationWithClaim(VerticalYesNo.NO);
        String baseJson = objectMapper.writeValueAsString(existingCaseData);

        DynamicStringList claimantTypeList = createClaimantTypeList();

        IntroductoryDemotedOtherGroundsForPossession introductoryDemotedOtherGroundsForPossession =
            IntroductoryDemotedOtherGroundsForPossession.builder()
                .otherGroundDescription("some other ground description")
                .build();

        PCSCase patchCaseData = PCSCase.builder()
            .introductoryDemotedOrOtherGroundsForPossession(introductoryDemotedOtherGroundsForPossession)
            .applicationWithClaim(VerticalYesNo.YES)
            .claimantType(claimantTypeList)
            .noRentArrearsGroundsReasons(NoRentArrearsGroundsReasons.builder()
                                                .holidayLet("some holiday let details")
                                                .build())
            .build();

        String patchJson = objectMapper.writeValueAsString(patchCaseData);

        // When
        String mergedJson = underTest.mergeJson(baseJson, patchJson);

        // Then
        PCSCase mergedCaseData = objectMapper.readValue(mergedJson, PCSCase.class);

        assertThat(mergedCaseData)
            .usingRecursiveComparison()
            .ignoringFields("introductoryDemotedOrOtherGroundsForPossession.otherGroundDescription",
                            "applicationWithClaim",
                            "claimantType",
                            "noRentArrearsGroundsReasons.holidayLet",
                            "rentArrearsGroundsReasons.otherGround",
                            "waysToPay",
                            "caseLinks",
                            "caseFlags",
                            "genApps",
                            "claimGroundSummaries",
                            "parties",
                            "partySupport",
                            "supportReviewFlags",
                            "allClaimants",
                            "allDefendants",
                            "allLinkedDefendants",
                            "allUnderlesseeOrMortgagees",
                            "allLitigationFriends",
                            "possessionClaimResponse",
                            "citizenPossessionClaim.otherInformation.supportFlags",
                            "enforcementOrder.rawWarrantDetails.vulnerableAdultsChildren",
                            "xuiGenAppRequest",
                            "documentAmendDetails",
                            "enterGenAppRequest",
                            "casePartiesTab",
                            "caseDetailsTab",
                            "summaryTab",
                            "caseBundles",
                            "defendantPaperResponse")
            .isEqualTo(existingCaseData);

        assertThat(mergedCaseData.getIntroductoryDemotedOrOtherGroundsForPossession()
                        .getOtherGroundDescription()).isEqualTo("some other ground description");
        assertThat(mergedCaseData.getApplicationWithClaim()).isEqualTo(VerticalYesNo.YES);
        assertThat(mergedCaseData.getClaimantType()).isEqualTo(claimantTypeList);
        assertThat(mergedCaseData.getNoRentArrearsGroundsReasons().getHolidayLet())
            .isEqualTo("some holiday let details");

    }

    private DynamicStringList createClaimantTypeList() {
        DynamicStringListElement privateLandlordElement = createListElement(ClaimantType.PRIVATE_LANDLORD);
        DynamicStringListElement communityLandlordElement = createListElement(ClaimantType.COMMUNITY_LANDLORD);

        List<DynamicStringListElement> listItems = List.of(privateLandlordElement, communityLandlordElement);

        return DynamicStringList.builder()
            .value(privateLandlordElement)
            .listItems(listItems)
            .build();
    }

    private DynamicStringListElement createListElement(ClaimantType value) {
        return DynamicStringListElement.builder().code(value.name()).label(value.getLabel()).build();
    }

    @Test
    void shouldClearAddressFieldsWhenPatchContainsAddress() throws Exception {
        //Given
        String baseJson = """
        {
          "party": {
            "address": {
              "AddressLine1": "Old Line 1",
              "AddressLine2": "Old Line 2",
              "AddressLine3": "Old Line 3",
              "PostTown": "Old Town",
              "County": "Old County",
              "PostCode": "OLD123",
              "Country": "Old Country"
            }
          }
        }
            """;

        String patchJson = """
            {
              "party": {
                "address": {
                  "AddressLine1": "New Line 1"
                }
              }
            }
            """;

        // When
        String mergedJson = underTest.mergeJson(baseJson, patchJson);
        JsonNode merged = objectMapper.readTree(mergedJson);
        JsonNode address = merged.at("/party/address");

        // Then: new field present
        assertThat(address.get("AddressLine1").asText()).isEqualTo("New Line 1");

        // All old fields removed
        assertThat(address.has("AddressLine2")).isFalse();
        assertThat(address.has("AddressLine3")).isFalse();
        assertThat(address.has("PostTown")).isFalse();
        assertThat(address.has("County")).isFalse();
        assertThat(address.has("PostCode")).isFalse();
        assertThat(address.has("Country")).isFalse();
    }

    @Test
    void shouldNotClearAddressIfPatchDoesNotContainAddress() throws Exception {
        //Given
        String baseJson = """
        {
          "party": {
            "address": {
              "AddressLine1": "Line 1",
              "PostCode": "ABC123"
            }
          }
        }
            """;

        String patchJson = """
            {
              "party": {
                "name": "John"
              }
            }
            """;

        // When
        String mergedJson = underTest.mergeJson(baseJson, patchJson);
        JsonNode merged = objectMapper.readTree(mergedJson);
        JsonNode address = merged.at("/party/address");

        // Then: address untouched
        assertThat(address.get("AddressLine1").asText()).isEqualTo("Line 1");
        assertThat(address.get("PostCode").asText()).isEqualTo("ABC123");
    }

    @Test
    void shouldRecordSavedPagesAlongsideThoseAlreadySaved() throws JsonProcessingException {
        // Given
        String draft = "{\"noticeServed\":\"Yes\",\"savedPageIds\":[\"b\",\"a\"]}";

        // When
        String result = underTest.applyChanges(draft, new DraftChanges(Set.of("c", "a"), Set.of(), Set.of(), Set.of()));

        // Then
        JsonNode json = objectMapper.readTree(result);
        assertThat(json.get("savedPageIds")).extracting(JsonNode::asText).containsExactly("a", "b", "c");
        assertThat(json.get("noticeServed").asText()).isEqualTo("Yes");
    }

    @Test
    void shouldRecordSavedPagesOnADraftWithNone() throws JsonProcessingException {
        // When
        String result = underTest.applyChanges("{\"noticeServed\":\"Yes\"}",
                                               new DraftChanges(Set.of("a"), Set.of(), Set.of(), Set.of()));

        // Then
        assertThat(objectMapper.readTree(result).get("savedPageIds")).extracting(JsonNode::asText)
            .containsExactly("a");
    }

    @Test
    void shouldRemoveTopLevelAndNestedValues() throws JsonProcessingException {
        // Given
        String draft = """
            {"showRentSectionPage":"Yes","noticeServedDetails":{"serviceMethod":"POST","notes":"keep"}}
            """;

        // When
        String result = underTest.applyChanges(
            draft, new DraftChanges(
                Set.of(), Set.of("/showRentSectionPage", "/noticeServedDetails/serviceMethod"), Set.of(), Set.of()));

        // Then
        JsonNode json = objectMapper.readTree(result);
        assertThat(json.has("showRentSectionPage")).isFalse();
        assertThat(json.at("/noticeServedDetails").has("serviceMethod")).isFalse();
        assertThat(json.at("/noticeServedDetails/notes").asText()).isEqualTo("keep");
    }

    @Test
    void shouldIgnoreRemovalOfValuesTheDraftDoesNotHave() throws JsonProcessingException {
        // When
        String result = underTest.applyChanges(
            "{\"a\":1}", new DraftChanges(Set.of(), Set.of("/b", "/c/d"), Set.of(), Set.of()));

        // Then
        assertThat(objectMapper.readTree(result)).isEqualTo(objectMapper.readTree("{\"a\":1}"));
    }

    @Test
    void shouldReturnDraftUnchangedWhenThereAreNoChanges() throws JsonProcessingException {
        assertThat(underTest.applyChanges("{ \"a\" : 1 }", DraftChanges.NONE)).isEqualTo("{ \"a\" : 1 }");
    }

    @Test
    void shouldTakeUnsavedPagesOutOfSavedPagesBeforeRecordingNewOnes() throws JsonProcessingException {
        // Given
        String draft = "{\"savedPageIds\":[\"a\",\"b\",\"c\"]}";

        // When
        String result = underTest.applyChanges(
            draft, new DraftChanges(Set.of("d"), Set.of(), Set.of("b", "x"), Set.of()));

        // Then
        assertThat(objectMapper.readTree(result).get("savedPageIds")).extracting(JsonNode::asText)
            .containsExactly("a", "c", "d");
    }

    @Test
    void shouldRemoveTopLevelKeysSoAPatchReplacesThemWholesale() throws JsonProcessingException {
        // Given
        String draft = "{\"reasons\":{\"has\":\"YES\",\"text\":\"old\"},\"other\":\"kept\"}";

        // When
        String replaced = underTest.mergeJson(underTest.removeKeys(draft, Set.of("reasons")),
                                              "{\"reasons\":{\"has\":\"NO\"}}");

        // Then
        JsonNode json = objectMapper.readTree(replaced);
        assertThat(json.at("/reasons")).isEqualTo(objectMapper.readTree("{\"has\":\"NO\"}"));
        assertThat(json.get("other").asText()).isEqualTo("kept");
    }

}
