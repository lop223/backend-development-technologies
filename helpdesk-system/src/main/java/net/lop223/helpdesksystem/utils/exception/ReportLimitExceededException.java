package net.lop223.helpdesksystem.utils.exception;

public class ReportLimitExceededException extends RuntimeException {
    public ReportLimitExceededException(String message) {
        super(message);
    }
}