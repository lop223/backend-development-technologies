package net.lop223.helpdesksystem.batch;

public class InvalidCsvRowException extends RuntimeException {

    private final int lineNumber;

    public InvalidCsvRowException(int lineNumber, String message) {
        super(message);
        this.lineNumber = lineNumber;
    }

    public int getLineNumber() {
        return lineNumber;
    }
}