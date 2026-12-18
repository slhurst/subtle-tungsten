package org.merrihurst.subtletungsten.league.sport;

import java.util.Objects;

/**
 * The words a sport lends the career's pages, where a page that isn't the sport's own would otherwise have to name the
 * sport's things. Each entry is what the sport says, written to sit where the page puts it, so a page reads as it did
 * when it named them itself. An entry is added when a page needs it, not ahead of one, and each says what motorsport,
 * the second sport the framework is shaped against, would put there, to keep the entries real.
 *
 * @param coaching what the coaches each bring on, after the page has said that each is judged against the usual. A
 *                 sentence. Motorsport: "The driver coach brings on the drivers' racecraft, and the team manager the
 *                 side's form at every race."
 */
public record Glossary(String coaching) {

    public Glossary {
        Objects.requireNonNull(coaching, "coaching");
        if (!coaching.strip().endsWith(".")) {
            throw new IllegalArgumentException("coaching is a sentence, which the page follows with the next: " + coaching);
        }
    }
}
