package uk.gov.hmcts.reform.pcs.ccd.domain.grounds;

import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGroundReasons.ReasonField;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Kept apart from {@link PrivateLandlordAssuredGroundReasons} so the CCD config generator doesn't read the map as a
 * case field.
 */
public final class PrivateLandlordAssuredGroundReasonsFields {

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

    /**
     * The setter of each ground's reason field, so a reason can be written without naming its field.
     */
    public static final Map<PrivateLandlordAssuredGround, BiConsumer<PrivateLandlordAssuredGroundReasons, String>>
        REASON_SETTERS =
        Collections.unmodifiableMap(new EnumMap<>(Map.ofEntries(
            Map.entry(PrivateLandlordAssuredGround.GROUND_1,
                      PrivateLandlordAssuredGroundReasons::setGround1),
            Map.entry(PrivateLandlordAssuredGround.GROUND_1A,
                      PrivateLandlordAssuredGroundReasons::setGround1A),
            Map.entry(PrivateLandlordAssuredGround.GROUND_1B,
                      PrivateLandlordAssuredGroundReasons::setGround1B),
            Map.entry(PrivateLandlordAssuredGround.GROUND_2,
                      PrivateLandlordAssuredGroundReasons::setGround2),
            Map.entry(PrivateLandlordAssuredGround.GROUND_2ZA,
                      PrivateLandlordAssuredGroundReasons::setGround2ZA),
            Map.entry(PrivateLandlordAssuredGround.GROUND_2ZB,
                      PrivateLandlordAssuredGroundReasons::setGround2ZB),
            Map.entry(PrivateLandlordAssuredGround.GROUND_2ZC,
                      PrivateLandlordAssuredGroundReasons::setGround2ZC),
            Map.entry(PrivateLandlordAssuredGround.GROUND_2ZD,
                      PrivateLandlordAssuredGroundReasons::setGround2ZD),
            Map.entry(PrivateLandlordAssuredGround.GROUND_4,
                      PrivateLandlordAssuredGroundReasons::setGround4),
            Map.entry(PrivateLandlordAssuredGround.GROUND_4A,
                      PrivateLandlordAssuredGroundReasons::setGround4A),
            Map.entry(PrivateLandlordAssuredGround.GROUND_5,
                      PrivateLandlordAssuredGroundReasons::setGround5),
            Map.entry(PrivateLandlordAssuredGround.GROUND_5A,
                      PrivateLandlordAssuredGroundReasons::setGround5A),
            Map.entry(PrivateLandlordAssuredGround.GROUND_5B,
                      PrivateLandlordAssuredGroundReasons::setGround5B),
            Map.entry(PrivateLandlordAssuredGround.GROUND_5C,
                      PrivateLandlordAssuredGroundReasons::setGround5C),
            Map.entry(PrivateLandlordAssuredGround.GROUND_5D,
                      PrivateLandlordAssuredGroundReasons::setGround5D),
            Map.entry(PrivateLandlordAssuredGround.GROUND_5E,
                      PrivateLandlordAssuredGroundReasons::setGround5E),
            Map.entry(PrivateLandlordAssuredGround.GROUND_5F,
                      PrivateLandlordAssuredGroundReasons::setGround5F),
            Map.entry(PrivateLandlordAssuredGround.GROUND_5G,
                      PrivateLandlordAssuredGroundReasons::setGround5G),
            Map.entry(PrivateLandlordAssuredGround.GROUND_5H,
                      PrivateLandlordAssuredGroundReasons::setGround5H),
            Map.entry(PrivateLandlordAssuredGround.GROUND_6,
                      PrivateLandlordAssuredGroundReasons::setGround6),
            Map.entry(PrivateLandlordAssuredGround.GROUND_6A,
                      PrivateLandlordAssuredGroundReasons::setGround6A),
            Map.entry(PrivateLandlordAssuredGround.GROUND_6B,
                      PrivateLandlordAssuredGroundReasons::setGround6B),
            Map.entry(PrivateLandlordAssuredGround.GROUND_7,
                      PrivateLandlordAssuredGroundReasons::setGround7),
            Map.entry(PrivateLandlordAssuredGround.GROUND_7A,
                      PrivateLandlordAssuredGroundReasons::setGround7A),
            Map.entry(PrivateLandlordAssuredGround.GROUND_7B,
                      PrivateLandlordAssuredGroundReasons::setGround7B),
            Map.entry(PrivateLandlordAssuredGround.GROUND_9,
                      PrivateLandlordAssuredGroundReasons::setGround9),
            Map.entry(PrivateLandlordAssuredGround.GROUND_12,
                      PrivateLandlordAssuredGroundReasons::setGround12),
            Map.entry(PrivateLandlordAssuredGround.GROUND_13,
                      PrivateLandlordAssuredGroundReasons::setGround13),
            Map.entry(PrivateLandlordAssuredGround.GROUND_14,
                      PrivateLandlordAssuredGroundReasons::setGround14),
            Map.entry(PrivateLandlordAssuredGround.GROUND_14A,
                      PrivateLandlordAssuredGroundReasons::setGround14A),
            Map.entry(PrivateLandlordAssuredGround.GROUND_14ZA,
                      PrivateLandlordAssuredGroundReasons::setGround14ZA),
            Map.entry(PrivateLandlordAssuredGround.GROUND_15,
                      PrivateLandlordAssuredGroundReasons::setGround15),
            Map.entry(PrivateLandlordAssuredGround.GROUND_17,
                      PrivateLandlordAssuredGroundReasons::setGround17),
            Map.entry(PrivateLandlordAssuredGround.GROUND_18,
                      PrivateLandlordAssuredGroundReasons::setGround18),
            Map.entry(PrivateLandlordAssuredGround.OTHER,
                      PrivateLandlordAssuredGroundReasons::setOtherGrounds)
        )));

    private PrivateLandlordAssuredGroundReasonsFields() {
    }
}
