package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.doctoolkit.DocSource;
import uk.gov.hmcts.ccd.sdk.doctoolkit.DocToolkit;
import uk.gov.hmcts.ccd.sdk.doctoolkit.DocToolkitException;
import uk.gov.hmcts.ccd.sdk.doctoolkit.PdfPart;
import uk.gov.hmcts.ccd.sdk.doctoolkit.PdfRequest;
import uk.gov.hmcts.ccd.sdk.doctoolkit.PdfResult;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.FailureReason;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Function;

/**
 * The static blank forms appended to defendant claim packs, converted to the bulk print standard once per instance
 * rather than in every pack. Each is kept as a file on local disk and added to letters unchanged.
 */
@Service
public class PrintReadyBlankForms {

    private static final String APPLICATION_PDF = "application/pdf";

    /** A blank form, and the file name it is converted and reported under. */
    @Getter
    @RequiredArgsConstructor
    public enum BlankForm {
        DEFENCE("ONC-002R-defence-form.pdf", BlankClaimPackFormsProvider::getBlankResponseForm),
        DEFENCE_WELSH("ONC-002RW-defence-form-welsh.pdf", BlankClaimPackFormsProvider::getBlankResponseFormWelsh),
        COUNTERCLAIM("ONC-003-counterclaim.pdf", BlankClaimPackFormsProvider::getBlankCounterclaimForm),
        COUNTERCLAIM_WELSH("ONC-003-counterclaim-welsh.pdf",
            BlankClaimPackFormsProvider::getBlankCounterclaimFormWelsh);

        private final String fileName;
        private final Function<BlankClaimPackFormsProvider, byte[]> content;
    }

    private final BlankClaimPackFormsProvider forms;
    private final DocToolkit docToolkit;
    private final Map<BlankForm, Path> converted = new EnumMap<>(BlankForm.class);
    private Path directory;

    public PrintReadyBlankForms(BlankClaimPackFormsProvider forms, DocToolkit docToolkit) {
        this.forms = forms;
        this.docToolkit = docToolkit;
    }

    /**
     * The form as a letter part: print-ready already, so the letter includes it unchanged. The first call for a form
     * converts it; a converted file that has since gone, for example cleared from temporary space, is converted again.
     */
    public synchronized PdfPart part(BlankForm form) {
        Path file = converted.get(form);
        if (file == null || !Files.isRegularFile(file)) {
            file = convert(form);
            converted.put(form, file);
        }
        return PdfPart.builder(DocSource.file(file, form.getFileName(), APPLICATION_PDF)).unchanged().build();
    }

    private Path convert(BlankForm form) {
        PdfRequest request = PdfRequest.builder(form.getFileName())
            .document(DocSource.bytes(form.getContent().apply(forms), form.getFileName(), APPLICATION_PDF))
            .print(BulkPrintLetterAssembler.PRINT_OPTIONS)
            .build();
        try (PdfResult result = docToolkit.render(request)) {
            return Files.copy(result.file(), directory().resolve(form.name() + ".pdf"),
                StandardCopyOption.REPLACE_EXISTING);
        } catch (DocToolkitException e) {
            throw new BulkPrintMergeException(FailureReason.MERGE_FAILED,
                "Failed to convert blank form " + form.getFileName() + ": " + e.getMessage(), e);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to keep the converted blank form " + form.getFileName(), e);
        }
    }

    private Path directory() throws IOException {
        if (directory == null || !Files.isDirectory(directory)) {
            directory = Files.createTempDirectory("pcs-blank-forms-",
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
        }
        return directory;
    }
}
