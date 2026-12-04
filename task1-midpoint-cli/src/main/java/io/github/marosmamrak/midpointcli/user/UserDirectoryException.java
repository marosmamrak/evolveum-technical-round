package io.github.marosmamrak.midpointcli.user;

public sealed class UserDirectoryException extends RuntimeException {

    public UserDirectoryException(String message) {
        super(message);
    }

    public UserDirectoryException(String message, Throwable cause) {
        super(message, cause);
    }

    public static final class UserNotFound extends UserDirectoryException {

        public UserNotFound(String message) {
            super(message);
        }
    }

    public static final class AccessDenied extends UserDirectoryException {

        public AccessDenied(String message) {
            super(message);
        }
    }
}
