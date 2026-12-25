package org.merrihurst.subtletungsten.league.cricket.records;

import org.merrihurst.career.Career;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.NewsItem;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.records.Achievement;
import org.merrihurst.subtletungsten.league.cricket.records.Achievements;
import org.merrihurst.subtletungsten.league.cricket.records.ClubLeaders;
import org.merrihurst.subtletungsten.league.cricket.records.Feat;
import org.merrihurst.subtletungsten.league.cricket.records.Feats;
import org.merrihurst.subtletungsten.league.cricket.records.RecordBook;
import java.util.Objects;
import org.merrihurst.subtletungsten.league.cricket.records.Matchups;
import org.merrihurst.subtletungsten.league.cricket.records.RecordKind;
import org.merrihurst.subtletungsten.league.cricket.CricketLine;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.career.world.ClubIds;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.LeaguePlayer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Keeps a career's record book as its cricket is played, and tells of what's broken.
 */
public final class Records {

    /**
     * What a side's leading run scorer and wicket taker must have made before going past them is news.
     */
    static final int CLUB_RUNS = 500;
    static final int CLUB_WICKETS = 30;

    private Records() {
    }

    /**
     * @param results the full results of the week's fixtures, by fixture id
     */
    public static Career after(Career career, List<Fixture> fixtures, Map<Long, FixtureResult> results) {
        // The record book, the feats and the matchups are slots a sport keeps only if it lists them
        if (!career.sport().extensions().contains(RecordBook.EXTENSION)) {
            return career;
        }
        RecordBook book = career.extension(RecordBook.EXTENSION);
        List<Bests.Played> played = new ArrayList<>();
        // In a settled order, as the first to do something keeps the record from those who only equal it
        for (Fixture fixture : fixtures.stream().sorted(Comparator.comparingLong(Fixture::id)).toList()) {
            FixtureResult result = results.get(fixture.id());
            if (result != null) {
                int ground = career.sport().structure().host(fixture).stream().map(ClubIds::clubOf).findFirst()
                        .orElse(0);
                Category category = ClubIds.categoryOf(fixture.entrants().getFirst());
                book = book.after(fixture, result, ground, category);
                played.add(new Bests.Played(fixture, result, category));
            }
        }
        Map<Integer, ?> men = career.competition().divisions();
        Map<Integer, ?> women = career.women().divisions();
        Bests bests = career.extension(Bests.EXTENSION)
                .after(played, side -> men.containsKey(side) || women.containsKey(side));
        career = career.withExtension(Feats.EXTENSION, new Feats(feats(career, book, fixtures, results)))
                .withExtension(RecordBook.EXTENSION, book)
                .withExtension(Bests.EXTENSION, bests)
                .withExtension(Matchups.EXTENSION, matchups(career, fixtures, results));
        return career.sport().extensions().contains(Splits.EXTENSION)
                ? career.withExtension(Splits.EXTENSION, career.extension(Splits.EXTENSION).after(fixtures, results))
                : career;
    }

    /**
     * @return the career's feats with any the side the user manages has earned in the week's fixtures
     */
    private static List<Feat> feats(Career career, RecordBook book, List<Fixture> fixtures,
                                    Map<Long, FixtureResult> results) {
        OptionalInt managed = career.userClub();
        if (managed.isEmpty()) {
            return career.extension(Feats.EXTENSION).earned();
        }
        int side = managed.getAsInt();
        List<Feat> found = new ArrayList<>();
        for (Fixture fixture : fixtures.stream().sorted(Comparator.comparingLong(Fixture::id)).toList()) {
            FixtureResult result = results.get(fixture.id());
            if (result != null && fixture.involves(side)) {
                int opponent = Sides.opponent(fixture, side);
                Achievements.of(fixture, result, side).forEach(a -> found.add(
                        new Feat(a, fixture.season(), fixture.week(), side, opponent)));
            }
        }
        RecordBook.broken(career.extension(RecordBook.EXTENSION), book).stream().filter(mark -> mark.clubId() == side)
                .findFirst()
                .ifPresent(mark -> found.add(new Feat(Achievement.RECORD_BREAKERS, mark.season(), mark.week(), side,
                        mark.opponentId())));
        return Achievements.adding(career.extension(Feats.EXTENSION).earned(), found);
    }

