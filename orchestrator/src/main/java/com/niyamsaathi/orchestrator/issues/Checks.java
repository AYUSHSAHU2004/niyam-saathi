package com.niyamsaathi.orchestrator.issues;

/**
 * Our own settings for the checks, from application.yml. They are not from the official material.
 *
 * @param nearThresholdMargin how close to a limit in rules.yaml counts as near, as a share of the limit
 * @param minConfidence       an unconfirmed value read with a lower confidence does not count until it is confirmed
 */
public record Checks(double nearThresholdMargin, double minConfidence) {

    /** The values in application.yml, for tests. */
    public static final Checks DEFAULT = new Checks(0.10, 0.6);
}
