package org.merrihurst.subtletungsten.league.cricket.records;

import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.PlayerPerformance;
import org.merrihurst.subtletungsten.league.cricket.CricketFigures;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Chooses the player of a match from what each did in it. The choice is worked out from the figures alone, so nothing
 * is drawn and it need never be saved: a match page and a career's fixture come to the same one.
 */
public final class PlayerOfTheMatch {

    private static final double WICKET = 22;
    private static final double CATCH = 8;
    private static final double STUMPING = 10;
    /** Quick scoring and tight bowling are worth something only where overs are limited. */
    private static final double RATE_WEIGHT = 0.5;
    /** A contribution to a win counts for more than the same one in a defeat. */
    private static final double WINNING_SIDE = 1.2;

    private PlayerOfTheMatch() {
    }

    /**
     * What one player did in a match.
     */
    private record Figures(int runs, int ballsFaced, int ballsBowled, int runsConceded, int wickets, int catches,
                           int stumpings) {
        static Figures of(PlayerPerformance p) {
            CricketFigures c = CricketFigures.of(p);
            return new Figures(c.runs(), c.ballsFaced(), c.ballsBowled(), c.runsConceded(), c.wickets(), c.catches(),
                    c.stumpings());
        }

        double score(CompetitionFormat format, boolean won) {
            double par = CricketFormats.pick(format, 0.0, 0.9, 1.3);
            double score = runs + wickets * WICKET + catches * CATCH + stumpings * STUMPING;
            if (par > 0) {
                score += RATE_WEIGHT * (runs - ballsFaced * par + ballsBowled * par - runsConceded);
            }
            return won ? score * WINNING_SIDE : score;
        }
    }

    /**
     * @return the best of a fixture's performances, the earliest of equals, or empty if nobody did anything
     */
    public static Optional<PlayerPerformance> of(Fixture fixture, FixtureResult result) {
        int winner = result.classification().winner().orElse(0);
        PlayerPerformance best = null;
        double most = 0;
        for (PlayerPerformance performance : result.performances()) {
            double score = Figures.of(performance).score(fixture.format(), performance.clubId() == winner);
            if (score > most) {
                best = performance;
                most = score;
            }
        }
        return Optional.ofNullable(best);
    }

    /**
     * The player chosen from a match's balls, for a page that has no fixture.
     *
     * @param figures e.g. {@code 45 runs, 3/24}
     */
    public record Named(String name, String team, String figures) {
    }

    private static final class Tally {
        private final String team;
        private int runs;
        private int ballsFaced;
        private int ballsBowled;
        private int runsConceded;
        private int wickets;
        private int catches;
        private int stumpings;

        Tally(String team) {
            this.team = team;
        }

        Figures figures() {
            return new Figures(runs, ballsFaced, ballsBowled, runsConceded, wickets, catches, stumpings);
        }
    }

    /**
     * @return the player of a finished match, or empty if it had no result to judge one by
     */
    public static Optional<Named> of(Match match, MatchResult result) {
        if (result.noResult()) {
            return Optional.empty();
        }
        Map<String, Tally> tallies = new LinkedHashMap<>();
        for (Innings innings : match.inningses()) {
            Team batting = innings.getBattingTeam();
            Team bowling = batting.equals(match.playerTeam()) ? match.opposingTeam() : match.playerTeam();
            List<Over> overs = new ArrayList<>(innings.getOvers());
            PartOver part = innings.getPartOver();
            if (part != null) {
                overs.add(new Over(part.bowler(), part.balls(), part.striker(), part.nonStriker()));
            }
            for (Over over : overs) {
                Tally bowler = tally(tallies, over.bowler(), bowling);
                for (BallResult ball : over.ballResults()) {
                    Tally batter = tally(tallies, ball.batter(), batting);
                    batter.runs += ball.batterRuns();
                    batter.ballsFaced += ball.faced() ? 1 : 0;
                    bowler.ballsBowled += ball.isLegal() ? 1 : 0;
                    bowler.runsConceded += ball.bowlerRuns();
                    if (!ball.wicket() || ball.wicketType() == null) {
                        continue;
                    }
                    bowler.wickets += ball.wicketType().bowlerCredit ? 1 : 0;
                    // A substitute's catch isn't theirs to be player of the match for, as they weren't picked
                    boolean picked = ball.fielder() != null
                            && innings.getBowlingTeam().players().contains(ball.fielder());
                    if (picked && ball.wicketType() == WicketType.CAUGHT) {
                        tally(tallies, ball.fielder(), bowling).catches++;
                    } else if (picked && ball.wicketType() == WicketType.STUMPED) {
                        tally(tallies, ball.fielder(), bowling).stumpings++;
                    }
                }
            }
        }
        CompetitionFormat format = format(match.type());
        String winner = result.winner() == null ? null : result.winner().name();
        Map.Entry<String, Tally> best = null;
        double most = 0;
        for (Map.Entry<String, Tally> entry : tallies.entrySet()) {
            double score = entry.getValue().figures().score(format, entry.getValue().team.equals(winner));
            if (score > most) {
                best = entry;
                most = score;
            }
        }
        return Optional.ofNullable(best)
                .map(e -> new Named(e.getKey(), e.getValue().team, describe(e.getValue().figures())));
    }

    private static Tally tally(Map<String, Tally> tallies, Player player, Team team) {
        return tallies.computeIfAbsent(player.name(), _ -> new Tally(team.name()));
    }

    private static CompetitionFormat format(MatchType type) {
        if (type.isMultiDay()) {
            return CricketFormats.FOUR_DAY;
        }
        return type.maxBalls() <= MatchType.TWENTY_OVER.maxBalls() ? CricketFormats.T20 : CricketFormats.ONE_DAY;
    }

    private static String describe(Figures figures) {
        List<String> parts = new ArrayList<>();
        if (figures.ballsFaced() > 0) {
            parts.add(figures.runs() + (figures.runs() == 1 ? " run" : " runs"));
        }
        if (figures.ballsBowled() > 0) {
            parts.add(figures.wickets() + "/" + figures.runsConceded());
        }
        if (figures.catches() > 0) {
            parts.add(figures.catches() + (figures.catches() == 1 ? " catch" : " catches"));
        }
        if (figures.stumpings() > 0) {
            parts.add(figures.stumpings() + (figures.stumpings() == 1 ? " stumping" : " stumpings"));
        }
        return String.join(", ", parts);
    }
}
