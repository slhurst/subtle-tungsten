package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.career.BoardReport;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.FixtureStakes;
import org.merrihurst.subtletungsten.league.career.OwnFixture;
import org.merrihurst.subtletungsten.league.career.Tables;
import org.merrihurst.subtletungsten.league.career.Women;
import org.merrihurst.subtletungsten.league.career.WomensSeason;
import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.league.squad.SeasonDays;
import org.merrihurst.subtletungsten.league.competition.Rivalries;
import org.merrihurst.subtletungsten.league.versus.Sides;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.Classification;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * What the press says of the user's side's matches ({@code docs/press.md}): a preview of the next one and a reaction
 * to each result, written from what rides on it ({@link FixtureStakes}), the two sides' form, their places and their
 * rivalry. Everything is read from the career and nothing is drawn or saved: where there's a choice of words, the
 * fixture's id makes it, so the same career always reads the same.
 * <p>
 * Both take the career as the user's side sees it ({@link WomensSeason#forUser}), and read only the results of the
 * fixtures that come before the one written about, so neither changes as other fixtures of the week are played.
 */
public final class Press {

    /** How many matches back form is read. */
    private static final int FORM = 5;

    /** A run worth remarking on. */
    private static final int STREAK = 3;
    private static final int LONG_RUN = 4;

    /** How many places apart two sides must be for the lower one's win to be an upset. */
    private static final int UPSET = 3;

    /** How many matches a side must have played for its place in the table to say much. */
    private static final int SETTLED = 3;

    /** The most sentences a reaction runs to, the most important first. */
    private static final int REACTION = 2;

    private static final List<String> NUMBERS = List.of("none", "one", "two", "three", "four", "five", "six", "seven",
            "eight", "nine", "ten");

    private static final Comparator<Fixture> ORDER = Comparator.comparingInt(Fixture::week)
            .thenComparingInt(SeasonDays::start).thenComparingLong(Fixture::id);

    private Press() {
    }

    /**
     * @param week when the fixture is played
     */
    public record Preview(long fixtureId, int week, String headline, String text) {
    }

    private enum Form { WON, LOST, DREW }

    /**
     * @return a preview of the side's next unplayed fixture, or empty if it has none
     */
    public static Optional<Preview> preview(Career career, Clubs names, int club) {
        Map<Long, FixtureResult> results = results(career);
        return career.competition().fixtures().stream()
                .filter(f -> f.involves(club) && !results.containsKey(f.id()))
                .min(ORDER)
                .map(fixture -> preview(before(career, fixture, results), names, fixture, club));
    }

    private static Preview preview(Career before, Clubs names, Fixture fixture, int club) {
        int opponent = opponent(fixture, club);
        String us = names.club(club).name();
        String them = names.club(opponent).name();
        String home = names.club(Sides.home(fixture)).name();
        String away = names.club(Sides.away(fixture)).name();
        String ground = names.ground(names.groundOwner(fixture)).name();
        String cup = ClubIds.categoryOf(club) == Category.WOMEN ? "Women's Cup" : "Challenge Cup";
        String competition = fixture.isCup()
                ? "the " + cup + " " + before.sport().structure().cupRoundLabel(fixture.cupRound()).toLowerCase(Locale.ROOT)
                : fixture.division().inSentence();
        List<String> text = new ArrayList<>();
        text.add((fixture.neutralVenue() ? home + " meet " + away : home + " host " + away) + " at " + ground + " in "
                + competition + ".");
        LeagueTable table = table(before, fixture);
        Set<FixtureStakes.Fight> fights = table == null ? Set.of() : FixtureStakes.fights(before, fixture, club, () -> table);
        if (table != null && table.standingOf(club).played() > 0 && table.standingOf(opponent).played() > 0) {
            text.add(us + " are " + place(table, club) + ", " + them + " " + place(table, opponent) + ".");
        }
        if (fixture.isCup()) {
            text.add(before.sport().structure().isFinal(fixture.cupRound()) ? "The cup is on the line."
                    : "Lose, and the cup is over for another year.");
        } else {
            fights.stream().findFirst().ifPresent(fight -> text.add(switch (fight) {
                case TITLE -> "The title is still within reach for " + us + ".";
                case PROMOTION -> us + " can still go up.";
                case RELEGATION -> us + " are not yet safe from the drop.";
            }));
        }
        int rivalry = names.rivalry(club, opponent);
        if (Rivalries.derby(rivalry)) {
            text.add("These two are " + Rivalries.describe(rivalry).toLowerCase(Locale.ROOT)
                    + ", and nobody will need reminding.");
        }
        List<Form> ours = form(before, club);
        List<Form> theirs = form(before, opponent);
        if (ours.isEmpty() && theirs.isEmpty()) {
            text.add("Neither side has played yet, so there is everything to prove.");
        }
        describe(ours).ifPresent(form -> text.add(us + " " + form + "."));
        describe(theirs).ifPresent(form -> text.add(them + " " + form + "."));
        return new Preview(fixture.id(), fixture.week(), headline(before, fixture, fights, rivalry, us, them),
                String.join(" ", text));
    }

