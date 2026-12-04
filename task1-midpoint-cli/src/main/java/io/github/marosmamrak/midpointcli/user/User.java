package io.github.marosmamrak.midpointcli.user;

import java.util.Map;

public record User(String oid, Map<UserAttribute, String> attributes, String lifecycleState, String effectiveStatus) {

    public User {
        attributes = Map.copyOf(attributes);
    }

    public String value(UserAttribute attribute) {
        return attributes.getOrDefault(attribute, "");
    }
}
