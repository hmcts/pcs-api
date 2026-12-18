package uk.gov.hmcts.reform.pcs.exception;

import lombok.Getter;

import java.util.List;

/**
 * A request about a paper scan that its state refuses, with the reasons for the caseworker.
 */
@Getter
public class PaperScanConflictException extends RuntimeException {

    private final List<String> errors;

    public PaperScanConflictException(String error) {
        super(error);
        this.errors = List.of(error);
    }
}
