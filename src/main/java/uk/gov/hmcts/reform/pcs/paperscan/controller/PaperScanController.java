package uk.gov.hmcts.reform.pcs.paperscan.controller;

import feign.FeignException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.service.UserRoleService;
import uk.gov.hmcts.reform.pcs.ccd.service.UserRoles;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.LetterDocumentFetcher;
import uk.gov.hmcts.reform.pcs.controllers.RestExceptionHandler;
import uk.gov.hmcts.reform.pcs.exception.PaperScanConflictException;
import uk.gov.hmcts.reform.pcs.exception.ScanNotFoundException;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewService;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewStart;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanService;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanSnapshot;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanDocumentAccess;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanSnapshot;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.CaseworkerRoles.CASEWORKER_ROLES;

/**
 * The paper claim journey in pcs-frontend, before there is a case: the caseworker uploads a scan, which is read, then
 * checks and corrects what was read. Only the caseworker who uploaded a scan can see or change it.
 */
@RestController
@RequestMapping("/paper-scans")
@RequiredArgsConstructor
@Tag(name = "Paper scans", description = "Paper claims being read and reviewed before a case is created")
public class PaperScanController {

    static final String REQUEST_NOT_READABLE = "The request could not be read.";

    private final UserRoleService userRoleService;
    private final PaperScanService paperScanService;
    private final PaperClaimReviewService reviewService;
    private final ScanDocumentAccess documentAccess;
    private final LetterDocumentFetcher documentFetcher;

    public record NewScan(DocumentReference document) {
    }

    public record DocumentReference(String url, String binaryUrl, String filename, String hashToken) {
    }

    public record ScanCreated(String scanId) {
    }

    public record ScanStatus(String scanId, String status, String failureReason, String caseReference) {
    }

