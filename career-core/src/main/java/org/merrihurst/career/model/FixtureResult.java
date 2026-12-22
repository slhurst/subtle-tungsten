package org.merrihurst.career.model;

import java.util.List;
import java.util.Objects;

/**
 * The summary of a played fixture, which is all a career keeps of one. What the career's core reads of it is the same
 * for any sport; the sport's own account of it, such as cricket's scorecard, is its {@link #detail}.
 *
 * @param classification how the clubs finished, which is all the core knows of the result; cricket's names for it are
 *                       {@code league.versus.Outcome}'s
 * @param summary        the result in words, e.g. {@code Kent won by 4 wickets}
 * @param daysPlayed     the days on which there was play, which is what spectators paid for
 * @param detail         the sport's own account of the fixture, which the core keeps and passes on but never reads
 */
public record FixtureResult(long fixtureId, Classification classification, List<PlayerPerformance> performances,
                            String summary, int daysPlayed, Detail detail) {

    /**
     * What a sport keeps of a fixture besides what the core does. A save holds it as the sport wrote it, so the app,
     * which knows the sport, says how to read it back.
     */
    public interface Detail {

        /**
         * @return the detail as the history of fixtures keeps it, which is kept for good, so should leave out what's
         * only needed while the week is played
         */
        default Detail forHistory() {
            return this;
        }

        /**
         * @return the detail as a career's snapshot keeps it, which needs no more than a fixture list shows
         */
        default Detail slim() {
            return this;
        }
    }

    public FixtureResult {
        Objects.requireNonNull(classification, "classification");
        Objects.requireNonNull(detail, "detail");
        performances = List.copyOf(performances);
    }

    /**
     * @return the result as the history of fixtures keeps it (see {@link Detail#forHistory} and
     * {@link PlayerPerformance.Figures#forHistory})
     */
    public FixtureResult forHistory() {
        return new FixtureResult(fixtureId, classification,
                performances.stream().map(PlayerPerformance::forHistory).toList(), summary, daysPlayed,
                detail.forHistory());
    }

    /**
     * @return the result as a career's snapshot keeps it: without the players' figures, which are kept with the
     * fixture's full result instead
     */
    public FixtureResult slim() {
        return new FixtureResult(fixtureId, classification, List.of(), summary, daysPlayed, detail.slim());
    }
}
