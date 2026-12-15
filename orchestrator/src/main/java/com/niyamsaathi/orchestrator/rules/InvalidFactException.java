package com.niyamsaathi.orchestrator.rules;

/** A field that does not exist, or a value that does not fit it. The message never repeats the value. */
public class InvalidFactException extends RuntimeException {

    public InvalidFactException(String message) {
        super(message);
    }
}