    public record Errors(List<String> errors) {
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Upload a scanned paper claim", security = {
        @SecurityRequirement(name = "AuthorizationToken"), @SecurityRequirement(name = "ServiceAuthorization")})
    public ResponseEntity<?> create(
        @RequestHeader("Authorization") String authorization,
        @Parameter(description = "Service-to-Service (S2S) authorization token", required = true)
        @RequestHeader("ServiceAuthorization") String s2sToken,
        @RequestBody NewScan request) {

        Optional<String> userId = caseworkerId();
        if (userId.isEmpty()) {
            return forbidden();
        }
        DocumentReference document = request == null ? null : request.document();
        Optional<ScanDocumentAccess.DocumentLinks> links = document == null || StringUtils.isBlank(document.url())
            || StringUtils.isBlank(document.binaryUrl()) ? Optional.empty()
            : documentAccess.verifiedLinks(document.url(), document.binaryUrl());
        if (links.isEmpty()) {
            return ResponseEntity.badRequest().body(new Errors(List.of("Upload the scanned claim again.")));
        }

        UUID documentId = DocumentEntity.dmStoreDocumentId(links.get().url()).orElseThrow();
        Optional<PaperScanSnapshot> existing = paperScanService.findForDocument(documentId);
        if (existing.isEmpty()) {
            try {
                UUID scanId = paperScanService.create(userId.get(), links.get().url(), links.get().binaryUrl(),
                                                      document.filename(), document.hashToken());
                return ResponseEntity.status(HttpStatus.CREATED).body(new ScanCreated(scanId.toString()));
            } catch (DataIntegrityViolationException e) {
                existing = paperScanService.findForDocument(documentId);
            }
        }
        return existing.filter(scan -> scan.createdBy().equals(userId.get()))
            .<ResponseEntity<?>>map(scan -> ResponseEntity.ok(new ScanCreated(scan.id().toString())))
            .orElseGet(() -> ResponseEntity.badRequest().body(new Errors(List.of("Upload the scanned claim again."))));
    }

    @GetMapping(value = "/{scanId}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Where a scan is up to", security = {
        @SecurityRequirement(name = "AuthorizationToken"), @SecurityRequirement(name = "ServiceAuthorization")})
    public ResponseEntity<?> status(
        @RequestHeader("Authorization") String authorization,
        @RequestHeader("ServiceAuthorization") String s2sToken,
        @PathVariable UUID scanId) {

        return owned(authorization, scanId, scan -> ResponseEntity.ok(new ScanStatus(
            scan.id().toString(), scan.status().name(), scan.failureReason(),
            scan.caseReference() == null ? null : scan.caseReference().toString())));
    }

    @GetMapping(value = "/{scanId}/review", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "What the review of a scan starts with", security = {
        @SecurityRequirement(name = "AuthorizationToken"), @SecurityRequirement(name = "ServiceAuthorization")})
    public ResponseEntity<?> review(
        @RequestHeader("Authorization") String authorization,
        @RequestHeader("ServiceAuthorization") String s2sToken,
        @PathVariable UUID scanId) {

        return owned(authorization, scanId, scan -> {
            PaperClaimReviewStart start = reviewService.review(scan);
            return ResponseEntity.ok(start);
        });
    }

    // No produces: a refusal has no body, as a JSON one could not be written to a client that asked for a PDF.
    @GetMapping("/{scanId}/document")
    @Operation(summary = "The scanned PDF", security = {
        @SecurityRequirement(name = "AuthorizationToken"), @SecurityRequirement(name = "ServiceAuthorization")})
    public ResponseEntity<?> document(
        @RequestHeader("Authorization") String authorization,
        @RequestHeader("ServiceAuthorization") String s2sToken,
        @PathVariable UUID scanId) {

        Optional<String> userId = caseworkerId();
        if (userId.isEmpty()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        PaperScanSnapshot scan = paperScanService.findOwnedBy(scanId, userId.get())
            .orElseThrow(() -> new ScanNotFoundException(scanId));
        if (scan.documentId() == null) {
            return ResponseEntity.notFound().build();
        }
        try {
            return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header("Content-Disposition", "inline")
                .body(documentFetcher.fetchBytes(scan.documentId()));
        } catch (FeignException.NotFound | FeignException.Forbidden e) {
            return ResponseEntity.notFound().build();
        }
    }

    @PutMapping(value = "/{scanId}/answers", consumes = MediaType.APPLICATION_JSON_VALUE,
        produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Save the answers the caseworker confirmed", security = {
        @SecurityRequirement(name = "AuthorizationToken"), @SecurityRequirement(name = "ServiceAuthorization")})
    public ResponseEntity<?> saveAnswers(
        @RequestHeader("Authorization") String authorization,
        @RequestHeader("ServiceAuthorization") String s2sToken,
        @PathVariable UUID scanId,
        @RequestBody(required = false) PaperClaimReviewRequest request) {

        return owned(authorization, scanId, scan -> {
            List<String> errors = reviewService.saveAnswers(scan, request);
            return errors.isEmpty() ? ResponseEntity.ok().body(java.util.Map.of())
                : ResponseEntity.badRequest().body(new Errors(errors));
        });
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Errors> handleUnreadableBody() {
        return ResponseEntity.badRequest().body(new Errors(List.of(REQUEST_NOT_READABLE)));
    }

    @ExceptionHandler(ScanNotFoundException.class)
    public ResponseEntity<Void> handleNotFound() {
        return ResponseEntity.notFound().build();
    }

    @ExceptionHandler(PaperScanConflictException.class)
    public ResponseEntity<Errors> handleConflict(PaperScanConflictException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new Errors(e.getErrors()));
    }

    private ResponseEntity<?> owned(String authorization, UUID scanId,
                                    java.util.function.Function<PaperScanSnapshot, ResponseEntity<?>> action) {
        Optional<String> userId = caseworkerId();
        if (userId.isEmpty()) {
            return forbidden();
        }
        PaperScanSnapshot scan = paperScanService.findOwnedBy(scanId, userId.get())
            .orElseThrow(() -> new ScanNotFoundException(scanId));
        return action.apply(scan);
    }

    // The hearing-centre roles are organisational roles in AM, which the user's IDAM roles do not include.
    private Optional<String> caseworkerId() {
        UserRoles user = userRoleService.getCurrentUserOrganisationalRoles();
        boolean caseworker = Arrays.stream(CASEWORKER_ROLES).map(UserRole::getRole).anyMatch(user.roles()::contains);
        return caseworker ? Optional.of(user.userId()) : Optional.empty();
    }

    private static ResponseEntity<RestExceptionHandler.Error> forbidden() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new RestExceptionHandler.Error("Access denied"));
    }
}
