package io.github.marosmamrak.midpointcli.midpoint;

import java.util.Map;
import java.util.regex.Pattern;

record UserQuery(String filter, int maxSize) {

    private static final Pattern OID = Pattern.compile("\\p{XDigit}{8}(-\\p{XDigit}{4}){3}-\\p{XDigit}{12}");
    private static final String TEXT_FILTER = "name contains[polyStringNorm] %1$s"
            + " or fullName contains[polyStringNorm] %1$s or emailAddress contains[stringIgnoreCase] %1$s";
    private static final String OID_FILTER = ". inOid (%s)";
    private static final String NAME_FILTER = "name =[polyStringNorm] %s";
    private static final int ONLY_ONE_CAN_MATCH = 1;

    static UserQuery containing(String text, int maxSize) {
        return new UserQuery(TEXT_FILTER.formatted(quoted(text)), maxSize);
    }

    static UserQuery byNameOrOid(String nameOrOid) {
        String filter = OID.matcher(nameOrOid).matches() ? OID_FILTER : NAME_FILTER;
        return new UserQuery(filter.formatted(quoted(nameOrOid)), ONLY_ONE_CAN_MATCH);
    }

    Map<String, Object> requestBody() {
        return Map.of("query", Map.of(
                "filter", Map.of("text", filter),
                "paging", Map.of("maxSize", maxSize, "orderBy", "name")));
    }

    private static String quoted(String userInput) {
        return '"' + userInput.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
    }
}
