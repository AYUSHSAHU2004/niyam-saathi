package com.niyamsaathi.orchestrator.health;

/** Each part is "ok" or "down", as in docs/api/orchestrator.yaml. */
public record Health(String status, String database, String aiService) {

    /** The AI service does not count towards the status, because typed input works without it. */
    static Health of(boolean database, boolean aiService) {
        return new Health(word(database), word(database), word(aiService));
    }

    boolean isOk() {
        return status.equals("ok");
    }

    private static String word(boolean ok) {
        return ok ? "ok" : "down";
    }
}
