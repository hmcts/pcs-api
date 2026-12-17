package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.introspect.AnnotatedMember;
import com.fasterxml.jackson.databind.introspect.BeanPropertyDefinition;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.FieldType;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.annotation.JacksonMoneyGBP;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter;
import uk.gov.hmcts.reform.pcs.ccd.util.MoneyFormatter;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * How the claim summary writes the answers PCS has always shown in its own form: money, which has no thousands
 * separator and no pence when there are none, and addresses, which leave out the lines the claim does not ask for.
 */
@Component
public class ClaimSummaryFormats {

    private static final String PCS_PACKAGE = "uk.gov.hmcts.reform.pcs.";
    private static final List<String> ADDRESS_PARTS = List.of("AddressLine1", "AddressLine2", "AddressLine3",
                                                              "PostTown", "County", "PostCode", "Country");

    private final ObjectMapper objectMapper;
    private final AddressFormatter addressFormatter;
    private final MoneyFormatter moneyFormatter;
    private final Set<String> moneyPaths;

    public ClaimSummaryFormats(@Qualifier("draftCaseDataObjectMapper") ObjectMapper objectMapper,
                               AddressFormatter addressFormatter,
                               MoneyFormatter moneyFormatter) {
        this.objectMapper = objectMapper;
        this.addressFormatter = addressFormatter;
        this.moneyFormatter = moneyFormatter;
        this.moneyPaths = moneyPathsOf(objectMapper.constructType(PCSCase.class));
    }

    /**
     * The answer as plain text, or empty to leave it to the SDK.
     *
     * @param fieldId the field's ID, or {@code parent.member} for a member of a complex
     */
    public Optional<String> format(String fieldId, JsonNode value) {
        if (value == null) {
            return Optional.empty();
        }
        if (moneyPaths.contains(fieldId) && value.isValueNode()) {
            return money(value.asText());
        }
        if (isAddress(value)) {
            String address = addressFormatter.formatMediumAddress(
                objectMapper.convertValue(value, AddressUK.class), ", ");
            return Optional.ofNullable(address).filter(text -> !text.isBlank());
        }
        return Optional.empty();
    }

    private Optional<String> money(String pence) {
        try {
            return Optional.of(moneyFormatter.formatFee(new BigDecimal(pence).movePointLeft(2)));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static boolean isAddress(JsonNode value) {
        return value.isObject() && (value.has("AddressLine1") || value.has("PostCode"))
            && value.properties().stream().allMatch(entry -> ADDRESS_PARTS.contains(entry.getKey()));
    }

    private Set<String> moneyPathsOf(JavaType root) {
        Set<String> paths = new HashSet<>();
        collectMoneyPaths(root, "", paths, new HashSet<>());
        return Set.copyOf(paths);
    }

    /**
     * The paths of the money answers beneath a type, named as the summary names them: a field by its JSON key, an
     * unwrapped object's fields with its prefix, and a member of a complex as {@code parent.member}.
     */
    private void collectMoneyPaths(JavaType type, String prefix, Set<String> paths, Set<Class<?>> inProgress) {
        Class<?> raw = type.getRawClass();
        if (!raw.getName().startsWith(PCS_PACKAGE) || !inProgress.add(raw)) {
            return;
        }
        BeanDescription description = objectMapper.getSerializationConfig().introspect(type);
        for (BeanPropertyDefinition property : description.findProperties()) {
            AnnotatedMember accessor = property.getAccessor();
            if (accessor == null) {
                continue;
            }
            JsonUnwrapped unwrapped = accessor.getAnnotation(JsonUnwrapped.class);
            if (unwrapped != null && unwrapped.enabled()) {
                collectMoneyPaths(property.getPrimaryType(), prefix + unwrapped.prefix(), paths, inProgress);
                continue;
            }
            String path = prefix + property.getName();
            if (isMoney(accessor)) {
                paths.add(path);
            } else {
                collectMoneyPaths(elementOf(property.getPrimaryType()), path + ".", paths, inProgress);
            }
        }
        inProgress.remove(raw);
    }

    private static JavaType elementOf(JavaType type) {
        JavaType element = type.getContentType() != null ? type.getContentType() : type;
        return element.hasRawClass(ListValue.class) && element.containedTypeCount() > 0
            ? element.containedType(0) : element;
    }

    private static boolean isMoney(AnnotatedMember accessor) {
        CCD ccd = accessor.getAnnotation(CCD.class);
        return accessor.hasAnnotation(JacksonMoneyGBP.class) || ccd != null && ccd.typeOverride() == FieldType.MoneyGBP;
    }
}
