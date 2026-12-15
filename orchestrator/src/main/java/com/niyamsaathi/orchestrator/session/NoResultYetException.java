package com.niyamsaathi.orchestrator.session;

/** The session exists, but has nothing to show yet. */
public class NoResultYetException extends RuntimeException {

    public NoResultYetException(String message) {
        super(message);
    }
}
