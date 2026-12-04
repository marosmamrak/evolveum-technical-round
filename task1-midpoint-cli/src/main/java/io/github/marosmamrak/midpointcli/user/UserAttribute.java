package io.github.marosmamrak.midpointcli.user;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

public enum UserAttribute {
    NAME("name"),
    GIVEN_NAME("givenName"),
    FAMILY_NAME("familyName"),
    FULL_NAME("fullName"),
    EMAIL_ADDRESS("emailAddress"),
    TELEPHONE_NUMBER("telephoneNumber"),
    TITLE("title"),
    PERSONAL_NUMBER("personalNumber"),
    ADMINISTRATIVE_STATUS("administrativeStatus");

    private final String attributeName;

    UserAttribute(String attributeName) {
        this.attributeName = attributeName;
    }

    public String attributeName() {
        return attributeName;
    }

    public static Optional<UserAttribute> named(String attributeName) {
        return Arrays.stream(values())
                .filter(attribute -> attribute.attributeName.equalsIgnoreCase(attributeName))
                .findFirst();
    }

    public static List<String> attributeNames() {
        return Arrays.stream(values()).map(UserAttribute::attributeName).toList();
    }
}
