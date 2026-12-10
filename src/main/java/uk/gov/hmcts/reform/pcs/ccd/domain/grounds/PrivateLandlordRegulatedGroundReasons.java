package uk.gov.hmcts.reform.pcs.ccd.domain.grounds;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.api.TypedPropertyGetter;

import java.util.function.BiConsumer;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.TextArea;
import static uk.gov.hmcts.reform.pcs.ccd.domain.constants.ReasonForPossessionHintText.REASON_FOR_POSSESSION_HINT_TEXT;

/**
 * A legal representative’s reasons for each regulated tenancy ground.
 */
@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonNaming(PropertyNamingStrategies.UpperCamelCaseStrategy.class)
public class PrivateLandlordRegulatedGroundReasons {

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Returning owner occupier (ground 11))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground11;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Landlord’s retirement home (ground 12))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground12;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Holiday let (ground 13))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground13;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Student let (ground 14))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground14;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Minister of religion (ground 15))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground15;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Agricultural employee (ground 16))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground16;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Letting by armed forces personnel (ground 20))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground20;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Rent arrears or breach of the tenancy (ground 1))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground1;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Nuisance, annoyance, illegal or immoral use of the property (ground 2))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground2;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Deterioration in the condition of the property (ground 3))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground3;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Deterioration of furniture (ground 4))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground4;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Tenant’s notice to quit (ground 5))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground5;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Assignment or sublet without consent (ground 6))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground6;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Former employee of the landlord (ground 8))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground8;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Occupation by landlord or family member (ground 9))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground9;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Tenant has overcharged subtenant (ground 10))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground10;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "No right to rent (ground 10A))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground10A;

    public void setReasonFor(PrivateLandlordRegulatedGround ground, String reason) {
        BiConsumer<PrivateLandlordRegulatedGroundReasons, String> setter =
            PrivateLandlordRegulatedGroundReasonsFields.REASON_SETTERS.get(ground);
        if (setter != null) {
            setter.accept(this, reason);
        }
    }

    public String reasonFor(PrivateLandlordRegulatedGround ground) {
        ReasonField getter = PrivateLandlordRegulatedGroundReasonsFields.REASON_FIELDS.get(ground);
        return getter == null ? null : getter.get(this);
    }

    /**
     * The getter of one ground’s reason field.
     */
    public interface ReasonField extends TypedPropertyGetter<PrivateLandlordRegulatedGroundReasons, String> {
    }

}
