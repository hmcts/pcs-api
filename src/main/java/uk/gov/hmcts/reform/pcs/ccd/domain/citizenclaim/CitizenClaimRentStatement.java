package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.type.ListValue;

import java.util.List;

/**
 * Draft only: the answers the citizen journey asks to work out the daily rent of an unusual payment pattern and to
 * lay out a rent statement it creates. None of them is claim data.
 */
@Builder(toBuilder = true)
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CitizenClaimRentStatement {

    // Asked when the rent frequency is Other
    private CitizenClaimRentPaymentPattern rentPaymentPattern;

    private Integer rentIntervalCount;

    private CitizenClaimRentIntervalUnit rentIntervalUnit;

    private Integer rentDueDay;

    private CitizenClaimWeekday rentDueWeekday;

    private List<ListValue<CitizenClaimRentPeriodEntry>> rentHistoryTable;
}
