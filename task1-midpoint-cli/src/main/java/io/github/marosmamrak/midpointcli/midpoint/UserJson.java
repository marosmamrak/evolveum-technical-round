package io.github.marosmamrak.midpointcli.midpoint;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.marosmamrak.midpointcli.user.User;
import io.github.marosmamrak.midpointcli.user.UserAttribute;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

final class UserJson {

    private static final String EFFECTIVE_STATUS_PATH = "activation/effectiveStatus";
    private static final String LIFECYCLE_STATE_PATH = "lifecycleState";

    private UserJson() {
    }

    static List<User> users(JsonNode searchResponse) {
        return searchResponse.path("object").path("object").valueStream().map(UserJson::user).toList();
    }

    static Map<String, Object> modification(Map<UserAttribute, String> newValues) {
        List<Map<String, String>> itemDeltas = newValues.entrySet().stream()
                .map(newValue -> replace(itemPath(newValue.getKey()), newValue.getValue()))
                .toList();
        return Map.of("objectModification", Map.of("itemDelta", itemDeltas));
    }

    private static User user(JsonNode user) {
        Map<UserAttribute, String> attributes = new EnumMap<>(UserAttribute.class);
        for (UserAttribute attribute : UserAttribute.values()) {
            attributes.put(attribute, text(user, itemPath(attribute)));
        }
        return new User(user.path("oid").asText(), attributes,
                text(user, LIFECYCLE_STATE_PATH), text(user, EFFECTIVE_STATUS_PATH));
    }

    private static Map<String, String> replace(String path, String value) {
        return value.isEmpty()
                ? Map.of("modificationType", "replace", "path", path)
                : Map.of("modificationType", "replace", "path", path, "value", value);
    }

    private static String itemPath(UserAttribute attribute) {
        return switch (attribute) {
            case NAME, GIVEN_NAME, FAMILY_NAME, FULL_NAME, EMAIL_ADDRESS, TELEPHONE_NUMBER, TITLE, PERSONAL_NUMBER ->
                    attribute.attributeName();
            case ADMINISTRATIVE_STATUS -> "activation/administrativeStatus";
        };
    }

    private static String text(JsonNode json, String path) {
        return json.at("/" + path).asText("");
    }
}
