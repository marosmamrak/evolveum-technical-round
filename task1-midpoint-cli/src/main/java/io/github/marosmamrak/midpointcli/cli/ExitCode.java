package io.github.marosmamrak.midpointcli.cli;

import io.github.marosmamrak.midpointcli.user.UserDirectoryException.AccessDenied;
import io.github.marosmamrak.midpointcli.user.UserDirectoryException.UserNotFound;

final class ExitCode {

    static final int OK = 0;
    static final int ERROR = 1;
    static final int USAGE = 2;
    static final int NOT_FOUND = 3;
    static final int ACCESS_DENIED = 4;
    static final int PARTIAL_ERROR = 5;

    private ExitCode() {
    }

    static int of(Exception error) {
        return switch (error) {
            case UserNotFound _ -> NOT_FOUND;
            case AccessDenied _ -> ACCESS_DENIED;
            default -> ERROR;
        };
    }
}
