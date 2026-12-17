package uk.gov.hmcts.reform.pcs.paperscan.task;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ScanExtractionTaskData {

    private String caseReference;

    private int pollCount;
}
