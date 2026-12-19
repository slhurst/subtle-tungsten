package org.merrihurst.career;

import org.jooq.CloseableDSLContext;
import org.jooq.impl.DSL;
import org.merrihurst.career.choices.ComputerChoices;
import org.merrihurst.career.choices.UserClubChoices;
import org.merrihurst.career.squad.PlayerModel;
import org.merrihurst.career.world.ClubIds;
import org.merrihurst.career.world.PlayerGenerator;
import org.merrihurst.career.world.WorldGenerator;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.league.cricket.CricketAthletes;
import org.merrihurst.subtletungsten.league.cricket.CricketEvents;
import org.merrihurst.subtletungsten.league.cricket.CricketGrounds;
import org.merrihurst.subtletungsten.league.cricket.CricketLine;
import org.merrihurst.subtletungsten.league.cricket.CricketLineUp;
import org.merrihurst.subtletungsten.league.cricket.CricketPlayerModel;
import org.merrihurst.subtletungsten.league.cricket.CricketSport;
import org.merrihurst.subtletungsten.league.cricket.FixturePlayer;
import org.merrihurst.subtletungsten.league.cricket.FixtureSimulator;
import org.merrihurst.subtletungsten.league.cricket.MatchDayTakings;
import org.merrihurst.subtletungsten.league.cricket.OwnMatches;
import org.merrihurst.subtletungsten.league.cricket.history.PreHistory;
import org.merrihurst.subtletungsten.league.cricket.history.PreHistoryBeginnings;
import org.merrihurst.subtletungsten.league.cricket.records.RecordBook;
import org.merrihurst.subtletungsten.league.cricket.records.RecordKind;
import org.merrihurst.subtletungsten.league.cricket.records.Records;
import org.merrihurst.subtletungsten.repository.ClubRepository;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * An engine over the static data, for tests of careers.
 */
public final class Worlds {

    public static final ClubRepository CLUBS;
    /** Cricket's rules for how its players change between seasons, which every engine here is given. */
    public static final PlayerModel MODEL = new CricketPlayerModel();
    public static final CareerEngine ENGINE;
    /** The same engine over {@link QuickFixtures}, for tests of what a season does that don't need real matches. */
    public static final CareerEngine QUICK;

    static {
        try (CloseableDSLContext create = DSL.using("jdbc:sqlite::resource:db/static-data.db?open_mode=1")) {
            CLUBS = new ClubRepository(create);
        }
        PlayerGenerator players = new PlayerGenerator(CricketAthletes.INSTANCE);
        ComputerChoices computer = new ComputerChoices(CLUBS, CricketLineUp.INSTANCE);
        ENGINE = engine(players, computer, new FixtureSimulator(new RainForecast()));
        QUICK = engine(players, computer, new QuickFixtures());
    }

    /**
     * The user's own fixtures are always summed up by the real simulator, as they're real matches; only the others
     * are the given player's.
     */
    private static CareerEngine engine(PlayerGenerator players, ComputerChoices computer, FixturePlayer events) {
        FixtureSimulator simulator = new FixtureSimulator(new RainForecast());
        return new CareerEngine(CLUBS, new org.merrihurst.career.world.YoungPlayers(players), CricketSport.SPORT,
                new WorldGenerator(players, CricketGrounds.INSTANCE),
                new CricketEvents(events), new MatchDayTakings(CLUBS, simulator),
                new PreHistoryBeginnings(new PreHistory(players), CLUBS), computer, new UserClubChoices(computer));
    }

    /**
     * @return the user's own matches as the engine makes and takes them, summed up by the real simulator, as they're
     * real matches
     */
    public static OwnMatches own(CareerEngine engine) {
        return new OwnMatches(CLUBS, new FixtureSimulator(new RainForecast()), engine);
    }

    /**
     * @return the same engine with other fixtures than the user's played by the given player
     */
    static CareerEngine over(FixturePlayer events) {
        PlayerGenerator players = new PlayerGenerator(CricketAthletes.INSTANCE);
        ComputerChoices computer = new ComputerChoices(CLUBS, CricketLineUp.INSTANCE);
        return engine(players, computer, events);
    }

    /**
     * Kent's manager, founded once as it takes a second.
     */
    public static Career founded() {
        return Founded.CAREER;
    }

    /**
     * The founded career after its first season, played with {@link QuickFixtures} and done once.
     */
    public static Career afterFirstSeason() {
        return FirstSeason.CAREER;
    }

    /**
     * @return how many times the first season was stopped at for the mid-season window closing
     */
    public static int windowsInFirstSeason() {
        return FirstSeason.WINDOWS;
    }

    /**
     * Where Continue stopped in the first season, in order, with the career's season and week when it did.
     */
    public record Stop(Decision decision, int season, int week) {
    }

    /**
     * @return the career with a record book of its players' highest scores and best figures, from their figures, for
     * tests that need records but play {@link QuickFixtures}, which set none
     */
    public static Career withRecordsFromFigures(Career career) {
        Map<Integer, String> names = Records.names(career);
        List<RecordBook.Mark> marks = new ArrayList<>();
        career.squads().records().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(player -> {
            var holder = List.of(new RecordBook.Holder(player.getKey(),
                    names.getOrDefault(player.getKey(), "A former player")));
            for (var entry : player.getValue().entries()) {
                CricketLine line = CricketLine.of(entry.line());
                var category = ClubIds.categoryOf(entry.clubId());
                if (line.highScore() > 0) {
                    marks.add(new RecordBook.Mark(RecordKind.HIGHEST_SCORE, category, entry.format(), 0, 0,
                            line.highScore(), 0, holder, entry.clubId(), 0, entry.season(), 0));
                }
                if (line.bestWickets() > 0 && line.bestRuns() != null) {
                    marks.add(new RecordBook.Mark(RecordKind.BEST_FIGURES, category, entry.format(), 0, 0,
                            line.bestWickets(), line.bestRuns(), holder, entry.clubId(), 0, entry.season(), 0));
                }
            }
        });
        marks.sort(Comparator.comparingInt(RecordBook.Mark::season));
        return career.withExtension(RecordBook.EXTENSION, RecordBook.EMPTY.with(marks));
    }

    /**
     * The first season once its last week has been played, held for the hub before the season ends.
     */
    public static Career endOfFirstSeason() {
        return java.util.Objects.requireNonNull(FirstSeason.HELD,
                "the user's club didn't play in the season's last week, so the season wasn't held");
    }

    public static java.util.List<Stop> stopsInFirstSeason() {
        return FirstSeason.STOPS;
    }

    private static final class FirstSeason {
        static final Career CAREER;
        static final Career HELD;
        static final int WINDOWS;
        static final java.util.List<Stop> STOPS = new java.util.ArrayList<>();

        static {
            Career career = founded();
            Career held = null;
            int windows = 0;
            while (career.season() == founded().season()) {
                Advance advance = QUICK.advance(career, UserEvents.NONE);
                career = advance.career();
                STOPS.add(new Stop(advance.decision(), career.season(), career.week()));
                if (CareerEngine.seasonPlayed(career)) {
                    held = career;
                }
                if (advance.decision() instanceof Decision.OwnFixture own) {
                    career = QUICK.simulateOwn(career, own.fixture().id());
                } else if (advance.decision() instanceof Decision.WindowClosing) {
                    windows++;
                }
            }
            CAREER = career;
            HELD = held;
            WINDOWS = windows;
        }
    }

    private static final class Founded {
        static final Career CAREER = ENGINE.found("Sam", java.util.OptionalInt.of(18), 42);
    }

    private Worlds() {
    }
}
