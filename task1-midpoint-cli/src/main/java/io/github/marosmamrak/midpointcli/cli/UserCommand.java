package io.github.marosmamrak.midpointcli.cli;

import io.github.marosmamrak.midpointcli.user.UserDirectory;
import java.util.concurrent.Callable;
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
        ProblemReport problems = new ProblemReport(spec.commandLine().getErr());
        run(mpuser.userDirectory(problems), new UserPrinter(spec.commandLine().getOut(), spec.commandLine().getErr()));
        return problems.exitCode();
    }

    abstract void run(UserDirectory users, UserPrinter printer);
}
