package io.github.marosmamrak.midpointcli.user;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.BiPredicate;

public enum UserAttribute {
    NAME("name"),
    GIVEN_NAME("givenName"),
    FAMILY_NAME("familyName"),
    FULL_NAME("fullName"),
    EMAIL_ADDRESS("emailAddress"),
    TELEPHONE_NUMBER("telephoneNumber"),
    TITLE("title"),
    PERSONAL_NUMBER("personalNumber"),
    ADMINISTRATIVE_STATUS("administrativeStatus", String::equalsIgnoreCase);

    private final String attributeName;
    private final BiPredicate<String, String> sameValue;

    UserAttribute(String attributeName) {
        this(attributeName, String::equals);
    }

    UserAttribute(String attributeName, BiPredicate<String, String> sameValue) {
        this.attributeName = attributeName;
        this.sameValue = sameValue;
    }

    public String attributeName() {
        return attributeName;
    }

    public boolean sameValue(String value, String otherValue) {
        return sameValue.test(value, otherValue);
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
