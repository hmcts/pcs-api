package uk.gov.hmcts.reform.pcs.ccd.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalDocument;
import uk.gov.hmcts.reform.pcs.ccd.service.FileUploadValidationService.ConditionalDocumentUpload;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalLong;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.service.FileUploadValidationService.ALLOWED_FILE_TYPE_GUIDANCE;
import static uk.gov.hmcts.reform.pcs.ccd.service.FileUploadValidationService.DISALLOWED_FILE_TYPE_ERROR;
import static uk.gov.hmcts.reform.pcs.ccd.testutil.DocumentTestData.additionalDocumentsWithFilenames;
import static uk.gov.hmcts.reform.pcs.ccd.testutil.DocumentTestData.documentsWithFilenames;

@DisplayName("FileUploadValidationService Tests")
class FileUploadValidationServiceTest {

    private FeatureToggleService featureToggleService;
    private FileUploadValidationService fileUploadValidationService;

    @BeforeEach
    void setUp() {
        featureToggleService = mock(FeatureToggleService.class);
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_2)).thenReturn(true);
        fileUploadValidationService = new FileUploadValidationService(featureToggleService);
    }

    public static Stream<String> allowedExtensions() {
        return FileUploadValidationService.ALLOWED_FILE_EXTENSIONS.stream();
    }

    public static Stream<Arguments> disallowedFilenames() {
        return Stream.of(
            Arguments.of("recording.mp3"),
            Arguments.of("audio.m4a"),
            Arguments.of("video.mp4"),
            Arguments.of("clip.mpeg"),
            Arguments.of("clip.mpg"),
            Arguments.of("RECORDING.MP3"),
            Arguments.of("Video.Mp4"),
            Arguments.of("clip.MPEG"),
            Arguments.of(Named.of("null filename", null)),
            Arguments.of(Named.of("blank filename", "")),
            Arguments.of("noextension"),
            Arguments.of("trailingdot."),
            Arguments.of("archive.mp3.zip"),
            Arguments.of("archive.zip"),
            Arguments.of("installer.exe"),
            Arguments.of("clip.mov"),
            Arguments.of("page.html")
        );
    }

    @Nested
    @DisplayName("validateDocuments Method Tests")
    class ValidateDocumentsTests {

        @ParameterizedTest(name = "{0}")
        @MethodSource("uk.gov.hmcts.reform.pcs.ccd.service.FileUploadValidationServiceTest#disallowedFilenames")
        @DisplayName("Should return error when a document filename is not on the allowlist")
        void shouldReturnErrorForDisallowedFilename(String filename) {
            List<String> errors = fileUploadValidationService.validateDocuments(documentsWithFilenames(filename));

            assertThat(errors).containsExactly(DISALLOWED_FILE_TYPE_ERROR, ALLOWED_FILE_TYPE_GUIDANCE);
        }

        @ParameterizedTest
        @MethodSource("uk.gov.hmcts.reform.pcs.ccd.service.FileUploadValidationServiceTest#allowedExtensions")
        @DisplayName("Should return no error for every allowed file extension")
        void shouldReturnNoErrorForAllowedExtensions(String extension) {
            List<String> errors = fileUploadValidationService.validateDocuments(
                documentsWithFilenames("document." + extension));

            assertThat(errors).isEmpty();
        }

        @Test
        @DisplayName("Should return the error only once when multiple documents are blocked")
        void shouldReturnErrorOnceForMultipleBlockedDocuments() {
            List<String> errors = fileUploadValidationService.validateDocuments(
                documentsWithFilenames("one.mp3", "two.mp4", "valid.pdf"));

            assertThat(errors).containsExactly(DISALLOWED_FILE_TYPE_ERROR, ALLOWED_FILE_TYPE_GUIDANCE);
        }

        @Test
        @DisplayName("Should return no error when the list is null")
        void shouldReturnNoErrorWhenNull() {
            assertThat(fileUploadValidationService.validateDocuments(null)).isEmpty();
        }

        @Test
        @DisplayName("Should return no error when the list is empty")
        void shouldReturnNoErrorWhenEmpty() {
            assertThat(fileUploadValidationService.validateDocuments(List.of())).isEmpty();
        }

        @Test
        @DisplayName("Should ignore null document values within the list")
        void shouldIgnoreNullDocumentValues() {
            List<ListValue<Document>> documents = new ArrayList<>();
            documents.add(ListValue.<Document>builder().value(null).build());

            assertThat(fileUploadValidationService.validateDocuments(documents)).isEmpty();
        }

        @ParameterizedTest
        @ValueSource(strings = {
            "REPORT.PDF", "Photo.JPG", "Notice.DOCX", "scan.TIFF"
        })
        @DisplayName("Should treat allowed extensions case-insensitively")
        void shouldAllowAllowedTypesCaseInsensitively(String filename) {
            List<String> errors = fileUploadValidationService.validateDocuments(documentsWithFilenames(filename));

            assertThat(errors).isEmpty();
        }
    }

    @Nested
    @DisplayName("validateConditionalDocuments Method Tests")
    class ValidateConditionalDocumentsTests {

        @Test
        @DisplayName("Should return the disallowed error once when any upload contains a blocked file")
        void shouldReturnErrorOnceWhenAnyUploadBlocked() {
            List<String> errors = fileUploadValidationService.validateConditionalDocuments(List.of(
                new ConditionalDocumentUpload(true, documentsWithFilenames("epc.pdf"), "missing epc"),
                new ConditionalDocumentUpload(true, documentsWithFilenames("gas.mp3"), "missing gas"),
                new ConditionalDocumentUpload(true, documentsWithFilenames("eicr.mp4"), "missing eicr")));

            assertThat(errors).containsExactly(DISALLOWED_FILE_TYPE_ERROR, ALLOWED_FILE_TYPE_GUIDANCE);
        }

        @Test
        @DisplayName("Should return no error when every upload is present and of an allowed type")
        void shouldReturnNoErrorWhenAllUploadsAllowed() {
            List<String> errors = fileUploadValidationService.validateConditionalDocuments(List.of(
                new ConditionalDocumentUpload(true, documentsWithFilenames("epc.pdf"), "missing epc"),
                new ConditionalDocumentUpload(true, documentsWithFilenames("gas.pdf"), "missing gas"),
                new ConditionalDocumentUpload(true, documentsWithFilenames("eicr.pdf"), "missing eicr")));

            assertThat(errors).isEmpty();
        }

        @Test
        @DisplayName("Should return the missing message only for uploads that are required but empty")
        void shouldReturnMissingMessageForRequiredEmptyUploads() {
            List<String> errors = fileUploadValidationService.validateConditionalDocuments(List.of(
                new ConditionalDocumentUpload(true, null, "missing epc"),
                new ConditionalDocumentUpload(false, null, "missing gas"),
                new ConditionalDocumentUpload(true, documentsWithFilenames("eicr.pdf"), "missing eicr")));

            assertThat(errors).containsExactly("missing epc");
        }

        @Test
        @DisplayName("Should list every missing message then the disallowed error at most once")
        void shouldReturnMissingMessagesThenDisallowedErrorOnce() {
            List<String> errors = fileUploadValidationService.validateConditionalDocuments(List.of(
                new ConditionalDocumentUpload(true, null, "missing epc"),
                new ConditionalDocumentUpload(true, documentsWithFilenames("gas.mp3"), "missing gas"),
                new ConditionalDocumentUpload(true, documentsWithFilenames("eicr.mp4"), "missing eicr")));

            assertThat(errors)
                .containsExactly("missing epc", DISALLOWED_FILE_TYPE_ERROR, ALLOWED_FILE_TYPE_GUIDANCE);
        }
    }

    @Nested
    @DisplayName("validateRequiredAdditionalDocuments Method Tests")
    class ValidateRequiredAdditionalDocumentsTests {

        private static final String REQUIRED_MESSAGE = "You must upload a document";

        @Test
        @DisplayName("Should return the required message when no additional document has been uploaded")
        void shouldReturnRequiredMessageWhenEmpty() {
            assertThat(fileUploadValidationService.validateRequiredAdditionalDocuments(null, REQUIRED_MESSAGE))
                .containsExactly(REQUIRED_MESSAGE);
        }

        @Test
        @DisplayName("Should return the disallowed error when a blocked additional file is uploaded")
        void shouldReturnDisallowedErrorWhenBlockedFileUploaded() {
            assertThat(fileUploadValidationService.validateRequiredAdditionalDocuments(
                additionalDocumentsWithFilenames("clip.mp4"), REQUIRED_MESSAGE))
                .containsExactly(DISALLOWED_FILE_TYPE_ERROR, ALLOWED_FILE_TYPE_GUIDANCE);
        }

        @Test
        @DisplayName("Should return no error when an allowed additional file is uploaded")
        void shouldReturnNoErrorWhenAllowedFileUploaded() {
            assertThat(fileUploadValidationService.validateRequiredAdditionalDocuments(
                additionalDocumentsWithFilenames("statement.pdf"), REQUIRED_MESSAGE))
                .isEmpty();
        }

        @Test
        @DisplayName("Should reject a file in an empty additional row")
        void shouldRejectNullInnerDocument() {
            AdditionalDocument additionalDocument = AdditionalDocument.builder().document(null).build();
            List<ListValue<AdditionalDocument>> documents =
                List.of(ListValue.<AdditionalDocument>builder().value(additionalDocument).build());

            assertThat(fileUploadValidationService.validateRequiredAdditionalDocuments(documents, REQUIRED_MESSAGE))
                .containsExactly(REQUIRED_MESSAGE);
        }

        @Test
        @DisplayName("Should reject any empty rows alongside the additional documents")
        void shouldRejectEmptyRowAlongsideUploadedDocument() {
            List<ListValue<AdditionalDocument>> documents = new ArrayList<>(
                additionalDocumentsWithFilenames("statement.pdf"));
            documents.add(ListValue.<AdditionalDocument>builder().value(new AdditionalDocument()).build());

            assertThat(fileUploadValidationService.validateRequiredAdditionalDocuments(documents, REQUIRED_MESSAGE))
                .containsExactly(REQUIRED_MESSAGE);
        }
    }

    @Nested
    @DisplayName("Guidance and allowlist consistency")
    class GuidanceConsistencyTests {

        @Test
        @DisplayName("Every allowed extension is mentioned in the user-facing guidance")
        void everyAllowedExtensionAppearsInGuidance() {
            String guidance = ALLOWED_FILE_TYPE_GUIDANCE.toLowerCase(Locale.UK);

            for (String extension : FileUploadValidationService.ALLOWED_FILE_EXTENSIONS) {
                assertThat(extension).isSubstringOf(guidance);
            }
        }

        @Test
        @DisplayName("Every extension listed in the guidance is in the allowlist")
        void everyGuidanceExtensionIsAllowed() {
            String extensionsPart = ALLOWED_FILE_TYPE_GUIDANCE
                .replaceFirst("(?i)^the selected file must be a\\s*", "")
                .toLowerCase(Locale.UK);

            for (String token : extensionsPart.split("[,\\s/.]+")) {
                if (!token.isEmpty()) {
                    assertThat(token).isIn(FileUploadValidationService.ALLOWED_FILE_EXTENSIONS);
                }
            }
        }
    }

    @Nested
    @DisplayName("Feature flag gating of the new document validation behaviour")
    class FeatureFlagGatingTests {

        // Builds a service whose single release gating flag is set, so each combination can be exercised.
        private FileUploadValidationService serviceWithReleaseFlag(boolean releaseFlag) {
            FeatureToggleService toggleService = mock(FeatureToggleService.class);
            when(toggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_2)).thenReturn(releaseFlag);
            return new FileUploadValidationService(toggleService);
        }

        @Test
        @DisplayName("Should not reject a disallowed file when the release flag is off")
        void shouldNotRestrictWhenReleaseFlagOff() {
            List<String> errors = serviceWithReleaseFlag(false)
                .validateDocuments(documentsWithFilenames("clip.mp4"));

            assertThat(errors).isEmpty();
        }

        @Test
        @DisplayName("Should reject a disallowed file when the release flag is on")
        void shouldRestrictWhenReleaseFlagOn() {
            List<String> errors = serviceWithReleaseFlag(true)
                .validateDocuments(documentsWithFilenames("clip.mp4"));

            assertThat(errors).containsExactly(DISALLOWED_FILE_TYPE_ERROR, ALLOWED_FILE_TYPE_GUIDANCE);
        }

        @Test
        @DisplayName("Should skip required-document validation when the release flag is off")
        void shouldSkipRequiredDocumentsWhenReleaseFlagOff() {
            FileUploadValidationService service = serviceWithReleaseFlag(false);

            List<String> conditionalErrors = service.validateConditionalDocuments(List.of(
                new ConditionalDocumentUpload(true, null, "missing epc")));
            List<String> additionalErrors = service.validateRequiredAdditionalDocuments(null, "missing document");

            assertThat(conditionalErrors).isEmpty();
            assertThat(additionalErrors).isEmpty();
        }

        @Test
        @DisplayName("Should enforce required-document validation when the release flag is on")
        void shouldEnforceRequiredDocumentsWhenReleaseFlagOn() {
            FileUploadValidationService service = serviceWithReleaseFlag(true);

            List<String> conditionalErrors = service.validateConditionalDocuments(List.of(
                new ConditionalDocumentUpload(true, null, "missing epc")));
            List<String> additionalErrors = service.validateRequiredAdditionalDocuments(null, "missing document");

            assertThat(conditionalErrors).containsExactly("missing epc");
            assertThat(additionalErrors).containsExactly("missing document");
        }
    }

    @Nested
    @DisplayName("Size limits on uploads posted to defendants")
    class SizeLimitTests {

        private static final long MB = 1024 * 1024;

        // Sizes by file name, as CDAM would report them; a name not listed has no size.
        private FileUploadValidationService serviceWithLimits(boolean limitsFlag, Map<String, Long> sizes) {
            FeatureToggleService toggleService = mock(FeatureToggleService.class);
            when(toggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_2)).thenReturn(true);
            when(toggleService.isEnabled(FeatureFlag.EVIDENCE_UPLOAD_LIMITS)).thenReturn(limitsFlag);
            return new FileUploadValidationService(toggleService, document -> sizes.containsKey(document.getFilename())
                ? OptionalLong.of(sizes.get(document.getFilename())) : OptionalLong.empty());
        }

        @Test
        @DisplayName("Should accept any size when the limits flag is off")
        void shouldAcceptAnySizeWhenFlagOff() {
            FileUploadValidationService service = serviceWithLimits(false, Map.of("scan.pdf", 200 * MB));

            assertThat(service.validateDocuments(documentsWithFilenames("scan.pdf"))).isEmpty();
        }

        @Test
        @DisplayName("Should accept a file at the single-file limit")
        void shouldAcceptFileAtLimit() {
            FileUploadValidationService service = serviceWithLimits(true, Map.of("notice.pdf", 10 * MB));

            assertThat(service.validateDocuments(documentsWithFilenames("notice.pdf"))).isEmpty();
        }

        @Test
        @DisplayName("Should reject a file over the single-file limit")
        void shouldRejectFileOverLimit() {
            FileUploadValidationService service = serviceWithLimits(true, Map.of("scan.pdf", 10 * MB + 1));

            assertThat(service.validateDocuments(documentsWithFilenames("scan.pdf")))
                .containsExactly(service.fileTooLargeError());
            assertThat(service.fileTooLargeError()).contains("10MB");
        }

        @Test
        @DisplayName("Should reject files that are each within the limit but over the total together")
        void shouldRejectFilesOverTotal() {
            Map<String, Long> sizes = Map.of("a.pdf", 9 * MB, "b.pdf", 9 * MB, "c.pdf", 9 * MB,
                "d.pdf", 9 * MB, "e.pdf", 9 * MB, "f.pdf", 9 * MB);
            FileUploadValidationService service = serviceWithLimits(true, sizes);

            assertThat(service.validateDocuments(documentsWithFilenames("a.pdf", "b.pdf", "c.pdf", "d.pdf", "e.pdf",
                "f.pdf"))).containsExactly(service.filesTooLargeError());
            assertThat(service.filesTooLargeError()).contains("50MB");
        }

        @Test
        @DisplayName("Should accept a file whose size cannot be read")
        void shouldAcceptUnknownSize() {
            FileUploadValidationService service = serviceWithLimits(true, Map.of());

            assertThat(service.validateDocuments(documentsWithFilenames("scan.pdf"))).isEmpty();
        }

        @Test
        @DisplayName("Should apply the total across all uploads on one page")
        void shouldApplyTotalAcrossConditionalUploads() {
            FileUploadValidationService service = serviceWithLimits(true, Map.of(
                "epc.pdf", 9 * MB, "gas.pdf", 9 * MB, "notice.pdf", 9 * MB, "photos.pdf", 9 * MB, "tenancy.pdf",
                9 * MB, "deposit.pdf", 9 * MB));

            List<String> errors = service.validateConditionalDocuments(List.of(
                new ConditionalDocumentUpload(true, documentsWithFilenames("epc.pdf", "gas.pdf", "notice.pdf"), "x"),
                new ConditionalDocumentUpload(true, documentsWithFilenames("photos.pdf", "tenancy.pdf", "deposit.pdf"),
                    "y")));

            assertThat(errors).containsExactly(service.filesTooLargeError());
        }

        @Test
        @DisplayName("Should report both a wrong type and a size over the limit")
        void shouldReportTypeAndSize() {
            FileUploadValidationService service = serviceWithLimits(true, Map.of("scan.pdf", 11 * MB));

            assertThat(service.validateDocuments(documentsWithFilenames("scan.pdf", "clip.mp4")))
                .containsExactly(DISALLOWED_FILE_TYPE_ERROR, ALLOWED_FILE_TYPE_GUIDANCE, service.fileTooLargeError());
        }

        @Test
        @DisplayName("Should limit the size of additional documents")
        void shouldLimitAdditionalDocuments() {
            FileUploadValidationService service = serviceWithLimits(true, Map.of("statement.pdf", 11 * MB));

            assertThat(service.validateRequiredAdditionalDocuments(
                additionalDocumentsWithFilenames("statement.pdf"), "required"))
                .containsExactly(service.fileTooLargeError());
        }

        @Test
        @DisplayName("Should use configured limits")
        void shouldUseConfiguredLimits() {
            FileUploadValidationService service = serviceWithLimits(true, Map.of("notice.pdf", 3 * MB));
            service.setMaxFileBytes(2 * MB);

            assertThat(service.validateDocuments(documentsWithFilenames("notice.pdf")))
                .containsExactly(service.fileTooLargeError());
            assertThat(service.fileTooLargeError()).contains("2MB");
        }
    }
}
