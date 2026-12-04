package io.github.marosmamrak.midpointcli.cli;

import io.github.marosmamrak.midpointcli.user.ProblemListener;
import io.github.marosmamrak.midpointcli.user.UserDirectory;

@FunctionalInterface
interface UserDirectoryFactory {

    UserDirectory create(String url, String username, String password, ProblemListener problems);
}
