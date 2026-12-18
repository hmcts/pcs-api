package uk.gov.hmcts.reform.pcs.ccd.domain.bailiff;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@AllArgsConstructor
public class AddBailiffNoteRequest {

    private String noteContent;

}
