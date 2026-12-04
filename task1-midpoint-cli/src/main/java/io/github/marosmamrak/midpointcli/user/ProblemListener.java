package io.github.marosmamrak.midpointcli.user;

@FunctionalInterface
public interface ProblemListener {

    void onProblem(Problem problem, String message);
}
