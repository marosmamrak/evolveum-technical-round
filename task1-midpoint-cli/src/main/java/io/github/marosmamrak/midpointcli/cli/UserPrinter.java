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
    private static final String CHANGE_NOT_AS_REQUESTED = "%-21s \"%s\" -> \"%s\" (differs from the requested value)%n";
    private static final String CHANGE_NOT_REQUESTED = "%-21s \"%s\" -> \"%s\" (not requested)%n";
    private static final String LIFECYCLE_STATE_NOT_SET = "(not set: active)";

    private final PrintWriter out;
    private final PrintWriter err;

    UserPrinter(PrintWriter out, PrintWriter err) {
        this.out = out;
        this.err = err;
    }

    void printTable(SearchResult result) {
        out.printf(TABLE_ROW, "NAME", "STATUS", "E-MAIL", "FULL NAME");
        result.users().forEach(user -> out.printf(TABLE_ROW,
                user.value(NAME), user.effectiveStatus(), user.value(EMAIL_ADDRESS), user.value(FULL_NAME)));
        if (result.moreUsersMatch()) {
            err.println("More users match; use a longer TEXT or --limit.");
        }
    }

    void printDetails(User user) {
        for (UserAttribute attribute : UserAttribute.values()) {
            out.printf(DETAIL, attribute.attributeName(), user.value(attribute));
        }
        out.printf(DETAIL, "lifecycleState", shownLifecycleState(user));
        out.printf(DETAIL, "effectiveStatus", user.effectiveStatus());
        out.printf(DETAIL, "oid", user.oid());
    }

    void printChanges(Map<UserAttribute, String> requestedValues, User before, User after) {
        for (UserAttribute attribute : UserAttribute.values()) {
            String oldValue = before.value(attribute);
            String newValue = after.value(attribute);
            if (requestedValues.containsKey(attribute)) {
                String format = attribute.sameValue(newValue, requestedValues.get(attribute))
                        ? CHANGE : CHANGE_NOT_AS_REQUESTED;
                out.printf(format, attribute.attributeName(), oldValue, newValue);
            } else {
                printIfChanged(attribute.attributeName(), oldValue, newValue);
            }
        }
        printIfChanged("lifecycleState", before.lifecycleState(), after.lifecycleState());
        printIfChanged("effectiveStatus", before.effectiveStatus(), after.effectiveStatus());
    }

    private static String shownLifecycleState(User user) {
        return user.lifecycleState().isEmpty() ? LIFECYCLE_STATE_NOT_SET : user.lifecycleState();
    }

    private void printIfChanged(String item, String oldValue, String newValue) {
        if (!oldValue.equals(newValue)) {
            out.printf(CHANGE_NOT_REQUESTED, item, oldValue, newValue);
        }
    }
}