    /**
     * @return news of the achievements in {@code now} that aren't in {@code before}
     */
    public static List<NewsItem> achievementNews(List<Feat> before, List<Feat> now, int season, int week) {
        return now.stream()
                .filter(feat -> before.stream().noneMatch(f -> f.achievement() == feat.achievement()))
                .map(feat -> new NewsItem(season, week, "Achievement earned: " + feat.achievement().title()))
                .toList();
    }

    /**
     * @param before the career as the week began
     * @param after  the career once it has been played
     * @return the records broken in the week that the user would hear of (see {@link #toldOf}), and any new leading run scorer or wicket taker of the user's side
     */
    public static List<NewsItem> news(Career before, Career after, Clubs clubs) {
        if (!after.sport().extensions().contains(RecordBook.EXTENSION)) {
            return List.of();
        }
        List<NewsItem> news = new ArrayList<>();
        for (RecordBook.Mark mark : RecordBook.broken(before.extension(RecordBook.EXTENSION),
                after.extension(RecordBook.EXTENSION))) {
            if (toldOf(mark, before, after)) {
                news.add(new NewsItem(before.season(), before.week(), "New record: " + describe(mark, clubs)));
            }
        }
        OptionalInt side = after.userClub();
        if (side.isPresent()) {
            leader(before, after, side.getAsInt(), CricketLine::runs, CLUB_RUNS, "run scorer", clubs, news);
            leader(before, after, side.getAsInt(), CricketLine::wickets, CLUB_WICKETS, "wicket taker", clubs, news);
        }
        news.addAll(achievementNews(before.extension(Feats.EXTENSION).earned(), after.extension(Feats.EXTENSION).earned(),
                before.season(), before.week()));
        return news;
    }

    /**
     * A young career breaks records every week, so only the big ones of the user's own game are news wherever they're
     * set: a score, figures or a total. Partnerships and chases are when the user's side set one or had one taken from
     * it, or it was at their ground.
     */
    private static boolean toldOf(RecordBook.Mark mark, Career before, Career after) {
        if (mark.category() != after.userCategory()) {
            return false;
        }
        if (mark.kind() != RecordKind.PARTNERSHIP && mark.kind() != RecordKind.HIGHEST_CHASE) {
            return true;
        }
        OptionalInt side = after.userClub();
        if (side.isEmpty()) {
            return false;
        }
        int club = side.getAsInt();
        return mark.clubId() == club || mark.opponentId() == club
                || mark.kind() == RecordKind.HIGHEST_CHASE && mark.ground() == ClubIds.clubOf(club)
                || before.extension(RecordBook.EXTENSION)
                .find(mark.kind(), mark.category(), mark.format(), mark.ground(), mark.wicket())
                .filter(old -> old.clubId() == club).isPresent();
    }

    private static void leader(Career before, Career after, int side, ToIntFunction<CricketLine> figure, int least,
                               String what, Clubs clubs, List<NewsItem> news) {
        List<ClubLeaders.Leader> was = ClubLeaders.of(before.squads().records(), side, null, figure, 1);
        List<ClubLeaders.Leader> is = ClubLeaders.of(after.squads().records(), side, null, figure, 1);
        if (was.isEmpty() || is.isEmpty() || figure.applyAsInt(was.getFirst().line()) < least
                || was.getFirst().playerId() == is.getFirst().playerId()) {
            return;
        }
        news.add(new NewsItem(before.season(), before.week(), names(after).getOrDefault(is.getFirst().playerId(),
                "A former player") + " is now " + clubs.club(side).name() + "'s all-time leading " + what + ", with "
                + figure.applyAsInt(is.getFirst().line())));
    }

