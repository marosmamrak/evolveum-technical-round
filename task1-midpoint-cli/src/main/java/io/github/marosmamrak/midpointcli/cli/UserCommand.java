package io.github.marosmamrak.midpointcli.cli;

import io.github.marosmamrak.midpointcli.user.UserDirectory;
import java.util.concurrent.Callable;
import picocli.CommandLine;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.ParentCommand;
import picocli.CommandLine.Spec;

abstract class UserCommand implements Callable<Integer> {

    @ParentCommand
    private MidpointCli mpuser;

    @Spec
    private CommandSpec spec;

    @Override
    public final Integer call() {
        CommandLine commandLine = spec.commandLine();
        ProblemReport problems = new ProblemReport(commandLine.getErr());
        UserDirectory users = mpuser.userDirectory(problems);
        run(users, new UserPrinter(commandLine.getOut(), commandLine.getErr()));
        return problems.exitCode();
    }

    abstract void run(UserDirectory users, UserPrinter printer);
}
