package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceType;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.AnalyzeResult;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.BoundingRegion;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Element;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.KeyValuePair;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Page;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Paragraph;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.SelectionMark;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Span;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The party addresses, the details for documents, the type of tenancy, the answers only the paper forms ask and the
 * reading rules for what Document Intelligence gets wrong, on the real results of the filled scans and on small
 * results made for one case each.
 */
class ScanFieldMapperPapersTest {

    private static final String RESULTS = "wiremock/__files/document-intelligence/";

    private final ObjectMapper objectMapper = new JacksonConfiguration().getMapper();
    private final ScanFieldMapper underTest = new ScanFieldMapper();

    @Test
    void shouldReadEachPartyAddressFromItsOwnBlockOfTheRealScan() throws IOException {
        // When
        List<ExtractedField> fields = underTest.map(scan("private-landlord-arrears"));

        // Then
        Map<Integer, AddressUK> claimants = ScanValueParser.partyAddresses(
            field(fields, ScanField.CLAIMANT_ADDRESS).text());
        assertThat(claimants).containsOnlyKeys(1, 2);
        assertThat(claimants.get(1)).returns("41 Placeholder Gardens", AddressUK::getAddressLine1)
            .returns("Didsbury", AddressUK::getAddressLine2).returns("Manchester", AddressUK::getPostTown)
            .returns("Greater Manchester", AddressUK::getCounty).returns("M20 2RN", AddressUK::getPostCode);
        Map<Integer, AddressUK> defendants = ScanValueParser.partyAddresses(
            field(fields, ScanField.DEFENDANT_ADDRESS).text());
        assertThat(defendants).containsOnlyKeys(1, 2);
        assertThat(defendants.get(1).getAddressLine1()).isEqualTo("Flat 2, 17 Fictional Road");
        assertThat(defendants.get(2)).returns("9 Sample Close", AddressUK::getAddressLine1)
            .returns("SK4 4AB", AddressUK::getPostCode);
        assertThat(field(fields, ScanField.DEFENDANT_ADDRESS)).returns(3, ExtractedField::pageNumber)
            .returns(FieldOutcome.EXTRACTED, ExtractedField::outcome);
    }

    @Test
    void shouldNotLetAFirstLineThatStartsLikeANumberedQuestionEndTheAddressBlock() throws IOException {
        // When
        List<ExtractedField> fields = underTest.map(scan("handwritten"));

        // Then
        assertThat(ScanValueParser.partyAddresses(field(fields, ScanField.CLAIMANT_ADDRESS).text()).get(1))
            .returns("41. Placeholder Gardens", AddressUK::getAddressLine1)
            .returns("Manchester", AddressUK::getPostTown)
            .returns("M20 2RN", AddressUK::getPostCode);
    }

    @Test
    void shouldReadAnOrganisationWrittenInTheFirstNameBoxWithNoLastName() throws IOException {
        // When
        List<ExtractedField> fields = underTest.map(scan("legal-rep-org-claimant"));

        // Then
        assertThat(field(fields, ScanField.CLAIMANT_NAME))
            .returns("Brightwater Example Housing Association Limited\t", ExtractedField::text)
            .returns(FieldOutcome.EXTRACTED, ExtractedField::outcome);
        assertThat(ScanValueParser.partyAddresses(field(fields, ScanField.CLAIMANT_ADDRESS).text()).get(1))
            .returns("Brightwater House", AddressUK::getAddressLine1).returns("W5 2AB", AddressUK::getPostCode);
    }

