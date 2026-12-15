package com.niyamsaathi.orchestrator.session;

public class SessionNotFoundException extends RuntimeException {

    public SessionNotFoundException() {
        super("There is no session with this ID");
    }
}
