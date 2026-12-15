package com.niyamsaathi.orchestrator.issues;

import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Compares two addresses, such as the one on a photo ID and the one on proof of the premises. Phase 13 reads them from
 * documents. The result becomes the documents' value for premises_address_matches_id, or an unclear statement.
 *
 * <p>It never guesses: if the addresses are close but not clearly the same place, the answer is UNSURE and the user is asked.
 */
public final class Addresses {

    public enum Match { SAME, DIFFERENT, UNSURE }

    private static final Pattern PIN = Pattern.compile("\\b[1-9]\\d{2}\\s?\\d{3}\\b");
    private static final Map<String, String> SHORT_FORMS = Map.ofEntries(
            Map.entry("rd", "road"), Map.entry("st", "street"), Map.entry("ln", "lane"), Map.entry("nr", "near"),
            Map.entry("opp", "opposite"), Map.entry("hno", "house"), Map.entry("h", "house"), Map.entry("no", "number"),
            Map.entry("flat", "house"), Map.entry("apt", "apartment"), Map.entry("bldg", "building"),
            Map.entry("ngr", "nagar"), Map.entry("mkt", "market"), Map.entry("dist", "district"));
    private static final Set<String> NOISE = Set.of("number", "the", "of", "india");

    private Addresses() {
    }

    public static Match compare(String first, String second) {
        Optional<String> firstPin = pin(first);
        Optional<String> secondPin = pin(second);
        if (firstPin.isPresent() && secondPin.isPresent() && !firstPin.equals(secondPin)) {
            return Match.DIFFERENT;
        }
        Set<String> a = words(first);
        Set<String> b = words(second);
        if (a.equals(b) && !a.isEmpty()) {
            return Match.SAME;
        }
        var shared = new HashSet<>(a);
        shared.retainAll(b);
        var all = new HashSet<>(a);
        all.addAll(b);
        double overlap = all.isEmpty() ? 0 : (double) shared.size() / all.size();
        if (overlap < 0.4) {
            return Match.DIFFERENT;
        }
        return Match.UNSURE;
    }

    private static Optional<String> pin(String address) {
        Matcher matcher = PIN.matcher(address);
        return matcher.find() ? Optional.of(matcher.group().replace(" ", "")) : Optional.empty();
    }

    /** Lower case, no punctuation, short forms written out, PIN code left out. */
    private static Set<String> words(String address) {
        var words = new HashSet<String>();
        String plain = PIN.matcher(address.toLowerCase()).replaceAll(" ").replaceAll("[^a-z0-9]+", " ");
        for (String word : plain.trim().split(" ")) {
            String full = SHORT_FORMS.getOrDefault(word, word);
            if (!word.isEmpty() && !NOISE.contains(full)) {
                words.add(full);
            }
        }
        return words;
    }
}
