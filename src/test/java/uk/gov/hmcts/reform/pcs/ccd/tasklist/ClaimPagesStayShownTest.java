package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.introspect.AnnotatedMember;
import com.fasterxml.jackson.databind.introspect.BeanPropertyDefinition;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Manage Case cannot leave a page whose mid-event response makes the page's own show condition false: Continue and
 * Previous both fail with {@code Cannot read properties of undefined (reading 'wizard_page_fields')}. So for every
 * page of the make a claim event that has a mid-event, on each route through the claim, each single choice of each
 * of the page's own questions that the page accepts must leave the page shown.
 */
class ClaimPagesStayShownTest {

    private static final Map<String, String> ROUTES = new LinkedHashMap<>();

    static {
        ROUTES.put("private landlord, assured, no rent arrears", """
            {"legislativeCountry":"England","claimantTypePrivateLandlord":"Yes",
            "tenancy_PrivateLandlordTypeOfTenancyLicence":"ASSURED_TENANCY","claimDueToRentArrears":"No"}""");
        ROUTES.put("private landlord, assured, rent arrears", """
            {"legislativeCountry":"England","claimantTypePrivateLandlord":"Yes",
            "tenancy_PrivateLandlordTypeOfTenancyLicence":"ASSURED_TENANCY","claimDueToRentArrears":"Yes",
            "rentArrears_RentArrearsGrounds":["SERIOUS_RENT_ARREARS_GROUND8"],"hasOtherAdditionalGrounds":"Yes"}""");
        ROUTES.put("private landlord, regulated", """
            {"legislativeCountry":"England","claimantTypePrivateLandlord":"Yes",
            "tenancy_PrivateLandlordTypeOfTenancyLicence":"REGULATED_TENANCY"}""");
        ROUTES.put("private landlord, other tenancy", """
            {"legislativeCountry":"England","claimantTypePrivateLandlord":"Yes",
            "tenancy_PrivateLandlordTypeOfTenancyLicence":"OTHER"}""");
        ROUTES.put("private landlord, with the social landlord's tenancy type left from a switch", """
            {"legislativeCountry":"England","claimantTypePrivateLandlord":"Yes",
            "tenancy_TypeOfTenancyLicence":"ASSURED_TENANCY","claimDueToRentArrears":"No"}""");
        ROUTES.put("social landlord, assured, no rent arrears", """
            {"legislativeCountry":"England","claimantTypePrivateLandlord":"No",
            "tenancy_TypeOfTenancyLicence":"ASSURED_TENANCY","claimDueToRentArrears":"No"}""");
        ROUTES.put("social landlord, assured, rent arrears", """
            {"legislativeCountry":"England","claimantTypePrivateLandlord":"No",
            "tenancy_TypeOfTenancyLicence":"ASSURED_TENANCY","claimDueToRentArrears":"Yes",
            "hasOtherAdditionalGrounds":"Yes"}""");
        ROUTES.put("social landlord, secure", """
            {"legislativeCountry":"England","claimantTypePrivateLandlord":"No",
            "tenancy_TypeOfTenancyLicence":"SECURE_TENANCY"}""");
        ROUTES.put("social landlord, introductory", """
            {"legislativeCountry":"England","claimantTypePrivateLandlord":"No",
            "tenancy_TypeOfTenancyLicence":"INTRODUCTORY_TENANCY"}""");
        ROUTES.put("private landlord, Wales, standard contract", """
            {"legislativeCountry":"Wales","claimantTypePrivateLandlord":"Yes",
            "occupationLicenceTypeWales":"STANDARD_CONTRACT"}""");
        ROUTES.put("social landlord, Wales, secure contract", """
            {"legislativeCountry":"Wales","claimantTypePrivateLandlord":"No",
            "occupationLicenceTypeWales":"SECURE_CONTRACT"}""");
    }

    private final ClaimEventHarness harness = new ClaimEventHarness();

