package uk.gov.hmcts.reform.pcs.sdp;

enum ExportMode {
    DELTA,
    FULL;

    int nextSnapshotVersion(Integer currentVersion) {
        if (this == FULL) {
            return 1;
        }
        return currentVersion == null ? 1 : currentVersion + 1;
    }
}
