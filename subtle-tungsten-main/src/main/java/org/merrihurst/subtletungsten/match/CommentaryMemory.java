package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * What the commentator remembers of the match, so that a ball can be set against the ones before it. It's told every
 * ball of every innings in the order bowled, and answers each with at most one thing worth recalling, the best story
 * first, so that the feed doesn't turn into a list of statistics. It looks only backwards and draws nothing at random,
 * so a ball is remembered the same way however often it's asked about.
 */
final class CommentaryMemory {

    /**
     * The fewest runs in a bowler's over that's worth bringing up when they come back.
     */
    static final int EXPENSIVE_OVER = 15;

    /** The fewest boundaries off successive balls a batter has faced to be a run of them. */
    private static final int BOUNDARY_RUN = 3;

    private final Function<Player, String> names;
    /** The gap between boundaries, in balls faced, that makes the next one news. */
    private final int boundaryDrought;
    /** The balls a batter may face without scoring before getting off the mark is news. */
    private final int slowStart;

    // Kept over the whole match
    private final Map<Player, Spell> spells = new HashMap<>();
    /** The bowler who had each batter in an earlier innings. */
    private final Map<Player, Player> takenBy = new HashMap<>();
    /** How each batter fared the last time they were out, or finished not out, in an earlier innings. */
    private final Map<Player, Earlier> earlier = new HashMap<>();

    // Forgotten at the end of each innings
    private final Map<Player, Knock> knocks = new HashMap<>();
    /** The bowler who had each batter in this innings, which only carries over once it's finished. */
    private final Map<Player, Player> takenNow = new HashMap<>();
    /** The batter and bowler pairs that have met in this innings. */
    private final Map<Player, Map<Player, Boolean>> met = new HashMap<>();

    // Forgotten at the end of each over
    private int overWickets;
    private int overBoundaries;
    private int overAppeals;
    private int overRuns;

    /**
     * @param names what to call a player
     */
    CommentaryMemory(MatchType type, Function<Player, String> names) {
        this.names = names;
        boundaryDrought = switch (type.tempo()) {
            case LONG -> 40;
            case ONE_DAY -> 25;
            case TWENTY20 -> 12;
        };
        slowStart = switch (type.tempo()) {
            case LONG -> 15;
            case ONE_DAY -> 10;
            case TWENTY20 -> 6;
        };
    }

    /**
     * Call it before the first over of each innings.
     */
    void startInnings() {
        knocks.forEach((batter, knock) -> earlier.put(batter, new Earlier(knock.runs, knock.out)));
        takenBy.putAll(takenNow);
        takenNow.clear();
        knocks.clear();
        met.clear();
        // A hat-trick may span two innings, but not what a bowler's last over went for
        spells.values().forEach(spell -> spell.lastOver = null);
    }

    /**
     * Call it before the first ball of each over.
     */
    void startOver() {
        overWickets = 0;
        overBoundaries = 0;
        overAppeals = 0;
        overRuns = 0;
    }

    /**
     * Call it once the over's last ball has been told.
     */
    void endOver(Player bowler) {
        spell(bowler).lastOver = new LastOver(overRuns, overWickets);
    }