    @Test
    void shouldLeaveEveryPageShownAfterItsMidEventAcceptsIt() {
        Map<String, JavaType> answerTypes = answerTypes();
        List<String> selfHiding = new ArrayList<>();
        int accepted = 0;

        for (Map.Entry<String, String> route : ROUTES.entrySet()) {
            ObjectNode answers = (ObjectNode) read(route.getValue());
            for (String pageId : harness.pageIds()) {
                if (!harness.hasMidEvent(pageId) || harness.hiddenPages(withRouting(answers)).contains(pageId)) {
                    continue;
                }
                for (String key : harness.session().taskList().getEventPages().ownedKeys(pageId)) {
                    for (JsonNode choice : choicesOf(answerTypes.get(key))) {
                        ObjectNode payload = answers.deepCopy();
                        payload.set(key, choice);
                        harness.storedDraft.set(answers.toString());
                        AboutToStartOrSubmitResponse<PCSCase, State> response =
                            harness.continueFrom(pageId, harness.toCase(payload));
                        if (!isAccepted(response)) {
                            continue;
                        }
                        accepted++;
                        if (harness.hiddenPages(harness.dataOf(response)).contains(pageId)) {
                            selfHiding.add("%s: %s=%s (%s)".formatted(pageId, key, choice, route.getKey()));
                        }
                    }
                }
            }
        }

        assertThat(accepted).as("pages accepted a choice").isGreaterThan(0);
        assertThat(selfHiding).as("pages whose mid-event hides the page itself").isEmpty();
    }

    private JsonNode withRouting(ObjectNode answers) {
        PCSCase data = harness.toCase(answers);
        harness.hooks().deriveRouting(data);
        return harness.mapper.valueToTree(data);
    }

    private static boolean isAccepted(AboutToStartOrSubmitResponse<PCSCase, State> response) {
        return (response.getErrors() == null || response.getErrors().isEmpty())
            && (response.getErrorMessageOverride() == null || response.getErrorMessageOverride().isBlank());
    }

    /**
     * Each value of a single choice, and each value alone of a multiple choice; nothing for other answers.
     */
    private List<JsonNode> choicesOf(JavaType type) {
        List<JsonNode> choices = new ArrayList<>();
        if (type == null) {
            return choices;
        }
        if (type.isEnumType()) {
            for (Object constant : type.getRawClass().getEnumConstants()) {
                choices.add(harness.mapper.valueToTree(constant));
            }
        } else if (type.isCollectionLikeType() && type.getContentType().isEnumType()) {
            for (Object constant : type.getContentType().getRawClass().getEnumConstants()) {
                choices.add(harness.mapper.createArrayNode().add(harness.mapper.<JsonNode>valueToTree(constant)));
            }
        }
        return choices;
    }

    /**
     * The type of each top-level key of the case data, through unwrapped objects as Jackson names them.
     */
    private Map<String, JavaType> answerTypes() {
        Map<String, JavaType> types = new LinkedHashMap<>();
        collect(harness.mapper.constructType(PCSCase.class), "", types);
        return types;
    }

    private void collect(JavaType type, String prefix, Map<String, JavaType> types) {
        BeanDescription description = harness.mapper.getSerializationConfig().introspect(type);
        for (BeanPropertyDefinition property : description.findProperties()) {
            AnnotatedMember member = property.getAccessor() != null ? property.getAccessor() : property.getField();
            if (member == null) {
                continue;
            }
            JsonUnwrapped unwrapped = unwrappedOf(property);
            if (unwrapped != null && unwrapped.enabled()) {
                collect(member.getType(), prefix + unwrapped.prefix(), types);
            } else {
                types.put(prefix + property.getName(), member.getType());
            }
        }
    }

    private static JsonUnwrapped unwrappedOf(BeanPropertyDefinition property) {
        for (AnnotatedMember member : new AnnotatedMember[] {
            property.getField(), property.getGetter(), property.getSetter()}) {
            if (member != null && member.getAnnotation(JsonUnwrapped.class) != null) {
                return member.getAnnotation(JsonUnwrapped.class);
            }
        }
        return null;
    }

    private JsonNode read(String json) {
        try {
            return harness.mapper.readTree(json);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
