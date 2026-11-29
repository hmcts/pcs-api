package uk.gov.hmcts.reform.pcs.ccd.renderer.model;

import java.time.Instant;

public record BailiffNote(String noteContent, Instant dateAdded, String addedBy) {
}
