package io.github.marosmamrak.midpointcli.cli;

import io.github.marosmamrak.midpointcli.user.Problem;
import io.github.marosmamrak.midpointcli.user.ProblemListener;
import java.io.PrintWriter;

final class ProblemReport implements ProblemListener {

    private final PrintWriter err;
    private boolean partialError;

    ProblemReport(PrintWriter err) {
        this.err = err;
    }

    @Override
    public void onProblem(Problem problem, String message) {
        err.println("Warning: " + message);
        if (problem == Problem.PARTIAL_ERROR) {
            partialError = true;
        }
    }

    int exitCode() {
        return partialError ? ExitCode.PARTIAL_ERROR : ExitCode.OK;
    }
}
