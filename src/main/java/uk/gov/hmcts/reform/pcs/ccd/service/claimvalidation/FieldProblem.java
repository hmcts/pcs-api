package uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation;

import java.util.Objects;

/**
 * One answer that fails a claim rule: the field, named as the property of the shared claim type that holds it
 * ({@code null} for the object itself), and how it fails. Each journey words it its own way.
 */
public record FieldProblem(String field, Kind kind) {

    public enum Kind {
        REQUIRED,
        TOO_LONG,
        INVALID_FORMAT,
        // A date that has to be before today is today or later
        NOT_IN_PAST
    }

    public static FieldProblem required(String field) {
        return new FieldProblem(field, Kind.REQUIRED);
    }

    public static FieldProblem tooLong(String field) {
        return new FieldProblem(field, Kind.TOO_LONG);
    }

    public static FieldProblem invalidFormat(String field) {
        return new FieldProblem(field, Kind.INVALID_FORMAT);
    }

    public static FieldProblem notInPast(String field) {
        return new FieldProblem(field, Kind.NOT_IN_PAST);
    }

    public boolean is(String field, Kind kind) {
        return Objects.equals(this.field, field) && this.kind == kind;
    }
}
