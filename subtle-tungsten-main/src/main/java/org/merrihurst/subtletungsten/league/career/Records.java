package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.records.Achievement;
import org.merrihurst.subtletungsten.league.records.Achievements;
import org.merrihurst.subtletungsten.league.records.ClubLeaders;
import org.merrihurst.subtletungsten.league.records.Feat;
import org.merrihurst.subtletungsten.league.records.RecordBook;
import java.util.Objects;
import org.merrihurst.subtletungsten.league.records.Matchups;
import org.merrihurst.subtletungsten.league.records.RecordKind;
import org.merrihurst.subtletungsten.league.squad.CareerLine;
import org.merrihurst.subtletungsten.league.squad.CareerRecord;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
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
    static Career after(Career career, List<Fixture> fixtures, Map<Long, FixtureResult> results) {
        RecordBook book = career.recordBook();
        // In a settled order, as the first to do something keeps the record from those who only equal it
        for (Fixture fixture : fixtures.stream().sorted(Comparator.comparingLong(Fixture::id)).toList()) {
            FixtureResult result = results.get(fixture.id());
            if (result != null) {
                int ground = fixture.neutralVenue() ? 0 : ClubIds.clubOf(fixture.homeClubId());
                book = book.after(fixture, result, ground, ClubIds.categoryOf(fixture.homeClubId()));
            }
        }
        return career.withFeats(feats(career, book, fixtures, results)).withRecordBook(book)
                .withMatchups(matchups(career, fixtures, results));
    }

    /**
     * @return the career's feats with any the side the user manages has earned in the week's fixtures
     */
    private static List<Feat> feats(Career career, RecordBook book, List<Fixture> fixtures,
                                    Map<Long, FixtureResult> results) {
        OptionalInt managed = career.userClub();
        if (managed.isEmpty()) {
            return career.feats();
        }
        int side = managed.getAsInt();
        List<Feat> found = new ArrayList<>();
        for (Fixture fixture : fixtures.stream().sorted(Comparator.comparingLong(Fixture::id)).toList()) {
            FixtureResult result = results.get(fixture.id());
            if (result != null && (fixture.homeClubId() == side || fixture.awayClubId() == side)) {
                int opponent = fixture.homeClubId() == side ? fixture.awayClubId() : fixture.homeClubId();
                Achievements.of(fixture, result, side).forEach(a -> found.add(
                        new Feat(a, fixture.season(), fixture.week(), side, opponent)));
            }
        }
        RecordBook.broken(career.recordBook(), book).stream().filter(mark -> mark.clubId() == side).findFirst()
                .ifPresent(mark -> found.add(new Feat(Achievement.RECORD_BREAKERS, mark.season(), mark.week(), side,
                        mark.opponentId())));
        return Achievements.adding(career.feats(), found);
    }

    /**
     * @return news of the achievements in {@code now} that aren't in {@code before}
     */
    static List<NewsItem> achievementNews(List<Feat> before, List<Feat> now, int season, int week) {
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
    static List<NewsItem> news(Career before, Career after, Clubs clubs) {
        List<NewsItem> news = new ArrayList<>();
        for (RecordBook.Mark mark : RecordBook.broken(before.recordBook(), after.recordBook())) {
            if (toldOf(mark, before, after)) {
                news.add(new NewsItem(before.season(), before.week(), "New record: " + describe(mark, clubs)));
            }
        }
        OptionalInt side = after.userClub();
        if (side.isPresent()) {
            leader(before, after, side.getAsInt(), CareerLine::runs, CLUB_RUNS, "run scorer", clubs, news);
            leader(before, after, side.getAsInt(), CareerLine::wickets, CLUB_WICKETS, "wicket taker", clubs, news);
        }
        news.addAll(achievementNews(before.feats(), after.feats(), before.season(), before.week()));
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
                || before.recordBook().find(mark.kind(), mark.category(), mark.format(), mark.ground(), mark.wicket())
                .filter(old -> old.clubId() == club).isPresent();
    }

    private static void leader(Career before, Career after, int side, ToIntFunction<CareerLine> figure, int least,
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
    static String describe(RecordBook.Mark mark, Clubs clubs) {
        String game = (mark.category() == Category.WOMEN ? "women's " : "")
                + switch (mark.format()) {
            case FOUR_DAY -> "four-day";
            case ONE_DAY -> "one-day";
            case T20 -> "T20";
        };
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
        Map<Integer, String> names = new HashMap<>(career.recordBook().former());
        players(career).forEach(p -> names.put(p.id(), p.player().name()));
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
            return career.matchups();
        }
        return career.matchups().after(fixtures.stream()
                .filter(f -> f.homeClubId() == side.getAsInt() || f.awayClubId() == side.getAsInt())
                .map(f -> results.get(f.id())).filter(Objects::nonNull).toList());
    }

    /**
     * @return {@code after}, keeping the names of those with figures who were in the game {@code before} and are no
     * longer
     */
    static Career remembering(Career before, Career after) {
        Map<Integer, String> gone = players(before)
                .filter(p -> after.squads().records().containsKey(p.id()))
                .collect(Collectors.toMap(LeaguePlayer::id, p -> p.player().name(), (a, _) -> a, HashMap::new));
        players(after).forEach(p -> gone.remove(p.id()));
        // Nobody who has gone meets anyone again, so their part in the matchups goes too
        return after.withRecordBook(after.recordBook().remembering(gone))
                .withMatchups(after.matchups().among(players(after).map(LeaguePlayer::id).collect(Collectors.toSet())));
    }

    /**
     * Starts the record book of a career from before there was one from what its players' figures say: the highest
     * scores and best figures, though not against whom. Partnerships, totals and chases weren't kept.
     */
    public static Career found(Career career) {
        Map<Integer, String> names = names(career);
        List<RecordBook.Mark> marks = new ArrayList<>();
        career.squads().records().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(player -> {
            List<RecordBook.Holder> holder = List.of(new RecordBook.Holder(player.getKey(),
                    names.getOrDefault(player.getKey(), "A former player")));
            for (CareerRecord.Entry entry : player.getValue().entries()) {
                CareerLine line = entry.line();
                if (line.highScore() > 0) {
                    marks.add(new RecordBook.Mark(RecordKind.HIGHEST_SCORE, ClubIds.categoryOf(entry.clubId()),
                            entry.format(), 0, 0, line.highScore(), 0, holder, entry.clubId(), 0, entry.season(), 0));
                }
                if (line.bestWickets() > 0 && line.bestRuns() != null) {
                    marks.add(new RecordBook.Mark(RecordKind.BEST_FIGURES, ClubIds.categoryOf(entry.clubId()),
                            entry.format(), 0, 0, line.bestWickets(), line.bestRuns(), holder, entry.clubId(), 0,
                            entry.season(), 0));
                }
            }
        });
        // The earliest season first, so that of two as good it's the first to do it that holds the record
        marks.sort(Comparator.comparingInt(RecordBook.Mark::season));
        return career.withRecordBook(RecordBook.EMPTY.with(marks));
    }
}
