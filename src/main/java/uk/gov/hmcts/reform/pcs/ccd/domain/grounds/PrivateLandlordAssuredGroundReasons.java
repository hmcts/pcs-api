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
 * A legal representative’s reasons for each private landlord assured tenancy ground, except the rent arrears
 * grounds, which need none.
 */
@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonNaming(PropertyNamingStrategies.UpperCamelCaseStrategy.class)
public class PrivateLandlordAssuredGroundReasons {

    /**
     * The reason field for each ground that has one, in the order the grounds pages list them.
     */
    public static final Map<PrivateLandlordAssuredGround, ReasonField> REASON_FIELDS =
        Collections.unmodifiableMap(new EnumMap<>(Map.ofEntries(
            Map.entry(PrivateLandlordAssuredGround.GROUND_1,
                      PrivateLandlordAssuredGroundReasons::getGround1),
            Map.entry(PrivateLandlordAssuredGround.GROUND_1A,
                      PrivateLandlordAssuredGroundReasons::getGround1A),
            Map.entry(PrivateLandlordAssuredGround.GROUND_1B,
                      PrivateLandlordAssuredGroundReasons::getGround1B),
            Map.entry(PrivateLandlordAssuredGround.GROUND_2,
                      PrivateLandlordAssuredGroundReasons::getGround2),
            Map.entry(PrivateLandlordAssuredGround.GROUND_2ZA,
                      PrivateLandlordAssuredGroundReasons::getGround2ZA),
            Map.entry(PrivateLandlordAssuredGround.GROUND_2ZB,
                      PrivateLandlordAssuredGroundReasons::getGround2ZB),
            Map.entry(PrivateLandlordAssuredGround.GROUND_2ZC,
                      PrivateLandlordAssuredGroundReasons::getGround2ZC),
            Map.entry(PrivateLandlordAssuredGround.GROUND_2ZD,
                      PrivateLandlordAssuredGroundReasons::getGround2ZD),
            Map.entry(PrivateLandlordAssuredGround.GROUND_4,
                      PrivateLandlordAssuredGroundReasons::getGround4),
            Map.entry(PrivateLandlordAssuredGround.GROUND_4A,
                      PrivateLandlordAssuredGroundReasons::getGround4A),
            Map.entry(PrivateLandlordAssuredGround.GROUND_5,
                      PrivateLandlordAssuredGroundReasons::getGround5),
            Map.entry(PrivateLandlordAssuredGround.GROUND_5A,
                      PrivateLandlordAssuredGroundReasons::getGround5A),
            Map.entry(PrivateLandlordAssuredGround.GROUND_5B,
                      PrivateLandlordAssuredGroundReasons::getGround5B),
            Map.entry(PrivateLandlordAssuredGround.GROUND_5C,
                      PrivateLandlordAssuredGroundReasons::getGround5C),
            Map.entry(PrivateLandlordAssuredGround.GROUND_5D,
                      PrivateLandlordAssuredGroundReasons::getGround5D),
            Map.entry(PrivateLandlordAssuredGround.GROUND_5E,
                      PrivateLandlordAssuredGroundReasons::getGround5E),
            Map.entry(PrivateLandlordAssuredGround.GROUND_5F,
                      PrivateLandlordAssuredGroundReasons::getGround5F),
            Map.entry(PrivateLandlordAssuredGround.GROUND_5G,
                      PrivateLandlordAssuredGroundReasons::getGround5G),
            Map.entry(PrivateLandlordAssuredGround.GROUND_5H,
                      PrivateLandlordAssuredGroundReasons::getGround5H),
            Map.entry(PrivateLandlordAssuredGround.GROUND_6,
                      PrivateLandlordAssuredGroundReasons::getGround6),
            Map.entry(PrivateLandlordAssuredGround.GROUND_6A,
                      PrivateLandlordAssuredGroundReasons::getGround6A),
            Map.entry(PrivateLandlordAssuredGround.GROUND_6B,
                      PrivateLandlordAssuredGroundReasons::getGround6B),
            Map.entry(PrivateLandlordAssuredGround.GROUND_7,
                      PrivateLandlordAssuredGroundReasons::getGround7),
            Map.entry(PrivateLandlordAssuredGround.GROUND_7A,
                      PrivateLandlordAssuredGroundReasons::getGround7A),
            Map.entry(PrivateLandlordAssuredGround.GROUND_7B,
                      PrivateLandlordAssuredGroundReasons::getGround7B),
            Map.entry(PrivateLandlordAssuredGround.GROUND_9,
                      PrivateLandlordAssuredGroundReasons::getGround9),
            Map.entry(PrivateLandlordAssuredGround.GROUND_12,
                      PrivateLandlordAssuredGroundReasons::getGround12),
            Map.entry(PrivateLandlordAssuredGround.GROUND_13,
                      PrivateLandlordAssuredGroundReasons::getGround13),
            Map.entry(PrivateLandlordAssuredGround.GROUND_14,
                      PrivateLandlordAssuredGroundReasons::getGround14),
            Map.entry(PrivateLandlordAssuredGround.GROUND_14A,
                      PrivateLandlordAssuredGroundReasons::getGround14A),
            Map.entry(PrivateLandlordAssuredGround.GROUND_14ZA,
                      PrivateLandlordAssuredGroundReasons::getGround14ZA),
            Map.entry(PrivateLandlordAssuredGround.GROUND_15,
                      PrivateLandlordAssuredGroundReasons::getGround15),
            Map.entry(PrivateLandlordAssuredGround.GROUND_17,
                      PrivateLandlordAssuredGroundReasons::getGround17),
            Map.entry(PrivateLandlordAssuredGround.GROUND_18,
                      PrivateLandlordAssuredGroundReasons::getGround18),
            Map.entry(PrivateLandlordAssuredGround.OTHER,
                      PrivateLandlordAssuredGroundReasons::getOtherGrounds)
        )));

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Owner occupier (ground 1))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground1;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Sale of dwelling house (ground 1A))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground1A;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Sale of dwelling house that is part of Rent to Buy (ground 1B))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground1B;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Repossession by the landlord’s mortgage lender (ground 2))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground2;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Possession when superior lease ends (ground 2ZA))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground2ZA;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Possession when fixed term superior lease ends (ground 2ZB))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground2ZB;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Possession by superior landlord (ground 2ZC))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground2ZC;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Possession by superior landlord (fixed term) (ground 2ZD))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground2ZD;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Student let (ground 4))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground4;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Properties rented to students for occupation by new students (ground 4A))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground4A;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Property required for minister of religion (ground 5))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground5;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Occupation by agricultural worker (ground 5A))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground5A;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Occupation by person who meets employment requirements (ground 5B))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground5B;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "End of employment by the landlord (ground 5C))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground5C;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "End of employment requirements (ground 5D))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground5D;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Occupation as supported accommodation (ground 5E))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground5E;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Dwelling-house occupied as supported accommodation (ground 5F))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground5F;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Tenancy granted for homelessness duty (ground 5G))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground5G;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Occupation as ‘stepping stone accommodation’ (ground 5H))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground5H;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Property required for redevelopment (ground 6))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground6;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Decant accommodation (ground 6A))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground6A;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Compliance with enforcement action (ground 6B))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground6B;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Death of the tenant (ground 7))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground7;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Antisocial behaviour (ground 7A))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground7A;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Tenant does not have a right to rent (ground 7B))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground7B;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Suitable alternative accommodation (ground 9))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground9;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Breach of tenancy conditions (ground 12))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground12;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Deterioration in the condition of the property (ground 13))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground13;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Nuisance, annoyance, illegal or immoral use of the property (ground 14))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground14;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Domestic violence (ground 14A))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground14A;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Offence during a riot (ground 14ZA))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground14ZA;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Deterioration of furniture (ground 15))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground15;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Tenancy obtained by false statement (ground 17))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground17;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Supported accommodation (ground 18))",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String ground18;

    @CCD(
        searchable = false,
        label = "Give details about your reasons for claiming possession ("
            + "Other grounds)",
        hint = REASON_FOR_POSSESSION_HINT_TEXT,
        typeOverride = TextArea
    )
    private String otherGrounds;

    public String reasonFor(PrivateLandlordAssuredGround ground) {
        ReasonField getter = REASON_FIELDS.get(ground);
        return getter == null ? null : getter.get(this);
    }

    /**
     * The getter of one ground’s reason field.
     */
    public interface ReasonField extends TypedPropertyGetter<PrivateLandlordAssuredGroundReasons, String> {
    }

}