    private static String headline(Career before, Fixture fixture, Set<FixtureStakes.Fight> fights, int rivalry,
                                   String us, String them) {
        if (fixture.isCup() && before.sport().structure().isFinal(fixture.cupRound())) {
            return pick(fixture, "A day for silverware", "Final call for " + us);
        }
        if (fights.contains(FixtureStakes.Fight.TITLE)) {
            return pick(fixture, "Title in their sights", "No room for error for " + us);
        }
        if (fights.contains(FixtureStakes.Fight.RELEGATION)) {
            return pick(fixture, "Survival on the line", us + " fight to stay up");
        }
        if (fights.contains(FixtureStakes.Fight.PROMOTION)) {
            return pick(fixture, "Promotion push goes on", us + " eye the step up");
        }
        if (Rivalries.derby(rivalry)) {
            return pick(fixture, "Derby day", "Old scores to settle with " + them);
        }
        if (fixture.isCup()) {
            return pick(fixture, "Cup cricket beckons", us + " go cup hunting");
        }
        return pick(fixture, us + " take on " + them, "Next up: " + them);
    }

    /**
     * @param career the career with the fixture's result among its competition's
     * @return what the press makes of the result for the side, or an empty string if it's nothing to remark on
     */
    public static String reaction(Career career, Clubs names, Fixture fixture, FixtureResult result, int club) {
        Career before = before(career, fixture, results(career));
        int opponent = opponent(fixture, club);
        String us = names.club(club).name();
        String them = names.club(opponent).name();
        Form form = form(fixture, result, club).orElse(null);
        if (form == null) {
            return "";
        }
        boolean won = form == Form.WON;
        boolean lost = form == Form.LOST;
        LeagueTable table = table(before, fixture);
        List<String> said = new ArrayList<>();
        if (fixture.isCup()) {
            if (won) {
                said.add(before.sport().structure().isFinal(fixture.cupRound()) ? us + " have their hands on the cup."
                        : pick(fixture, "The cup run goes on.", us + " march on."));
            } else if (lost) {
                said.add(pick(fixture, "The cup dream is over.", "No more cup cricket for " + us + " this year."));
            }
        } else if (table != null && (won || lost)) {
            FixtureStakes.fights(before, fixture, club, () -> table).stream().findFirst().ifPresent(fight -> said.add(switch (fight) {
                case TITLE -> won ? "A big step in the title race." : "A blow to the title hopes of " + us + ".";
                case PROMOTION -> won ? "The promotion push is very much alive." : "That dents the promotion push.";
                case RELEGATION -> won ? "A priceless win in the fight to stay up." : "The drop looms larger.";
            }));
        }
        if (Rivalries.derby(names.rivalry(club, opponent)) && (won || lost)) {
            said.add(won ? pick(fixture, "Bragging rights belong to " + us + ".",
                    "Beating " + them + " will be savoured.")
                    : "Losing to " + them + ", of all sides, will hurt.");
        }
        run(before, club, form).ifPresent(said::add);
        if (table != null && (won || lost)) {
            upset(table, club, opponent, won).ifPresent(said::add);
        }
        return String.join(" ", said.stream().limit(REACTION).toList());
    }

    private static Optional<String> run(Career before, int club, Form latest) {
        List<Form> earlier = form(before, club);
        if (latest == Form.WON) {
            int wins = leading(earlier, f -> f == Form.WON) + 1;
            if (wins >= STREAK) {
                return Optional.of("That makes " + number(wins) + " wins in a row.");
            }
            int winless = leading(earlier, f -> f != Form.WON);
            return winless >= STREAK ? Optional.of("It ends a run of " + number(winless) + " matches without a win.")
                    : Optional.empty();
        }
        if (latest == Form.LOST) {
            int losses = leading(earlier, f -> f == Form.LOST) + 1;
            if (losses >= STREAK) {
                return Optional.of(capitalised(number(losses)) + " defeats running now, and questions are being asked.");
            }
            int unbeaten = leading(earlier, f -> f != Form.LOST);
            return unbeaten >= LONG_RUN ? Optional.of("It ends an unbeaten run of " + number(unbeaten) + " matches.")
                    : Optional.empty();
        }
        return Optional.empty();
    }