    /**
     * @return the record in a sentence, such as for a news item
     */
    public static String describe(RecordBook.Mark mark, Clubs clubs) {
        String game = (mark.category() == Category.WOMEN ? "women's " : "")
                + CricketFormats.pick(mark.format(), "four-day", "one-day", "T20");
        String who = mark.holders().stream().map(RecordBook.Holder::name).collect(Collectors.joining(" and "));
        String side = clubs.club(mark.clubId()).name();
        return switch (mark.kind()) {
            case HIGHEST_SCORE -> who + "'s " + mark.value() + (mark.against() == 1 ? " not out" : "") + " for "
                    + side + " is the highest " + game + " score";
            case BEST_FIGURES -> who + "'s " + mark.value() + " for " + mark.against() + " for " + side
                    + " are the best " + game + " figures";
            case PARTNERSHIP -> who + "'s " + mark.value() + " for " + side + " is the highest " + game
                    + " partnership for the " + ordinal(mark.wicket()) + " wicket";
            case HIGHEST_TOTAL -> side + "'s " + mark.value() + " is the highest " + game + " total";
            case HIGHEST_CHASE -> side + "'s " + mark.value() + " to win is the highest " + game
                    + " chase at " + clubs.ground(mark.ground()).name();
        };
    }

    public static String ordinal(int wicket) {
        return switch (wicket) {
            case 1 -> "1st";
            case 2 -> "2nd";
            case 3 -> "3rd";
            default -> wicket + "th";
        };
    }

    /**
     * @return the names of everyone in the game, and of those who have left it that the record book remembers, by id
     */
    public static Map<Integer, String> names(Career career) {
        Map<Integer, String> names = new HashMap<>(career.extension(RecordBook.EXTENSION).former());
        players(career).forEach(p -> names.put(p.id(), p.name()));
        return names;
    }

    private static Stream<LeaguePlayer> players(Career career) {
        return Stream.of(career.market().players().stream(),
                        career.world().amateurRosters().stream().flatMap(r -> r.players().stream()),
                        career.women().players())
                .flatMap(s -> s);
    }

    /**
     * @return the career's matchups with the wickets of the week's fixtures of the side the user manages
     */
    private static Matchups matchups(Career career, List<Fixture> fixtures, Map<Long, FixtureResult> results) {
        OptionalInt side = career.userClub();
        if (side.isEmpty()) {
            return career.extension(Matchups.EXTENSION);
        }
        return career.extension(Matchups.EXTENSION).after(fixtures.stream()
                .filter(f -> f.involves(side.getAsInt()))
                .map(f -> results.get(f.id())).filter(Objects::nonNull).toList());
    }

    /**
     * @return {@code after}, keeping the names of those with figures who were in the game {@code before} and are no
     * longer
     */
    public static Career remembering(Career before, Career after) {
        Map<Integer, String> gone = players(before)
                .filter(p -> after.squads().records().containsKey(p.id()))
                .collect(Collectors.toMap(LeaguePlayer::id, p -> p.name(), (a, _) -> a, HashMap::new));
        players(after).forEach(p -> gone.remove(p.id()));
        Set<Integer> playing = players(after).map(LeaguePlayer::id).collect(Collectors.toSet());
        Career remembered = after.withExtension(RecordBook.EXTENSION,
                        after.extension(RecordBook.EXTENSION).remembering(gone))
                // The season's lists have been kept by its review
                .withExtension(Bests.EXTENSION, after.extension(Bests.EXTENSION).newSeason())
                // Nobody who has gone meets anyone again, so their part in the matchups goes too
                .withExtension(Matchups.EXTENSION, after.extension(Matchups.EXTENSION).among(playing));
        // Nor is a player who has gone shown again, so their splits go too
        return after.sport().extensions().contains(Splits.EXTENSION)
                ? remembered.withExtension(Splits.EXTENSION, after.extension(Splits.EXTENSION).among(playing))
                : remembered;
    }
}
