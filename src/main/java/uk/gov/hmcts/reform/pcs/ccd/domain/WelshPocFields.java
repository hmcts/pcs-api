package uk.gov.hmcts.reform.pcs.ccd.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.type.FieldType;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;

import java.time.LocalDate;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.DynamicRadioList;

/**
 * Fields for the Welsh translation proofs of concept. Not for merge.
 *
 * <p>Unwrapped into {@link PCSCase} without a prefix, so each field keeps the CCD field ID it had when it sat on
 * PCSCase directly.
 */
@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
public class WelshPocFields {

    // Welsh Yes/No context proof of concept.
    // YesOrNo radios are translated using the label's yes/no columns; VerticalYesNo (FixedRadioList) radios
    // are not.
    @CCD(label = "Welsh Placeholder YesNo 1", searchable = false)
    private YesOrNo welshPlaceholderYesNo1;

    @CCD(label = "Welsh Placeholder YesNo 2", searchable = false)
    private YesOrNo welshPlaceholderYesNo2;

    @CCD(label = "Welsh Placeholder VerticalYesNo 1", searchable = false)
    private VerticalYesNo welshPlaceholderVerticalYesNo1;

    @CCD(label = "Welsh Placeholder VerticalYesNo 2", searchable = false)
    private VerticalYesNo welshPlaceholderVerticalYesNo2;

    // Welsh dynamic list interpolation proof of concept.
    // ExUI fills in ${} placeholders in field labels but not in dynamic list option labels.
    @CCD(
        label = "TEST- Welsh Placeholder dynamic list question",
        typeOverride = DynamicRadioList,
        searchable = false
    )
    private DynamicStringList welshPocDynamicRadioList;

    @CCD(label = "TEST- Welsh Placeholder GA rank", searchable = false)
    private String welshPocGaRank;

    @CCD(label = "TEST- Welsh Placeholder party rank", searchable = false)
    private String welshPocPartyRank;

    @CCD(label = "TEST- Welsh Placeholder submitted date", searchable = false)
    private LocalDate welshPocSubmittedDate;

    // Welsh fee confirmation proof of concept. A fee in pence for ${welshPocFeeAmount} to point at.
    @CCD(label = "TEST- Welsh Placeholder fee amount", typeOverride = FieldType.MoneyGBP, searchable = false)
    private String welshPocFeeAmount;

    /**
     * Returns the case's PoC fields, creating them first if the case has none yet.
     */
    public static WelshPocFields of(PCSCase pcsCase) {
        if (pcsCase.getWelshPocFields() == null) {
            pcsCase.setWelshPocFields(new WelshPocFields());
        }
        return pcsCase.getWelshPocFields();
    }
}
