package net.lop223.helpdesksystem.utils.exception;

public class UserServiceCircuitOpenException extends RuntimeException {
    public UserServiceCircuitOpenException(String message) {
        super(message);
    }

    public UserServiceCircuitOpenException(String message, Throwable cause) {
        super(message, cause);
    }
}