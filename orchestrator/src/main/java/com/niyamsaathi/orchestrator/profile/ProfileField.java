package com.niyamsaathi.orchestrator.profile;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Stream;

/**
 * One fact of the business profile, and how sure we are of it.
 *
 * <pre>
 * Now          New claim                                        Then
 * any          confirmed by the user                            VERIFIED
 * MISSING      any other                                        PROVIDED
 * PROVIDED     same value                                       no change
 * VERIFIED     same value                                       no change
 * PROVIDED     other value, and both are the user's own words   PROVIDED, with the new value
 * VERIFIED     other value, and both are the user's own words   PROVIDED, so it is read back again
 * PROVIDED     other value, in any other case                   CONFLICTING
 * VERIFIED     other value, in any other case                   CONFLICTING
 * CONFLICTING  any other                                        CONFLICTING
 * </pre>
 *
 * @param claims the values that disagree. Only used while the status is CONFLICTING, and then there is no value.
 */
public record ProfileField(Object value, FactSource source, BigDecimal confidence, FieldStatus status, String evidenceQuote,
                           List<Claim> claims) {

    public static final ProfileField MISSING = new ProfileField(null, null, null, FieldStatus.MISSING, null, List.of());

    /** The field after a new claim. Returns this same object if nothing changes. */
    public ProfileField accept(Claim claim) {
        if (claim.source() == FactSource.USER_CONFIRMED) {
            return confirm(claim);
        }
        return switch (status) {
            case MISSING -> holding(claim, FieldStatus.PROVIDED);
            case PROVIDED, VERIFIED -> {
                if (claim.value().equals(value)) {
                    yield this;
                }
                yield claim.isFromUser() && claim().isFromUser()
                        ? holding(claim, FieldStatus.PROVIDED)
                        : conflict(List.of(claim(), claim));
            }
            case CONFLICTING -> claims.stream().anyMatch(known -> known.value().equals(claim.value()))
                    ? this
                    : conflict(Stream.concat(claims.stream(), Stream.of(claim)).toList());
        };
    }

    private ProfileField confirm(Claim claim) {
        if (status == FieldStatus.VERIFIED && claim.value().equals(value)) {
            return this;
        }
        // Keep the words and the confidence of the claim that turned out to be right
        Claim origin = Stream.concat(claims.stream(), Stream.of(claim()))
                .filter(known -> claim.value().equals(known.value())).findFirst().orElse(claim);
        return holding(new Claim(claim.value(), claim.source(), origin.confidence(), origin.evidenceQuote()), FieldStatus.VERIFIED);
    }

    private Claim claim() {
        return new Claim(value, source, confidence, evidenceQuote);
    }

    private static ProfileField holding(Claim claim, FieldStatus status) {
        return new ProfileField(claim.value(), claim.source(), claim.confidence(), status, claim.evidenceQuote(), List.of());
    }

    private static ProfileField conflict(List<Claim> claims) {
        return new ProfileField(null, null, null, FieldStatus.CONFLICTING, null, claims);
    }
}
