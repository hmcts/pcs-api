package uk.gov.hmcts.reform.pcs.ccd.domain.grounds;

import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGroundReasons.ReasonField;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Kept apart from {@link PrivateLandlordRegulatedGroundReasons} so the CCD config generator doesn't read the map as a
 * case field.
 */
public final class PrivateLandlordRegulatedGroundReasonsFields {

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

    /**
     * The setter of each ground's reason field, so a reason can be written without naming its field.
     */
    public static final Map<PrivateLandlordRegulatedGround, BiConsumer<PrivateLandlordRegulatedGroundReasons, String>>
        REASON_SETTERS =
        Collections.unmodifiableMap(new EnumMap<>(Map.ofEntries(
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_11,
                      PrivateLandlordRegulatedGroundReasons::setGround11),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_12,
                      PrivateLandlordRegulatedGroundReasons::setGround12),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_13,
                      PrivateLandlordRegulatedGroundReasons::setGround13),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_14,
                      PrivateLandlordRegulatedGroundReasons::setGround14),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_15,
                      PrivateLandlordRegulatedGroundReasons::setGround15),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_16,
                      PrivateLandlordRegulatedGroundReasons::setGround16),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_20,
                      PrivateLandlordRegulatedGroundReasons::setGround20),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_1,
                      PrivateLandlordRegulatedGroundReasons::setGround1),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_2,
                      PrivateLandlordRegulatedGroundReasons::setGround2),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_3,
                      PrivateLandlordRegulatedGroundReasons::setGround3),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_4,
                      PrivateLandlordRegulatedGroundReasons::setGround4),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_5,
                      PrivateLandlordRegulatedGroundReasons::setGround5),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_6,
                      PrivateLandlordRegulatedGroundReasons::setGround6),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_8,
                      PrivateLandlordRegulatedGroundReasons::setGround8),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_9,
                      PrivateLandlordRegulatedGroundReasons::setGround9),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_10,
                      PrivateLandlordRegulatedGroundReasons::setGround10),
            Map.entry(PrivateLandlordRegulatedGround.REGULATED_GROUND_10A,
                      PrivateLandlordRegulatedGroundReasons::setGround10A)
        )));

    private PrivateLandlordRegulatedGroundReasonsFields() {
    }
}
