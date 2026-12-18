package uk.gov.hmcts.reform.pcs.controllers;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.lang.Nullable;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import uk.gov.hmcts.reform.pcs.exception.AccessCodeAlreadyUsedException;
import uk.gov.hmcts.reform.pcs.exception.CaseAccessException;
import uk.gov.hmcts.reform.pcs.exception.CaseAssignmentException;
import uk.gov.hmcts.reform.pcs.exception.CaseNotFoundException;
import uk.gov.hmcts.reform.pcs.exception.FeePaymentNotFoundException;
import uk.gov.hmcts.reform.pcs.exception.IdamException;
import uk.gov.hmcts.reform.pcs.exception.InvalidAccessCodeException;
import uk.gov.hmcts.reform.pcs.exception.InvalidAuthTokenException;
import uk.gov.hmcts.reform.pcs.exception.InvalidPartyForAccessCodeException;
import uk.gov.hmcts.reform.pcs.exception.TooManyAccessCodeAttemptsException;

@Slf4j
@ControllerAdvice
public class RestExceptionHandler extends ResponseEntityExceptionHandler {

    private final UpstreamThrottling upstreamThrottling;

    public RestExceptionHandler(UpstreamThrottling upstreamThrottling) {
        this.upstreamThrottling = upstreamThrottling;
    }

    @ExceptionHandler(CaseNotFoundException.class)
    public ResponseEntity<Error> handleCaseNotFoundException(CaseNotFoundException caseNotFoundException) {
        log.error("Case not found", caseNotFoundException);
        return ResponseEntity
            .status(HttpStatus.NOT_FOUND)
            .body(new Error("Case not found"));
    }

    @ExceptionHandler(FeePaymentNotFoundException.class)
    public ResponseEntity<Error> handleFeePaymentNotFoundException(FeePaymentNotFoundException ex) {
        log.error("Fee payment not found", ex);
        return ResponseEntity
            .status(HttpStatus.NOT_FOUND)
            .body(new Error("Fee payment not found"));
    }

    @ExceptionHandler(InvalidAccessCodeException.class)
    public ResponseEntity<Error> handleInvalidAccessCode(InvalidAccessCodeException ex) {
        log.error("Invalid access code validation attempt", ex);
        return ResponseEntity
            .status(HttpStatus.BAD_REQUEST)
            .body(new Error("Invalid access code"));
    }

    @ExceptionHandler(InvalidPartyForAccessCodeException.class)
    public ResponseEntity<Error> handleInvalidParty(InvalidPartyForAccessCodeException ex) {
        log.error("Party validation failed", ex);
        return ResponseEntity
            .status(HttpStatus.NOT_FOUND)
            .body(new Error("Party not found"));
    }

    @ExceptionHandler(InvalidAuthTokenException.class)
    public ResponseEntity<Error> handleInvalidAuth(InvalidAuthTokenException ex) {
        log.error("Invalid authentication token", ex);
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new Error("Invalid authentication token"));
    }

    @ExceptionHandler(CaseAccessException.class)
    public ResponseEntity<Error> handleCaseAccess(CaseAccessException ex) {
        log.error("Case access denied", ex);
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new Error("Access denied"));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Error> handleConflict(IllegalStateException ex) {
        log.error("Conflict state detected", ex);
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new Error("Conflict state detected"));
    }

    @ExceptionHandler(AccessCodeAlreadyUsedException.class)
    public ResponseEntity<Error> handleAccessCodeAlreadyUsed(AccessCodeAlreadyUsedException ex) {
        log.error("Access code already used", ex);
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new Error("Access code already used"));
    }

    @ExceptionHandler(TooManyAccessCodeAttemptsException.class)
    public ResponseEntity<Error> handleTooManyAccessCodeAttempts(TooManyAccessCodeAttemptsException ex) {
        return ResponseEntity
            .status(HttpStatus.TOO_MANY_REQUESTS)
            .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfterSeconds()))
            .body(new Error("Too many access code attempts"));
    }

    @ExceptionHandler(CaseAssignmentException.class)
    public ResponseEntity<Error> handleCaseAssignmentException(CaseAssignmentException ex) {
        log.error("Case assignment failed", ex);
        return ResponseEntity
            .status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(new Error("Case assignment failed"));
    }

    @ExceptionHandler(IdamException.class)
    public ResponseEntity<Error> handleIdamException(IdamException ex) {
        log.error("IDAM call failed", ex);
        if (upstreamThrottling.isUpstreamUnavailable(ex)) {
            return ResponseEntity
                .status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER, upstreamThrottling.retryAfterSeconds())
                .body(new Error("Authentication service temporarily unavailable, please retry"));
        }
        // Generic message to avoid leaking upstream OAuth2 error descriptions / internal URLs.
        return ResponseEntity
            .status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(new Error("Authentication service error"));
    }

    @Override
    @Nullable
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        log.error("Validation failed for request", ex);
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(new Error("Invalid data"));
    }

    @Override
    @Nullable
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        log.error("Request body is missing or could not be parsed", ex);
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(new Error("Invalid data"));
    }

    public record Error(String message) {}

}