    @Test
    void shouldFlagAPersonWithOnlyAFirstNameForChecking() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(2, "N5 ENGLAND Claim form"), heading(2, "First claimant", 1.0)),
            pair("First name(s)", "Priya", 0.99, 2, 1.5));

        // When
        ExtractedField claimant = field(underTest.map(result), ScanField.CLAIMANT_NAME);

        // Then
        assertThat(claimant.outcome()).isEqualTo(FieldOutcome.LOW_CONFIDENCE);
    }

    @Test
    void shouldReadTheDetailsForDocumentsFromTheirOwnSectionOfPageEight() throws IOException {
        // When
        List<ExtractedField> fields = underTest.map(scan("legal-rep-org-claimant"));

        // Then
        ExtractedField contact = field(fields, ScanField.DOCUMENTS_CONTACT);
        assertThat(contact.pageNumber()).isEqualTo(8);
        assertThat(contact.outcome()).isEqualTo(FieldOutcome.EXTRACTED);
        assertThat(contact.regions()).hasSize(9);
        assertThat(DocumentsContactReading.read(contact.text())).hasValueSatisfying(reading -> {
            assertThat(ScanValueParser.address(reading.addressBoxes()).orElseThrow())
                .returns("7th Floor, Fiction House", AddressUK::getAddressLine1)
                .returns("22 Example Street", AddressUK::getAddressLine2)
                .returns("London", AddressUK::getPostTown)
                .returns("SE1 9GF", AddressUK::getPostCode);
            assertThat(reading.reference()).isEqualTo("RL/BW/2291");
            assertThat(reading.dxNumber()).isEqualTo("DX 700999 Fictionford 3");
            assertThat(reading.email()).isEqualTo("rowena.ledgerfield@sampleworth-lyle.example.com");
            assertThat(reading.phoneNumber()).isEqualTo("020 7946 0381");
        });
    }

    @Test
    void shouldOutlineTheDetailsForDocumentsOnTheirPageWhenNothingIsWritten() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(8, "N5 ENGLAND Claim form"),
                    paragraph(null, "Claimant's or claimant's legal representative's address to which documents "
                        + "should be sent, if different from above.", 8, 0.4)),
            pair("First line of address", null, 0.99, 8, 1.0),
            pair("Postcode", null, 0.99, 8, 3.9),
            pair("DX number", null, 0.99, 8, 6.0),
            pair("Email", null, 0.99, 8, 6.8));

        // When
        ExtractedField contact = field(underTest.map(result), ScanField.DOCUMENTS_CONTACT);

        // Then
        assertThat(contact.outcome()).isEqualTo(FieldOutcome.MISSING);
        assertThat(contact.pageNumber()).isEqualTo(8);
        assertThat(contact.regions()).hasSize(4);
    }

    @Test
    void shouldNotTakeAPrintedLabelForTheValueOfABox() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(8, "N5 ENGLAND Claim form"),
                    paragraph(null, "Claimant's or claimant's legal representative's address to which documents "
                        + "should be sent, if different from above.", 8, 0.4)),
            pair("DX number", "DX number", 0.9, 8, 6.0),
            pair("Email", "Email", 0.9, 8, 6.8),
            pair("Phone number", "Phone number", 0.9, 8, 7.5));

        // When
        ExtractedField contact = field(underTest.map(result), ScanField.DOCUMENTS_CONTACT);

        // Then
        assertThat(contact.outcome()).isEqualTo(FieldOutcome.MISSING);
    }

    @Test
    void shouldKeepTheEmptyBoxesOfTheAddressForDocumentsWhenItIsReadBack() {
        // Given
        String address = ScanValueParser.addressBoxes("", "10 High St", "", "", "");
        String blankPostcode = ScanValueParser.addressBoxes("10 High St", "", "Leeds", "", "");
        DocumentsContactReading reading = new DocumentsContactReading(address, "RL/1\n2", null, null, null);

        // When
        DocumentsContactReading again = DocumentsContactReading.read(reading.text()).orElseThrow();
        DocumentsContactReading blankPostcodeAgain = DocumentsContactReading.read(
            new DocumentsContactReading(blankPostcode, null, null, null, null).text()).orElseThrow();

        // Then
        assertThat(again.addressBoxes()).isEqualTo(address).hasToString("\t10 High St\t\t\t");
        assertThat(again.reference()).isEqualTo("RL/1 2");
        assertThat(blankPostcodeAgain.addressBoxes()).isEqualTo(blankPostcode);
        assertThat(ScanValueParser.address(blankPostcodeAgain.addressBoxes()).orElseThrow())
            .returns("10 High St", AddressUK::getAddressLine1).returns("Leeds", AddressUK::getPostTown);
    }

    @Test
    void shouldReadTheTypeOfTenancyAsItIsWrittenAndMatchItToTheOnlineClaimsTypes() throws IOException {
        // When
        List<ExtractedField> shorthold = underTest.map(scan("private-landlord-arrears"));
        List<ExtractedField> assured = underTest.map(scan("legal-rep-org-claimant"));
        List<ExtractedField> mortgage = underTest.map(scan("mortgage-claim"));

        // Then
        assertThat(field(shorthold, ScanField.TENANCY_TYPE)).returns("Assured shorthold tenancy",
                                                                     ExtractedField::text)
            .returns(10, ExtractedField::pageNumber).returns(FieldOutcome.EXTRACTED, ExtractedField::outcome);
        assertThat(field(assured, ScanField.TENANCY_TYPE))
            .returns("Assured tenancy (not shorthold) under the Housing Act 1988", ExtractedField::text)
            .returns(FieldOutcome.EXTRACTED, ExtractedField::outcome);
        assertThat(field(mortgage, ScanField.TENANCY_TYPE).text()).startsWith("None. The defendants are the borrowers");
        assertThat(field(mortgage, ScanField.TENANCY_TYPE).outcome()).isEqualTo(FieldOutcome.LOW_CONFIDENCE);
        PCSCase caseData = PCSCase.builder().build();
        assertThat(ScanField.TENANCY_TYPE.applyTo(caseData, "Assured shorthold tenancy")).isTrue();
        assertThat(caseData.getTenancyLicenceDetails().getTypeOfTenancyLicence())
            .isEqualTo(TenancyLicenceType.ASSURED_TENANCY);
    }

    @Test
    void shouldMatchEachOnlineTenancyTypeFromTheWordsAClaimantWrites() {
        assertThat(TenancyTypeReading.match("AST")).contains(TenancyLicenceType.ASSURED_TENANCY);
        assertThat(TenancyTypeReading.match("Assured shorthold tenancy")).contains(TenancyLicenceType.ASSURED_TENANCY);
        assertThat(TenancyTypeReading.match("assured periodic tenancy")).contains(TenancyLicenceType.ASSURED_TENANCY);
        assertThat(TenancyTypeReading.match("Secure tenancy")).contains(TenancyLicenceType.SECURE_TENANCY);
        assertThat(TenancyTypeReading.match("Introductory tenancy")).contains(TenancyLicenceType.INTRODUCTORY_TENANCY);
        assertThat(TenancyTypeReading.match("flexible tenancy")).contains(TenancyLicenceType.FLEXIBLE_TENANCY);
        assertThat(TenancyTypeReading.match("Demoted tenancy")).contains(TenancyLicenceType.DEMOTED_TENANCY);
        assertThat(TenancyTypeReading.match("Regulated tenancy")).isEmpty();
        assertThat(TenancyTypeReading.match("Licence")).isEmpty();
        assertThat(TenancyTypeReading.match("Secure tenancy converted from an introductory tenancy")).isEmpty();
        assertThat(TenancyTypeReading.match(" ")).isEmpty();
    }

    @Test
    void shouldFindTheQuestionHeadingWhenItsFirstWordIsInQuotes() throws IOException {
        // When
        List<ExtractedField> fields = underTest.map(scan("legal-rep-org-claimant"));

        // Then
        assertThat(field(fields, ScanField.TENANCY_START_DATE).text()).isEqualTo("17062019");
    }

    @Test
    void shouldReadWhatIsWrittenBesideOtherWhenOtherIsTheRentFrequency() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(10, "N119 Particulars of claim"),
                    paragraph(null, "3.2 The current rent is", 10, 3.4),
                    paragraph(null, "and is payable each :unselected: week :selected: other - please specify", 10,
                              4.1),
                    paragraph(null, "Every four weeks", 10, 5.5),
                    paragraph(null, "3.3 Any unpaid rent or charge for use and occupation should be calculated at",
                              10, 6.2)),
            pair("week", ":unselected:", 0.99, 10, 4.4),
            pair("other\nplease specify", ":selected:", 0.99, 10, 5.1));

        // When
        ExtractedField frequency = field(underTest.map(result), ScanField.RENT_FREQUENCY);

        // Then
        assertThat(frequency.text()).isEqualTo("other: Every four weeks");
        assertThat(ScanValueParser.frequency(frequency.text())).hasValueSatisfying(read -> {
            assertThat(read.frequency()).isEqualTo(RentPaymentFrequency.OTHER);
            assertThat(read.otherDescription()).isEqualTo("Every four weeks");
        });
    }

    @Test
    void shouldReadNothingBesideOtherWhenNothingIsWritten() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(10, "N119 Particulars of claim"),
                    paragraph(null, "3.2 The current rent is", 10, 3.4),
                    paragraph(null, "and is payable each :unselected: week :selected: other - please specify", 10,
                              4.1),
                    paragraph(null, "3.3 Any unpaid rent or charge for use and occupation should be calculated at",
                              10, 6.2)),
            pair("other\nplease specify", ":selected:", 0.99, 10, 5.1));

        // When
        ExtractedField frequency = field(underTest.map(result), ScanField.RENT_FREQUENCY);

        // Then
        assertThat(frequency.text()).isEqualTo("other");
    }

    @Test
    void shouldReadTheAnswersOnlyThePaperFormsAskFromTheRealScan() throws IOException {
        // When
        List<ExtractedField> fields = underTest.map(scan("legal-rep-org-claimant"));

        // Then
        assertThat(field(fields, ScanField.RESIDENTIAL_PROPERTY).text()).isEqualTo("Includes residential property");
        assertThat(field(fields, ScanField.HUMAN_RIGHTS_ACT)).returns("No", ExtractedField::text)
            .returns(5, ExtractedField::pageNumber);
        assertThat(field(fields, ScanField.LEGAL_COSTS).text()).isEqualTo("79.50");
        assertThat(field(fields, ScanField.TOTAL_AMOUNT).text()).isEqualTo("483.50");
        assertThat(field(fields, ScanField.PERSONS_IN_POSSESSION))
            .returns("Dorian Fakesmith (the tenant). The claimant believes his partner, Kira Notreal, has lived at "
                         + "the property since about March 2026.", ExtractedField::text)
            .returns(FieldOutcome.EXTRACTED, ExtractedField::outcome);
    }

    @Test
    void shouldReadThePersonsInPossessionAnsweredOnTheSameLineAsTheQuestionOnTheWalesForm() throws IOException {
        // When
        List<ExtractedField> fields = underTest.map(scan("wales-property"));

        // Then
        assertThat(field(fields, ScanField.PERSONS_IN_POSSESSION).text())
            .isEqualTo("Rhodri Esiampl (the contract-holder) lives there alone.");
        assertThat(field(fields, ScanField.HUMAN_RIGHTS_ACT).text()).isEqualTo("No");
    }

    @Test
    void shouldReadTheWholeOfAHumanRightsAnswerOnlyWhenOneOfYesAndNoIsTicked() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(5, "N5 ENGLAND Claim form"),
                    paragraph(null, "3.5 Does, or will, the claim include any issues under the Human Rights Act "
                        + "1998? :selected: Yes :unselected: No", 5, 9.0)),
            pair("Yes", ":selected:", 0.99, 5, 9.5),
            pair("No", ":unselected:", 0.99, 5, 9.8));

        // When
        ExtractedField issues = field(underTest.map(result), ScanField.HUMAN_RIGHTS_ACT);

        // Then
        assertThat(issues.text()).isEqualTo("Yes");
    }

    @Test
    void shouldReadWhenTheFormDoesNotIncludeResidentialProperty() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(1, "N5 ENGLAND Claim form")),
            pair("includes residential property", ":unselected:", 0.99, 1, 7.1),
            pair("does not include residential property.", ":selected:", 0.99, 1, 7.4));

        // When
        ExtractedField residential = field(underTest.map(result), ScanField.RESIDENTIAL_PROPERTY);

        // Then
        assertThat(residential.text()).isEqualTo("Does not include residential property");
    }

    @Test
    void shouldIgnoreSelectionMarksThatDocumentIntelligenceIsNotSureOf() {
        // Given
        List<BoundingRegion> regions = List.of(new BoundingRegion(5, polygon(0.8, 1.0)));
        KeyValuePair sure = new KeyValuePair(new Element("trespass", regions),
                                             new Element(":selected:", regions, List.of(new Span(900, 10))), 0.99);
        KeyValuePair unsure = new KeyValuePair(
            new Element("mortgage arrears (online issue available)", regions),
            new Element(":selected:", regions, List.of(new Span(500, 10))), 0.99);
        List<Page> pages = IntStream.rangeClosed(1, 9)
            .mapToObj(number -> new Page(number, 8.2639, 11.6806, "inch", number == 5
                ? List.of(new SelectionMark("selected", 0.1, List.of(), new Span(500, 10)),
                          new SelectionMark("selected", 0.99, List.of(), new Span(900, 10)))
                : List.of()))
            .toList();
        AnalyzeResult result = new AnalyzeResult("prebuilt-layout", List.of(sure, unsure), pages,
                                                 List.of(footer(5, "N5 ENGLAND Claim form")));

        // When
        ExtractedField grounds = field(underTest.map(result), ScanField.POSSESSION_GROUNDS);

        // Then
        assertThat(grounds.text()).isEqualTo("Trespass");
    }

    @Test
    void shouldReadTheGroundsThatCannotBeClaimedFromPaperByTheLabelsOfTheWalesForm() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(5, "N5 WALES Claim form")),
            pair("rent arrears", ":unselected:", 0.99, 5, 1.0),
            pair("mortgage arrears", ":selected:", 0.99, 5, 2.0),
            pair("forfeiture", ":selected:", 0.99, 5, 3.0));

        // When
        ExtractedField grounds = field(underTest.map(result), ScanField.POSSESSION_GROUNDS);

        // Then
        assertThat(grounds.text()).isEqualTo("Forfeiture of the lease; Mortgage arrears");
    }

    @Test
    void shouldReadAHelpWithFeesReferenceThatTheScanRunsTogetherOrSplitsInTwo() {
        // Given
        AnalyzeResult merged = placed(
            List.of(footer(6, "N5 ENGLAND Claim form")),
            pair("I have not included payment because", ":selected:", 0.99, 6, 2.0),
            pair("I have applied for Help with Fees online and my reference number is HWFK7P4QX", ":selected:", 0.96,
                 6, 2.5));
        AnalyzeResult split = placed(
            List.of(footer(6, "N5 ENGLAND Claim form")),
            pair("I have not included payment because", ":selected:", 0.99, 6, 2.0),
            pair("I have applied for Help with Fees online and my reference number is H WF K7P 4QX", ":selected:",
                 0.96, 6, 2.5));

        // Then
        assertThat(field(underTest.map(merged), ScanField.FEE_NOT_INCLUDED).text())
            .isEqualTo("Help with Fees applied for online: HWF-K7P-4QX");
        assertThat(field(underTest.map(split), ScanField.FEE_NOT_INCLUDED).text())
            .isEqualTo("Help with Fees applied for online: HWF-K7P-4QX");
    }

    @Test
    void shouldTakeTheNameReturnedAsTheFirmForTheFullNameWhenTheSignerIsNotALegalRepresentative() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(7, "N5 ENGLAND Claim form")),
            pair("I believe that the facts stated in this claim form and any attached sheets are true.",
                 ":selected:", 0.99, 7, 1.8),
            pair("Claimant", ":selected:", 0.99, 7, 4.5),
            pair("Claimant's legal representative (as defined by CPR 2.3(1))", ":unselected:", 0.97, 7, 5.1),
            pair("Full name", null, 0.95, 7, 6.8),
            pair("Name of claimant's legal representative's firm", "Harriet Quillfeather", 0.94, 7, 7.4));

        // When
        ExtractedField statement = field(underTest.map(result), ScanField.STATEMENT_OF_TRUTH);

        // Then
        assertThat(StatementOfTruthReading.read(statement.text())).hasValueSatisfying(reading -> {
            assertThat(reading.fullName()).isEqualTo("Harriet Quillfeather");
            assertThat(reading.firmName()).isNull();
        });
        assertThat(statement.outcome()).isEqualTo(FieldOutcome.EXTRACTED);
    }

    @Test
    void shouldKeepTheFirmWhenALegalRepresentativeSignedAndOnlyTheFirmIsReturned() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(7, "N5 ENGLAND Claim form")),
            pair("The claimant(s) believe(s) that the facts stated in this claim form and any attached sheets are "
                     + "true. I am authorised by the claimant(s) to sign this statement.", ":selected:", 0.98, 7, 2.4),
            pair("Claimant", ":unselected:", 0.99, 7, 4.5),
            pair("Claimant's legal representative (as defined by CPR 2.3(1))", ":selected:", 0.97, 7, 5.1),
            pair("Name of claimant's legal representative's firm", "Okafor Solicitors", 0.94, 7, 7.4));

        // When
        ExtractedField statement = field(underTest.map(result), ScanField.STATEMENT_OF_TRUTH);

        // Then
        assertThat(StatementOfTruthReading.read(statement.text())).hasValueSatisfying(reading -> {
            assertThat(reading.fullName()).isNull();
            assertThat(reading.firmName()).isEqualTo("Okafor Solicitors");
        });
    }

    @Test
    void shouldNotTakeAPrintedLabelAsTheFullNameOfTheSigner() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(7, "N5 ENGLAND Claim form")),
            pair("I believe that the facts stated in this claim form and any attached sheets are true.",
                 ":selected:", 0.99, 7, 1.8),
            pair("Claimant", ":selected:", 0.99, 7, 4.5),
            pair("Full name", "Full name", 0.95, 7, 6.8));

        // When
        ExtractedField statement = field(underTest.map(result), ScanField.STATEMENT_OF_TRUTH);

        // Then
        assertThat(StatementOfTruthReading.read(statement.text())).hasValueSatisfying(
            reading -> assertThat(reading.fullName()).isNull());
    }

    private AnalyzeResult scan(String name) throws IOException {
        JsonNode analyzeResult = objectMapper.readTree(new File(RESULTS + name + ".json")).path("analyzeResult");
        return objectMapper.treeToValue(analyzeResult, AnalyzeResult.class);
    }

    private static ExtractedField field(List<ExtractedField> fields, ScanField scanField) {
        return fields.stream().filter(field -> field.field() == scanField).findFirst().orElseThrow();
    }

    private static AnalyzeResult placed(List<Paragraph> paragraphs, KeyValuePair... pairs) {
        List<Page> pages = IntStream.rangeClosed(1, 10)
            .mapToObj(number -> new Page(number, 8.2639, 11.6806, "inch", List.of()))
            .toList();
        return new AnalyzeResult("prebuilt-layout", List.of(pairs), pages, paragraphs);
    }

    private static Paragraph footer(int page, String content) {
        return new Paragraph("pageFooter", content, List.of(new BoundingRegion(page, polygon(0.5, 11.1))));
    }

    private static Paragraph heading(int page, String content, double top) {
        return paragraph("sectionHeading", content, page, top);
    }

    private static Paragraph paragraph(String role, String content, int page, double top) {
        return new Paragraph(role, content, List.of(new BoundingRegion(page, polygon(0.8, top))));
    }

    private static KeyValuePair pair(String key, String value, double confidence, int page, double top) {
        List<BoundingRegion> regions = List.of(new BoundingRegion(page, polygon(0.8, top)));
        return new KeyValuePair(new Element(key, regions),
                                value == null ? null : new Element(value, regions),
                                confidence);
    }

    private static List<Double> polygon(double left, double top) {
        return List.of(left, top, left + 2, top, left + 2, top + 0.2, left, top + 0.2);
    }
}
