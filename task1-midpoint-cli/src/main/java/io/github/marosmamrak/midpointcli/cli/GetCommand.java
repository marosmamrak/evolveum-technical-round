package io.github.marosmamrak.midpointcli.cli;

import io.github.marosmamrak.midpointcli.user.UserDirectory;
import picocli.CommandLine.Command;
import picocli.CommandLine.Parameters;

@Command(name = "get", description = "Show the basic attributes of one user.")
final class GetCommand extends UserCommand {

    @Parameters(paramLabel = "USER", description = "Username or OID.")
    private String nameOrOid;

    @Override
    void run(UserDirectory users, UserPrinter printer) {
        printer.printDetails(users.get(nameOrOid));
    }
}