    private static Optional<String> upset(LeagueTable table, int club, int opponent, boolean won) {
        var ours = table.standingOf(club);
        var theirs = table.standingOf(opponent);
        if (ours.played() < SETTLED || theirs.played() < SETTLED) {
            return Optional.empty();
        }
        if (won && ours.position() - theirs.position() >= UPSET) {
            return Optional.of("An upset against a side placed " + BoardReport.ordinal(theirs.position()) + ".");
        }
        if (!won && theirs.position() - ours.position() >= UPSET) {
            return Optional.of("Few saw that coming from a side placed "
                    + BoardReport.ordinal(theirs.position()) + ".");
        }
        return Optional.empty();
    }

    /**
     * @return the form in words, to follow the side's name, or empty if it hasn't played
     */
    private static Optional<String> describe(List<Form> form) {
        if (form.isEmpty()) {
            return Optional.empty();
        }
        int wins = leading(form, f -> f == Form.WON);
        int losses = leading(form, f -> f == Form.LOST);
        int winless = leading(form, f -> f != Form.WON);
        int unbeaten = leading(form, f -> f != Form.LOST);
        if (wins >= STREAK) {
            return Optional.of("have won their last " + number(wins));
        }
        if (losses >= STREAK) {
            return Optional.of("have lost their last " + number(losses));
        }
        if (winless >= LONG_RUN) {
            return Optional.of("are without a win in " + number(winless));
        }
        if (unbeaten >= LONG_RUN) {
            return Optional.of("are unbeaten in " + number(unbeaten));
        }
        int last = Math.min(FORM, form.size());
        long won = form.stream().limit(last).filter(f -> f == Form.WON).count();
        if (last == 1) {
            return Optional.of(switch (form.getFirst()) {
                case WON -> "won last time out";
                case LOST -> "lost last time out";
                case DREW -> "drew last time out";
            });
        }
        return Optional.of("have won " + (won == 0 ? "none" : number((int) won)) + " of their last " + number(last));
    }

    private static int leading(List<Form> form, Predicate<Form> wanted) {
        return (int) form.stream().takeWhile(wanted).count();
    }

    private static String number(int n) {
        return n >= 0 && n < NUMBERS.size() ? NUMBERS.get(n) : String.valueOf(n);
    }

    private static String capitalised(String word) {
        return Character.toUpperCase(word.charAt(0)) + word.substring(1);
    }

    /**
     * @return the side's results this season, latest first, in any competition, without those never played out
     */
    private static List<Form> form(Career before, int club) {
        Map<Long, FixtureResult> results = results(before);
        return before.competition().fixtures().stream()
                .filter(f -> f.involves(club) && results.containsKey(f.id()))
                .sorted(ORDER.reversed())
                .flatMap(f -> form(f, results.get(f.id()), club).stream())
                .toList();
    }

    private static Optional<Form> form(Fixture fixture, FixtureResult result, int club) {
        Classification finish = result.classification();
        return switch (finish.status()) {
            case FINISHED -> Optional.of(finish.won(club) ? Form.WON : finish.lost(club) ? Form.LOST : Form.DREW);
            case UNFINISHED -> fixture.format().canBeDrawn() ? Optional.of(Form.DREW) : Optional.empty();
            case NOT_STARTED -> Optional.empty();
        };
    }

    /**
     * @return the table of a league fixture's division, or {@code null} for a cup tie, or if the career doesn't have
     * both clubs in that division
     */
    private static LeagueTable table(Career career, Fixture fixture) {
        if (fixture.isCup()) {
            return null;
        }
        Map<Integer, Division> divisions = career.competition().divisions();
        return fixture.entrants().stream().allMatch(club -> divisions.get(club) == fixture.division())
                ? Tables.of(career, fixture.division()) : null;
    }

    private static String place(LeagueTable table, int club) {
        return BoardReport.ordinal(table.standingOf(club).position());
    }

    private static int opponent(Fixture fixture, int club) {
        return Sides.opponent(fixture, club);
    }

    /**
     * The results known so far: the competition's, and those of the user's fixtures of the week that have been played
     * ahead of the week ending.
     */
    private static Map<Long, FixtureResult> results(Career career) {
        Map<Long, FixtureResult> results = new HashMap<>();
        Stream.concat(career.competition().results().stream(),
                        career.own().stream().map(OwnFixture::result).filter(Objects::nonNull))
                .forEach(r -> results.put(r.fixtureId(), r));
        return results;
    }

    /**
     * @return the career with only the results of the fixtures that come before this one
     */
    private static Career before(Career career, Fixture fixture, Map<Long, FixtureResult> results) {
        List<FixtureResult> earlier = career.competition().fixtures().stream()
                .filter(f -> ORDER.compare(f, fixture) < 0 && results.containsKey(f.id()))
                .map(f -> results.get(f.id())).toList();
        return career.withCompetition(career.competition().withResults(earlier)).withOwn(List.of());
    }

    private static String pick(Fixture fixture, String... choices) {
        return choices[(int) Math.floorMod(fixture.id(), (long) choices.length)];
    }
}
