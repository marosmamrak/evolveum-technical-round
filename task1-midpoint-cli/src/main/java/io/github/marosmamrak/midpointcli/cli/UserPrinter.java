package io.github.marosmamrak.midpointcli.cli;

import static io.github.marosmamrak.midpointcli.user.UserAttribute.EMAIL_ADDRESS;
import static io.github.marosmamrak.midpointcli.user.UserAttribute.FULL_NAME;
import static io.github.marosmamrak.midpointcli.user.UserAttribute.NAME;

import io.github.marosmamrak.midpointcli.user.SearchResult;
import io.github.marosmamrak.midpointcli.user.User;
import io.github.marosmamrak.midpointcli.user.UserAttribute;
import java.io.PrintWriter;
import java.util.Map;

final class UserPrinter {

    private static final String TABLE_ROW = "%-16s %-9s %-34s %s%n";
    private static final String DETAIL = "%-21s %s%n";
    private static final String CHANGE = "%-21s \"%s\" -> \"%s\"%n";
    private static final String CHANGE_NOT_AS_REQUESTED =
            "%-21s \"%s\" -> \"%s\" (not as requested: set by a strong mapping, or waiting for approval)%n";

    private final PrintWriter out;

    UserPrinter(PrintWriter out) {
        this.out = out;
    }

    void printTable(SearchResult result) {
        out.printf(TABLE_ROW, "NAME", "STATUS", "E-MAIL", "FULL NAME");
        result.users().forEach(user -> out.printf(TABLE_ROW,
                user.value(NAME), user.effectiveStatus(), user.value(EMAIL_ADDRESS), user.value(FULL_NAME)));
        if (result.moreUsersMatch()) {
            out.println("More users match; use a longer TEXT or --limit.");
        }
    }

    void printDetails(User user) {
        for (UserAttribute attribute : UserAttribute.values()) {
            out.printf(DETAIL, attribute.attributeName(), user.value(attribute));
        }
        out.printf(DETAIL, "lifecycleState", user.lifecycleState());
        out.printf(DETAIL, "effectiveStatus", user.effectiveStatus());
        out.printf(DETAIL, "oid", user.oid());
    }

    void printChanges(Map<UserAttribute, String> requestedValues, User before, User after) {
        requestedValues.forEach((attribute, requestedValue) -> {
            String storedValue = after.value(attribute);
            out.printf(storedValue.equalsIgnoreCase(requestedValue) ? CHANGE : CHANGE_NOT_AS_REQUESTED,
                    attribute.attributeName(), before.value(attribute), storedValue);
        });
    }
}
