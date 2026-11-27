package net.lop223.helpdesksystem.utils.exception;

public class DuplicateImportException extends RuntimeException {
    public DuplicateImportException(String message) {
        super(message);
    }

    public DuplicateImportException(String message, Throwable cause) {
        super(message, cause);
    }
}