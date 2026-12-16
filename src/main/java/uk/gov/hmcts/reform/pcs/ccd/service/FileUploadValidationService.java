package uk.gov.hmcts.reform.pcs.ccd.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalDocument;
import uk.gov.hmcts.reform.pcs.ccd.util.ListValueUtils;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.OptionalLong;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Service for validating uploaded documents against the allowed file type allowlist.
 * Any file whose extension is not in {@link #ALLOWED_FILE_EXTENSIONS} is rejected. With
 * {@link FeatureFlag#EVIDENCE_UPLOAD_LIMITS} on, uploads are also limited in size, each and together on a page, as they
 * are posted to defendants with the claim.
 */
@Service
public class FileUploadValidationService {

    public static final Set<String> ALLOWED_FILE_EXTENSIONS = Set.of(
        "doc", "dot", "docx", "dotx",
        "xls", "xlt", "xla", "xlsx", "xltx", "xlsb",
        "ppt", "pot", "pps", "ppa", "pptx", "potx", "ppsx",
        "pdf", "txt", "rtf", "csv",
        "jpg", "jpeg", "png", "bmp", "tif", "tiff");
    public static final String DISALLOWED_FILE_TYPE_ERROR = "Your upload contains a disallowed file type";
    public static final String ALLOWED_FILE_TYPE_GUIDANCE =
        "The selected file must be a DOC/DOT/DOCX/DOTX, XLS/XLT/XLA/XLSX/XLTX/XLSB, "
        + "PPT/POT/PPS/PPA/PPTX/POTX/PPSX, PDF, TXT/RTF/CSV, JPG/JPEG, PNG, BMP, TIF/TIFF";

    // Messages shown when a required upload is missing. Held here so each page and its tests reference a
    // single source of truth rather than repeating the literal text.
    public static final String NOTICE_DOCUMENT_REQUIRED =
        "You must upload a copy of the notice served";
    public static final String TENANCY_LICENCE_DOCUMENT_REQUIRED =
        "You must upload a copy of the tenancy or licence agreement";
    public static final String RENT_STATEMENT_REQUIRED =
        "You must upload the rent statement";
    public static final String ADDITIONAL_DOCUMENT_REQUIRED =
        "You must upload a document";
    public static final String ENERGY_PERFORMANCE_CERTIFICATE_REQUIRED =
        "You must upload a copy of the energy performance certificate";
    public static final String GAS_SAFETY_REPORT_REQUIRED =
        "You must upload a copy of the current gas safety report";
    public static final String ELECTRICAL_INSTALLATION_REPORT_REQUIRED =
        "You must upload a copy of the current Electrical Installation Condition Report (EICR)";

    private static final List<String> DISALLOWED_FILE_TYPE_ERRORS =
        List.of(DISALLOWED_FILE_TYPE_ERROR, ALLOWED_FILE_TYPE_GUIDANCE);

    private final FeatureToggleService featureToggleService;
    private final UploadSizeLookup uploadSizeLookup;
    private long maxFileBytes = 10L * 1024 * 1024;
    private long maxTotalBytes = 50L * 1024 * 1024;

    @Autowired
    public FileUploadValidationService(FeatureToggleService featureToggleService, UploadSizeLookup uploadSizeLookup) {
        this.featureToggleService = featureToggleService;
        this.uploadSizeLookup = uploadSizeLookup;
    }

    public FileUploadValidationService(FeatureToggleService featureToggleService) {
        this(featureToggleService, document -> OptionalLong.empty());
    }

    /** The largest single upload, in bytes. */
    @Value("${bulk-print.upload-limits.max-file-bytes:10485760}")
    void setMaxFileBytes(long maxFileBytes) {
        this.maxFileBytes = maxFileBytes;
    }

    /** The largest total of the uploads on one page, in bytes. */
    @Value("${bulk-print.upload-limits.max-total-bytes:52428800}")
    void setMaxTotalBytes(long maxTotalBytes) {
        this.maxTotalBytes = maxTotalBytes;
    }

    public List<String> validateDocuments(List<ListValue<Document>> documents) {
        if (!newDocumentValidationEnabled() || CollectionUtils.isEmpty(documents)) {
            return List.of();
        }

        List<Document> uploads = documents.stream().map(ListValue::getValue).filter(Objects::nonNull).toList();
        List<String> errors = new ArrayList<>(disallowedFileErrors(uploads.stream().map(Document::getFilename)));
        errors.addAll(sizeErrors(uploads));
        return errors;
    }

    /**
     * Validates one or more document uploads that appear together on one page. Each upload contributes its
     * {@code missingMessage} when it is required but empty, and the disallowed-file-type error is reported
     * at most once across all uploads. New uploads on a page are added by declaring another
     * {@link ConditionalDocumentUpload} rather than by adding more branching logic in the page callback.
     */
    public List<String> validateConditionalDocuments(List<ConditionalDocumentUpload> uploads) {
        if (!newDocumentValidationEnabled()) {
            return List.of();
        }

        List<String> errors = new ArrayList<>();
        boolean hasDisallowedFile = false;
        List<Document> onPage = new ArrayList<>();

        for (ConditionalDocumentUpload upload : uploads) {
            if (upload.required() && CollectionUtils.isEmpty(upload.documents())) {
                errors.add(upload.missingMessage());
            }
            if (!CollectionUtils.isEmpty(upload.documents())) {
                List<Document> documents = upload.documents().stream()
                    .map(ListValue::getValue).filter(Objects::nonNull).toList();
                onPage.addAll(documents);
                hasDisallowedFile = hasDisallowedFile
                    || !disallowedFileErrors(documents.stream().map(Document::getFilename)).isEmpty();
            }
        }

        if (hasDisallowedFile) {
            errors.addAll(DISALLOWED_FILE_TYPE_ERRORS);
        }
        errors.addAll(sizeErrors(onPage));
        return errors;
    }

    /**
     * A single document upload on a page: its uploaded {@code documents}, whether it is currently
     * {@code required} (for example because the caseworker confirmed they can provide it), and the
     * {@code missingMessage} to show when it is required but nothing has been uploaded.
     */
    public record ConditionalDocumentUpload(
        boolean required,
        List<ListValue<Document>> documents,
        String missingMessage) {
    }

    private List<String> validateAdditionalDocuments(List<ListValue<AdditionalDocument>> additionalDocuments) {
        if (CollectionUtils.isEmpty(additionalDocuments)) {
            return List.of();
        }

        return disallowedFileErrors(ListValueUtils.unwrapListItems(additionalDocuments).stream()
            .filter(Objects::nonNull)
            .map(AdditionalDocument::getDocument)
            .filter(Objects::nonNull)
            .map(Document::getFilename));
    }

    private List<String> disallowedFileErrors(Stream<String> filenames) {
        return filenames.anyMatch(this::isDisallowed) ? DISALLOWED_FILE_TYPE_ERRORS : List.of();
    }

    private boolean newDocumentValidationEnabled() {
        return featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_2);
    }

    /**
     * Validates a required additional-document upload. Returns the given {@code requiredMessage} when no
     * document has been uploaded or type is missing, otherwise applies the standard disallowed-file-type validation.
     */
    public List<String> validateRequiredAdditionalDocuments(
        List<ListValue<AdditionalDocument>> additionalDocuments, String requiredMessage) {
        if (!newDocumentValidationEnabled()) {
            return List.of();
        }
        if (CollectionUtils.isEmpty(additionalDocuments)) {
            return List.of(requiredMessage);
        }
        List<String> errors = new ArrayList<>();
        if (ListValueUtils.unwrapListItems(additionalDocuments).stream()
            .anyMatch(doc -> doc == null
                        || doc.getDocument() == null
                        || doc.getDocumentType() == null
                        || doc.getDocumentType().getValue() == null)) {
            errors.add(requiredMessage);
        }
        errors.addAll(validateAdditionalDocuments(additionalDocuments));
        errors.addAll(sizeErrors(ListValueUtils.unwrapListItems(additionalDocuments).stream()
            .filter(Objects::nonNull)
            .map(AdditionalDocument::getDocument)
            .filter(Objects::nonNull)
            .toList()));
        return errors;
    }

    /**
     * With {@link FeatureFlag#EVIDENCE_UPLOAD_LIMITS} on: an error for any upload over the single-file limit, and one
     * when the uploads together are over the total. A size that cannot be read counts as within the limits.
     */
    private List<String> sizeErrors(List<Document> uploads) {
        if (uploads.isEmpty() || !featureToggleService.isEnabled(FeatureFlag.EVIDENCE_UPLOAD_LIMITS)) {
            return List.of();
        }
        List<String> errors = new ArrayList<>();
        long total = 0;
        boolean tooLarge = false;
        for (Document upload : uploads) {
            OptionalLong size = uploadSizeLookup.sizeOf(upload);
            if (size.isPresent()) {
                total += size.getAsLong();
                tooLarge = tooLarge || size.getAsLong() > maxFileBytes;
            }
        }
        if (tooLarge) {
            errors.add(fileTooLargeError());
        }
        if (total > maxTotalBytes) {
            errors.add(filesTooLargeError());
        }
        return errors;
    }

    /** The message for an upload over the single-file limit. */
    public String fileTooLargeError() {
        return "The selected file must be smaller than " + megabytes(maxFileBytes)
            + ". Scan documents in black and white, or split a large document into smaller files.";
    }

    /** The message for uploads over the total limit together. */
    public String filesTooLargeError() {
        return "The selected files must be smaller than " + megabytes(maxTotalBytes)
            + " in total. Remove a file or reduce the size of the files.";
    }

    private static String megabytes(long bytes) {
        return bytes / (1024 * 1024) + "MB";
    }

    private boolean isDisallowed(String filename) {
        return !ALLOWED_FILE_EXTENSIONS.contains(getExtension(filename));
    }

    private String getExtension(String filename) {
        if (filename == null) {
            return "";
        }
        int lastDotIndex = filename.lastIndexOf('.');
        if (lastDotIndex < 0 || lastDotIndex == filename.length() - 1) {
            return "";
        }
        return filename.substring(lastDotIndex + 1).toLowerCase(Locale.UK);
    }
}