    /**
     * @param first whether it's the first ball of its over
     * @return a sentence, without a full stop, on how this ball follows from earlier ones, or {@code null} if there's
     * nothing worth saying
     */
    String remember(BallResult ball, Player bowler, boolean first) {
        Player batter = ball.batter();
        Spell spell = spell(bowler);
        Knock knock = knocks.computeIfAbsent(batter, _ -> new Knock());
        LastOver lastOver = spell.lastOver;
        boolean newPairing = met.computeIfAbsent(batter, _ -> new HashMap<>()).put(bowler, true) == null;
        int inARow = spell.inARow;
        boolean credited = ball.wicket() && ball.wicketType() != null && ball.wicketType().bowlerCredit;
        boolean boundary = ball.batterRuns() == 4 || ball.batterRuns() == 6;

        spell.inARow = credited ? inARow + 1 : 0;
        overRuns += ball.bowlerRuns();
        if (credited) {
            overWickets++;
        }
        int scoredBefore = knock.runs;
        knock.runs += ball.batterRuns();
        if (ball.faced()) {
            knock.faced++;
        }
        boolean appealed = ball.appeal() != null;
        if (appealed) {
            overAppeals++;
        }
        int lives = knock.lives;
        if (ball.missed() != null) {
            knock.lives++;
            if (lives == 0) {
                knock.droppedOn = knock.runs;
            }
        }
        int sinceBoundary = knock.faced - knock.lastBoundary;
        if (ball.faced()) {
            knock.boundaryRun = boundary ? knock.boundaryRun + 1 : 0;
        }
        boolean firstBoundary = boundary && knock.boundaries == 0;
        if (boundary) {
            knock.boundaries++;
            overBoundaries++;
            knock.lastBoundary = knock.faced;
        }

        String remark = null;
        if (ball.wicket()) {
            remark = dismissed(ball, bowler, inARow, credited);
        } else if (inARow >= 2) {
            remark = "No hat-trick for " + names.apply(bowler);
        }
        if (remark != null) {
            return remark;
        }
        if (ball.missed() != null && lives > 0) {
            return "That's " + names.apply(batter) + "'s " + ordinal(lives + 1) + " life";
        }
        if (boundary && knock.boundaryRun >= BOUNDARY_RUN) {
            return capitalised(cardinal(knock.boundaryRun)) + " boundaries in a row for " + names.apply(batter);
        }
        if (boundary && overBoundaries >= BOUNDARY_RUN) {
            return "That's the " + ordinal(overBoundaries) + " boundary of the over";
        }
        if (boundary && sinceBoundary >= boundaryDrought) {
            return firstBoundary
                    ? names.apply(batter) + " finds a first boundary, from the " + ordinal(knock.faced) + " ball faced"
                    : names.apply(batter) + "'s first boundary in " + sinceBoundary + " balls";
        }
        if (scoredBefore == 0 && ball.batterRuns() > 0 && knock.faced > slowStart) {
            return names.apply(batter) + " is off the mark at last, from the " + ordinal(knock.faced) + " ball";
        }
        if (appealed && overAppeals > 1 && ball.appeal().status() != Appeal.Status.OVERTURNED) {
            return "That's the " + ordinal(overAppeals) + " big appeal of the over";
        }
        if (newPairing && bowler.equals(takenBy.get(batter))) {
            return names.apply(bowler) + " had " + names.apply(batter) + " in the first innings";
        }
        if (first && lastOver != null) {
            if (lastOver.wickets >= 2) {
                return names.apply(bowler) + " took " + cardinal(lastOver.wickets) + " wickets last over";
            }
            if (lastOver.runs >= EXPENSIVE_OVER) {
                return names.apply(bowler) + " went for " + lastOver.runs + " last over";
            }
        }
        return null;
    }

    /**
     * @param inARow how many wickets the bowler had taken with their deliveries just before this one
     */
    private String dismissed(BallResult ball, Player bowler, int inARow, boolean credited) {
        Player out = ball.dismissed();
        Knock knock = knocks.computeIfAbsent(out, _ -> new Knock());
        knock.out = true;
        Earlier before = earlier.get(out);
        Player previous = takenBy.get(out);
        if (credited) {
            takenNow.put(out, bowler);
        }
        String name = names.apply(out);
        if (credited && inARow >= 2) {
            return inARow == 2 ? "A hat-trick for " + names.apply(bowler) + "!"
                    : capitalised(cardinal(inARow + 1)) + " in " + cardinal(inARow + 1) + " for "
                    + names.apply(bowler) + "!";
        }
        boolean duck = knock.runs == 0;
        boolean golden = duck && knock.faced == 1;
        if (duck && before != null && before.out && before.runs == 0) {
            return golden ? "Out first ball, and a pair for " + name : "A pair for " + name;
        }
        if (credited && inARow == 1) {
            return names.apply(bowler) + " is on a hat-trick";
        }
        if (golden) {
            return "A golden duck for " + name;
        }
        if (knock.lives > 0) {
            int cost = knock.runs - knock.droppedOn;
            return cost == 0 ? name + " doesn't make the most of that life"
                    : name + " was let off on " + knock.droppedOn + ", and it cost " + cost + (cost == 1 ? " run" : " runs");
        }
        if (credited && bowler.equals(previous)) {
            return names.apply(bowler) + " gets " + name + " again, as in the first innings";
        }
        if (credited && overWickets >= 2) {
            return "That's " + cardinal(overWickets) + " wickets in the over";
        }
        return null;
    }

    private Spell spell(Player bowler) {
        return spells.computeIfAbsent(bowler, _ -> new Spell());
    }

    private static String cardinal(int n) {
        String[] words = {"no", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten"};
        return n < words.length ? words[n] : Integer.toString(n);
    }

    private static String ordinal(int n) {
        String suffix = n % 100 >= 11 && n % 100 <= 13 ? "th" : switch (n % 10) {
            case 1 -> "st";
            case 2 -> "nd";
            case 3 -> "rd";
            default -> "th";
        };
        return n + suffix;
    }

    private static String capitalised(String word) {
        return Character.toUpperCase(word.charAt(0)) + word.substring(1);
    }

    private static final class Spell {
        /** The wickets taken with the latest deliveries, one after another. */
        private int inARow;
        private LastOver lastOver;
    }

    private static final class Knock {
        private int runs;
        private int faced;
        private boolean out;
        private int lives;
        private int droppedOn;
        private int boundaries;
        /** The balls faced when the last boundary was hit. */
        private int lastBoundary;
        private int boundaryRun;
    }

    private record Earlier(int runs, boolean out) {
    }

    private record LastOver(int runs, int wickets) {
    }
}
