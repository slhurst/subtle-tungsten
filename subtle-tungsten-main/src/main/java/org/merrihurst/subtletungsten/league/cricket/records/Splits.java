package org.merrihurst.subtletungsten.league.cricket.records;

import org.merrihurst.career.extension.Extension;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.PlayerPerformance;
import org.merrihurst.subtletungsten.league.cricket.CricketFigures;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Each player's career figures split by where they batted, by which innings of the match it was and by the sort of
 * pitch, in each format ({@code docs/player-splits.md}). A player's {@code CareerRecord} keeps their figures by season
 * and competition; these are the other ways of cutting them that a player's page shows, and they're counted from each
 * innings of a fixture, which the career doesn't keep once the week is played. They're kept for the whole of a
 * career, not by season, so a player has at most a few dozen lines however long they play. Immutable.
 *
 * @param byPlayer each player's lines, by player id, in the order they were first added
 */
public record Splits(Map<Integer, List<Line>> byPlayer) {

    public static final Splits EMPTY = new Splits(Map.of());

    /**
     * The splits' slot on a career, which only cricket's careers have.
     */
    public static final Extension<Splits> EXTENSION = new Extension<>("splits", Splits.class, EMPTY);

    public Splits {
        byPlayer = byPlayer == null ? Map.of() : Map.copyOf(byPlayer);
    }

    /**
     * How a line cuts the figures.
     */
    public enum Kind {
        /** By where they came in to bat, from 1 for the opener who took the first ball; batting alone. */
        POSITION,
        /** By which innings of the match it was, from 1. */
        INNINGS,
        /**
         * By the sort of pitch, its index the pitch type's place in {@link PitchType}'s order, which is saved: a new
         * type goes at the end ({@code SplitsTest} pins the order).
         */
        PITCH
    }

    /**
     * One player's figures in one format, cut one way.
     *
     * @param index       which of the kind it is: a place in the order, an innings or a pitch type (see {@link Kind})
     * @param innings     innings batted
     * @param dismissals  how many of those ended with them out
     * @param balls       balls faced
     * @param highScore   the most runs in one innings
     * @param ballsBowled legal balls
     */
    public record Line(CompetitionFormat format, Kind kind, int index, int innings, int dismissals, int runs,
                       int balls, int highScore, int ballsBowled, int runsConceded, int wickets) {
        public Line {
            Objects.requireNonNull(format, "format");
            Objects.requireNonNull(kind, "kind");
        }

        boolean sameAs(Line other) {
            return format.equals(other.format) && kind == other.kind && index == other.index;
        }

        Line plus(Line other) {
            return new Line(format, kind, index, innings + other.innings, dismissals + other.dismissals,
                    runs + other.runs, balls + other.balls, Math.max(highScore, other.highScore),
                    ballsBowled + other.ballsBowled, runsConceded + other.runsConceded, wickets + other.wickets);
        }

        /**
         * @return the pitch type of a {@link Kind#PITCH} line
         */
        public PitchType pitch() {
            return PitchType.values()[index];
        }

        /**
         * @return runs for each time out, or {@code null} if never out
         */
        public Double battingAverage() {
            return dismissals == 0 ? null : (double) runs / dismissals;
        }

        /**
         * @return runs per hundred balls faced, or {@code null} if none were faced
         */
        public Double strikeRate() {
            return balls == 0 ? null : 100.0 * runs / balls;
        }

        /**
         * @return runs conceded for each wicket, or {@code null} without a wicket
         */
        public Double bowlingAverage() {
            return wickets == 0 ? null : (double) runsConceded / wickets;
        }

        /**
         * @return runs conceded per six balls, or {@code null} if none were bowled
         */
        public Double economy() {
            return ballsBowled == 0 ? null : 6.0 * runsConceded / ballsBowled;
        }
    }

    /**
     * @return the player's lines in the format and of the kind, in order of their index
     */
    public List<Line> of(int playerId, CompetitionFormat format, Kind kind) {
        return byPlayer.getOrDefault(playerId, List.of()).stream()
                .filter(l -> l.format().equals(format) && l.kind() == kind)
                .sorted(Comparator.comparingInt(Line::index)).toList();
    }

    /**
     * @return the formats the player has any lines in, in the formats' order
     */
    public List<CompetitionFormat> formats(int playerId) {
        return byPlayer.getOrDefault(playerId, List.of()).stream().map(Line::format).distinct().sorted().toList();
    }

    /**
     * @param fixtures the fixtures just played
     * @param results the fixtures' full results, by fixture id, whose figures have the innings they came from
     * @return these with the innings of the fixtures added
     */
    public Splits after(Collection<Fixture> fixtures, Map<Long, FixtureResult> results) {
        Map<Integer, List<Line>> updated = null;
        for (Fixture fixture : fixtures) {
            FixtureResult result = results.get(fixture.id());
            if (result == null) {
                continue;
            }
            for (PlayerPerformance performance : result.performances()) {
                // A test's stand-in for the cricket may give figures of its own, which have no innings to split
                List<Line> lines = performance.figures() instanceof CricketFigures figures
                        ? lines(fixture.format(), figures) : List.of();
                if (lines.isEmpty()) {
                    continue;
                }
                if (updated == null) {
                    // A week has hundreds of fixtures, so the map is copied once and each player's lines only when
                    // they're changed
                    updated = new HashMap<>(byPlayer);
                }
                updated.put(performance.playerId(), adding(updated.getOrDefault(performance.playerId(), List.of()),
                        lines));
            }
        }
        return updated == null ? this : new Splits(updated);
    }

    /**
     * @return these with only the players among {@code players}, as nobody who has left the game plays again
     */
    public Splits among(Set<Integer> players) {
        Map<Integer, List<Line>> kept = new HashMap<>(byPlayer);
        kept.keySet().retainAll(players);
        return kept.size() == byPlayer.size() ? this : new Splits(kept);
    }

    /**
     * @return a fixture's figures as lines: one for each innings batted at its place and in its innings, one for
     * each innings bowled in its innings, and the whole match on its pitch
     */
    static List<Line> lines(CompetitionFormat format, CricketFigures figures) {
        List<Line> lines = new ArrayList<>();
        for (CricketFigures.Knock k : figures.knocks()) {
            int out = k.out() ? 1 : 0;
            lines.add(new Line(format, Kind.POSITION, k.position(), 1, out, k.runs(), k.balls(), k.runs(), 0, 0, 0));
            lines.add(new Line(format, Kind.INNINGS, k.innings(), 1, out, k.runs(), k.balls(), k.runs(), 0, 0, 0));
        }
        for (CricketFigures.Spell s : figures.spells()) {
            lines.add(new Line(format, Kind.INNINGS, s.innings(), 0, 0, 0, 0, 0, s.balls(), s.runs(), s.wickets()));
        }
        if (figures.pitch() != null && !lines.isEmpty()) {
            lines.add(new Line(format, Kind.PITCH, figures.pitch().ordinal(), figures.innings(), figures.dismissals(),
                    figures.runs(), figures.ballsFaced(), figures.highScore(), figures.ballsBowled(),
                    figures.runsConceded(), figures.wickets()));
        }
        return lines;
    }

    private static List<Line> adding(List<Line> lines, List<Line> more) {
        List<Line> added = new ArrayList<>(lines);
        for (Line line : more) {
            int same = indexOf(added, line);
            if (same < 0) {
                added.add(line);
            } else {
                added.set(same, added.get(same).plus(line));
            }
        }
        return List.copyOf(added);
    }

    private static int indexOf(List<Line> lines, Line line) {
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).sameAs(line)) {
                return i;
            }
        }
        return -1;
    }
}
