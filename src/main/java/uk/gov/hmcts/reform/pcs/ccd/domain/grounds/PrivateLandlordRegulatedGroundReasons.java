package uk.gov.hmcts.reform.pcs.ccd.domain.grounds;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.api.TypedPropertyGetter;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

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

    /**
     * The reason field for each ground that has one, in the order the grounds pages list them.
     */
    public static final Map<PrivateLandlordRegulatedGround, ReasonField> REASON_FIELDS =
        Collections.unmodifiableMap(new EnumMap<>(Map.ofEntries(
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_11,
                      PrivateLandlordRegulatedGroundReasons::getGround11),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_12,
                      PrivateLandlordRegulatedGroundReasons::getGround12),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_13,
                      PrivateLandlordRegulatedGroundReasons::getGround13),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_14,
                      PrivateLandlordRegulatedGroundReasons::getGround14),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_15,
                      PrivateLandlordRegulatedGroundReasons::getGround15),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_16,
                      PrivateLandlordRegulatedGroundReasons::getGround16),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_20,
                      PrivateLandlordRegulatedGroundReasons::getGround20),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_1,
                      PrivateLandlordRegulatedGroundReasons::getGround1),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_2,
                      PrivateLandlordRegulatedGroundReasons::getGround2),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_3,
                      PrivateLandlordRegulatedGroundReasons::getGround3),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_4,
                      PrivateLandlordRegulatedGroundReasons::getGround4),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_5,
                      PrivateLandlordRegulatedGroundReasons::getGround5),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_6,
                      PrivateLandlordRegulatedGroundReasons::getGround6),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_8,
                      PrivateLandlordRegulatedGroundReasons::getGround8),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_9,
                      PrivateLandlordRegulatedGroundReasons::getGround9),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_10,
                      PrivateLandlordRegulatedGroundReasons::getGround10),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_10A,
                      PrivateLandlordRegulatedGroundReasons::getGround10A)
        )));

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

    public String reasonFor(PrivateLandlordRegulatedGround ground) {
        ReasonField getter = REASON_FIELDS.get(ground);
        return getter == null ? null : getter.get(this);
    }

    /**
     * The getter of one ground’s reason field.
     */
    public interface ReasonField extends TypedPropertyGetter<PrivateLandlordRegulatedGroundReasons, String> {
    }

}
