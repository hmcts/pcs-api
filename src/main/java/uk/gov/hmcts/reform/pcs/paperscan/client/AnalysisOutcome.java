package uk.gov.hmcts.reform.pcs.paperscan.client;

import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.AnalyzeResult;

public record AnalysisOutcome(State state, AnalyzeResult result, String failureReason) {

    public enum State { RUNNING, SUCCEEDED, FAILED }

    public static AnalysisOutcome running() {
        return new AnalysisOutcome(State.RUNNING, null, null);
    }

    public static AnalysisOutcome succeeded(AnalyzeResult result) {
        return new AnalysisOutcome(State.SUCCEEDED, result, null);
    }

    public static AnalysisOutcome failed(String reason) {
        return new AnalysisOutcome(State.FAILED, null, reason);
    }
}
