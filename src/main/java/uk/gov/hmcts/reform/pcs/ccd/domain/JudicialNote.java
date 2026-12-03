package uk.gov.hmcts.reform.pcs.ccd.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class JudicialNote {

    private String note;

    private String createdBy;

    private LocalDateTime createdOn;

    private String amendedBy;

    private LocalDateTime amendedOn;

}
