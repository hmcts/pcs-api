package uk.gov.hmcts.reform.pcs.util;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks code that is no longer used and will be removed in a future change, e.g. a CCD/DB field kept
 * for now because removing it at the same time as the code that used it is not safe.
 *
 * <p>This is a marker only and has no effect at runtime. It is used instead of {@link Deprecated},
 * which fails the quality gate.
 */
@Documented
@Retention(RetentionPolicy.SOURCE)
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.TYPE})
public @interface PendingRemoval {

    /**
     * Why the code is being removed.
     */
    String reason() default "";

    /**
     * The ticket that tracks the removal, e.g. HDPI-1234.
     */
    String ticket() default "";
}
