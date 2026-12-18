package uk.gov.hmcts.reform.pcs.sdp;

enum ExportMode {
    DELTA,
    FULL;

    String filenameSegment() {
        return this == FULL ? "full_" : "delta_";
    }
}
