package io.github.marosmamrak.midpointcli.cli;

import io.github.marosmamrak.midpointcli.user.User;
import io.github.marosmamrak.midpointcli.user.UserAttribute;
import io.github.marosmamrak.midpointcli.user.UserDirectory;
import java.util.ArrayList;
import java.util.Map;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

@Command(name = "update", description = {
        "Change basic attributes of one user and show each value before and after.",
        "administrativeStatus (enabled, disabled) is the administrator's override of the validity dates;"
                + " a lifecycleState other than active or deprecated still wins. An empty value removes the override."})
final class UpdateCommand extends UserCommand {

    @Parameters(paramLabel = "USER", description = "Username or OID.")
    private String nameOrOid;

    @Option(names = "--set", required = true, paramLabel = "ATTRIBUTE=VALUE",
            completionCandidates = AttributeNames.class,
            description = "Repeatable; an empty VALUE removes the value. ATTRIBUTE: ${COMPLETION-CANDIDATES}.")
    private Map<UserAttribute, String> newValues;

    @Override
    void run(UserDirectory users, UserPrinter printer) {
        User before = users.get(nameOrOid);
        users.update(before.oid(), newValues);
        User after = users.get(before.oid());
        printer.printChanges(newValues, before, after);
    }

    private static final class AttributeNames extends ArrayList<String> {

        AttributeNames() {
            super(UserAttribute.attributeNames());
        }
    }
}
