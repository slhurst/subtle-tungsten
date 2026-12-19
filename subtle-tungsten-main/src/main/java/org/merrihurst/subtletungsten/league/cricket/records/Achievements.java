package org.merrihurst.subtletungsten.league.cricket.records;

import org.merrihurst.subtletungsten.league.board.UserSeason;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.FixtureSimulator;
import org.merrihurst.subtletungsten.league.cricket.InningsScore;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The rules of the achievements: which a manager's seasons have earned, and which a match of theirs does.
 */
public final class Achievements {

    private static final int PLACES_ABOVE_TARGET = 4;
    private static final int LOYAL_SEASONS = 10;
    private static final int DEFENDED = 120;
    private static final int T20_BALLS = 120;
    private static final int CHASED = 300;
    private static final int DOUBLE_HUNDRED = 200;
    private static final int HUNDRED = 100;
    private static final int HAUL = 7;

    private static final Pattern FEW_RUNS = Pattern.compile(" by [1-4] runs?\\b");
    private static final Pattern ONE_WICKET = Pattern.compile(" by 1 wicket\\b");
    private static final Pattern TEN_WICKETS = Pattern.compile(" by 10 wickets\\b");

    private Achievements() {
    }

    /**
     * @param seasons the manager's CV, oldest first
     * @return the first time each season's achievement was earned
     */
    public static List<Feat> fromSeasons(List<UserSeason> seasons) {
        Map<Achievement, Feat> first = new EnumMap<>(Achievement.class);
        for (int i = 0; i < seasons.size(); i++) {
            UserSeason s = seasons.get(i);
            // The seasons before this one that the manager spent with the same side
            List<UserSeason> before = seasons.subList(0, i).stream().filter(b -> b.clubId() == s.clubId()).toList();
            for (Achievement achievement : of(s, before)) {
                first.putIfAbsent(achievement, new Feat(achievement, s.season(), 0, s.clubId(), 0));
            }
        }
        return List.copyOf(first.values());
    }

    private static Set<Achievement> of(UserSeason s, List<UserSeason> before) {
        Set<Achievement> earned = EnumSet.noneOf(Achievement.class);
        if (s.champions()) {
            earned.add(Achievement.CHAMPIONS);
        }
        if (s.promoted()) {
            earned.add(Achievement.PROMOTION);
        }
        if (s.cupWinner()) {
            earned.add(Achievement.CUP_WINNERS);
        }
        if (s.champions() && s.cupWinner()) {
            earned.add(Achievement.THE_DOUBLE);
        }
        if (s.promoted() && ago(before, s, 1).filter(UserSeason::relegated).isPresent()) {
            earned.add(Achievement.BOUNCE_BACK);
        }
        if (s.champions() && ago(before, s, 1).filter(UserSeason::champions).isPresent()
                && ago(before, s, 2).filter(UserSeason::champions).isPresent()) {
            earned.add(Achievement.THREE_IN_A_ROW);
        }
        if (s.targetFinish() > 0 && s.targetFinish() - s.finalPosition() >= PLACES_ABOVE_TARGET) {
            earned.add(Achievement.ABOVE_STATION);
        }
        if (reachedTheTop(s) && before.stream().anyMatch(b -> !b.division().professional())) {
            earned.add(Achievement.FROM_THE_NATIONAL_LEAGUE);
        }
        if (before.size() + 1 >= LOYAL_SEASONS) {
            earned.add(Achievement.LOYAL_SERVANT);
        }
        return earned;
    }

    private static Optional<UserSeason> ago(List<UserSeason> before, UserSeason now, int years) {
        return before.stream().filter(b -> b.season() == now.season() - years).findFirst();
    }

    /**
     * @return whether the side played in its top division that season, or won its way into it
     */
    private static boolean reachedTheTop(UserSeason s) {
        Division standing = s.division().standing();
        return standing.top() || standing.aimedAt().top() && s.promoted();
    }

    /**
     * @param result the fixture's full result, with its figures
     * @param side   the side the manager had in it
     * @return the achievements of a match that this one earned
     */
    public static Set<Achievement> of(Fixture fixture, FixtureResult result, int side) {
        Set<Achievement> earned = EnumSet.noneOf(Achievement.class);
        List<InningsScore> innings = ScoreSummary.of(result).innings();
        for (InningsScore i : innings) {
            if (i.clubId() == side) {
                i.batters().forEach(b -> {
                    if (b.runs() >= DOUBLE_HUNDRED) {
                        earned.add(Achievement.DOUBLE_HUNDRED);
                    }
                    if (b.runs() >= HUNDRED && CricketFormats.T20.equals(fixture.format())) {
                        earned.add(Achievement.T20_HUNDRED);
                    }
                });
            } else if (i.bowlers().stream().anyMatch(b -> b.wickets() >= HAUL)) {
                earned.add(Achievement.SEVEN_WICKETS);
            }
        }
        // A tie or draw settled afterwards, by a super over say, wasn't won in the match
        if (!result.classification().won(side) || result.summary().startsWith(FixtureSimulator.SETTLED_AFTERWARDS)) {
            return earned;
        }
        if (result.summary().contains(" by an innings")) {
            earned.add(Achievement.INNINGS_VICTORY);
        }
        if (FEW_RUNS.matcher(result.summary()).find()) {
            earned.add(Achievement.BY_A_WHISKER);
        }
        if (ONE_WICKET.matcher(result.summary()).find()) {
            earned.add(Achievement.LAST_WICKET);
        }
        if (TEN_WICKETS.matcher(result.summary()).find()) {
            earned.add(Achievement.TEN_WICKETS);
        }
        // Following on is batting twice running
        if (innings.size() == 4 && innings.get(1).clubId() == side && innings.get(2).clubId() == side) {
            earned.add(Achievement.FOLLOW_ON);
        }
        if (innings.size() == 2) {
            InningsScore first = innings.getFirst();
            // An innings the rain cut short is no defence of a small total
            if (CricketFormats.T20.equals(fixture.format()) && first.clubId() == side && first.runs() < DEFENDED
                    && (first.balls() >= T20_BALLS || first.wickets() == 10)) {
                earned.add(Achievement.DEFEND_UNDER_120);
            }
            if (CricketFormats.ONE_DAY.equals(fixture.format()) && innings.getLast().clubId() == side
                    && innings.getLast().runs() >= CHASED) {
                earned.add(Achievement.CHASE_300);
            }
        }
        return earned;
    }

    /**
     * @return {@code feats} with those of {@code found} that are of achievements not yet in it
     */
    public static List<Feat> adding(List<Feat> feats, List<Feat> found) {
        List<Feat> all = new ArrayList<>(feats);
        for (Feat feat : found) {
            if (all.stream().noneMatch(f -> f.achievement() == feat.achievement())) {
                all.add(feat);
            }
        }
        return all.size() == feats.size() ? feats : List.copyOf(all);
    }
}
