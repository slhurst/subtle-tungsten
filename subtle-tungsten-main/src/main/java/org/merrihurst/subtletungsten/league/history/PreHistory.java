package org.merrihurst.subtletungsten.league.history;

import org.merrihurst.subtletungsten.league.cricket.CricketTable;
import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.league.competition.Standing;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.merrihurst.subtletungsten.league.cricket.SideScore;
import org.merrihurst.subtletungsten.league.finance.GroundRequirement;
import org.merrihurst.subtletungsten.league.finance.Popularity;
import org.merrihurst.subtletungsten.league.finance.TierEconomics;
import org.merrihurst.subtletungsten.league.versus.ClubMove;
import org.merrihurst.subtletungsten.league.versus.CupDraw;
import org.merrihurst.subtletungsten.league.versus.CupRound;
import org.merrihurst.subtletungsten.league.versus.CupRoundDraw;
import org.merrihurst.subtletungsten.league.versus.GroundGrading;
import org.merrihurst.subtletungsten.league.versus.Outcome;
import org.merrihurst.subtletungsten.league.versus.PromotionRelegation;
import org.merrihurst.subtletungsten.league.versus.SeasonMovement;
import org.merrihurst.subtletungsten.league.versus.Sides;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.league.world.Nationality;
import org.merrihurst.subtletungsten.league.world.PlayerBrief;
import org.merrihurst.subtletungsten.league.world.PlayerGenerator;
import org.merrihurst.subtletungsten.league.world.PlayerRole;
import org.merrihurst.subtletungsten.league.world.Standard;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.league.Region;
import org.merrihurst.subtletungsten.model.league.Rivalry;
import org.merrihurst.subtletungsten.model.league.Stand;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.TreeMap;
import java.util.function.ToDoubleFunction;

/**
 * Plays out the League's history from 1890 to the year before a career begins, without playing a ball. Each result is
 * drawn from the two sides' strengths and the format ({@link ResultOdds}, fitted to {@code FixtureSimulator}), and the
 * season is run by the League's own rules: {@link LeagueTable} puts the clubs in order, {@link PromotionRelegation}
 * moves them, and {@link CupDraw} draws the Challenge Cup. Where those rules don't reach, because the League had one
 * division, or no fourth, or no National League yet, a simpler arrangement of the time takes over: clubs are elected
 * into the League when it grows, and the bottom club of the lowest division is voted out for the best club outside.
 * <p>
 * The history follows the League's timeline (see {@link Era}): ten clubs in 1890 and twelve from 1892, a second
 * division in 1902, the 50-over match from 1905, a third division in 1920, the National League in 1925, the T20 from
 * 1935 and in 1946 a fourth division and four-day matches. City clubs only exist from the year they were founded.
 * <p>
 * It draws from generators of its own, split in a fixed order from the career's seed, and nothing in it runs in
 * parallel, so the same seed always gives the same history. It invents no clubs.
 */
@Component
public final class PreHistory {

    private static final long SALT = 0x7072656869737479L;
    private static final int GREATS_PER_CLUB = 6;
    private static final int TOP_STRENGTH = 84;

    private static final ToDoubleFunction<Club> REGIONAL_NORTHING = club -> club.region() == Region.NORTH ? 53.5 : 51.3;

    private final PlayerGenerator players;

    public PreHistory(PlayerGenerator players) {
        this.players = Objects.requireNonNull(players, "players");
    }

    /**
     * @param clubs      the 70 county and city clubs
     * @param rivalries  the pairs of clubs that are rivals: a derby is closer than the clubs' strengths say
     * @param grounds    each club's ground, by club id, as the static data has them. The history grows them
     * @param careerSeed the career's seed
     * @throws IllegalArgumentException if the clubs aren't the 70, or one has no ground
     */
    public History play(List<Club> clubs, List<Rivalry> rivalries, Map<Integer, Ground> grounds, long careerSeed) {
        return play(clubs, rivalries, grounds, careerSeed, Set.of());
    }

    /**
     * @param avoidNames names that none of the past greats may have, such as the career's players'
     */
    public History play(List<Club> clubs, List<Rivalry> rivalries, Map<Integer, Ground> grounds, long careerSeed,
                        Set<String> avoidNames) {
        return play(clubs, rivalries, grounds, careerSeed, avoidNames, REGIONAL_NORTHING);
    }

    /**
     * @param northing how far north a club is, such as {@code ClubRepository.northing()}, which picks the club that
     *                 crosses the border between the National League's regions when they're uneven. The other
     *                 overloads place a club by its region only, so that the club that crosses is an arbitrary one
     */
    public History play(List<Club> clubs, List<Rivalry> rivalries, Map<Integer, Ground> grounds, long careerSeed,
                        Set<String> avoidNames, ToDoubleFunction<Club> northing) {
        if (clubs.size() != 70) {
            throw new IllegalArgumentException("The history is of the 70 county and city clubs, not " + clubs.size());
        }
        for (Club club : clubs) {
            if (!grounds.containsKey(club.id())) {
                throw new IllegalArgumentException("There's no ground for " + club.name());
            }
        }
        return new Run(clubs, rivalries, grounds, new SplittableRandom(careerSeed ^ SALT), avoidNames, northing).play();
    }

    /** How one club stands as the history goes on. */
    private static final class Side {
        private final Club club;
        private double rating;
        private Popularity popularity = Popularity.ORDINARY;
        private double reputation;
        private double wealth;
        private double capacity;
        private boolean floodlights;
        private boolean exists;
        private Division division;
        private final List<Integer> honours = new ArrayList<>();
        private int titles;
        private int topTitles;
        private int cups;
        private int topSeasons;
        private int lastTitle;
        private final List<Double> capacityHistory = new ArrayList<>();
        // This season's
        private double points;
        private int played;
        private int cupWins;

        private Side(Club club) {
            this.club = club;
        }

        private double share() {
            return played == 0 ? 0.5 : points / played;
        }
    }

    /** One play of the history, which keeps all that changes. */
    private final class Run {
        private final Map<Integer, Club> clubsById = new TreeMap<>();
        private final Map<Integer, Side> sides = new TreeMap<>();
        private final Map<Integer, Ground> staticGrounds;
        private final Map<Integer, Double> derbies = new HashMap<>();
        private final SplittableRandom results;
        private final SplittableRandom cupRandom;
        private final SplittableRandom evolution;
        private final SplittableRandom elections;
        private final SplittableRandom greatsRandom;
        private final SplittableRandom moneyRandom;
        private final Set<String> avoid;
        private final ToDoubleFunction<Club> northing;
        private final long lotsSeed;
        private long nextFixture = 1;
        private final List<History.Season> seasons = new ArrayList<>();
        private final Map<String, History.ClubRecord> records = new TreeMap<>();
        private final double[] highestTotal = new double[3];

        private Run(List<Club> clubs, List<Rivalry> rivalries, Map<Integer, Ground> grounds, SplittableRandom root,
                    Set<String> avoid, ToDoubleFunction<Club> northing) {
            this.northing = northing;
            this.staticGrounds = grounds;
            this.avoid = new HashSet<>(avoid);
            results = root.split();
            cupRandom = root.split();
            evolution = root.split();
            elections = root.split();
            greatsRandom = root.split();
            moneyRandom = root.split();
            lotsSeed = root.nextLong();
            for (Club club : clubs) {
                clubsById.put(club.id(), club);
                Side side = new Side(club);
                side.rating = target(side, null) + 3 * evolution.nextGaussian();
                side.reputation = 10 + 5 * evolution.nextDouble();
                side.capacity = 2_000 * crowd(club) * eraGrowth(Era.FIRST_SEASON);
                side.capacityHistory.add(side.capacity);
                sides.put(club.id(), side);
            }
            for (Rivalry rivalry : rivalries) {
                derbies.put(pair(rivalry.clubId(), rivalry.otherClubId()), 1 - 0.04 * rivalry.strength());
            }
        }

        private History play() {
            for (int season = Era.FIRST_SEASON; season <= Era.PRESENT; season++) {
                Era era = Era.of(season);
                for (Side side : sides.values()) {
                    side.exists = side.club.founded() <= season;
                    side.points = 0;
                    side.played = 0;
                    side.cupWins = 0;
                }
                restructure(era, season);
                seasons.add(playSeason(era, season));
            }
            return finish();
        }

        private History.Season playSeason(Era era, int season) {
            Map<Division, LeagueTable> played = new EnumMap<>(Division.class);
            for (Division division : Division.of(Category.MEN)) {
                List<Integer> members = members(division, era);
                if (members.size() >= 2) {
                    played.put(division, playDivision(division, members, era, season));
                }
            }
            int[] cup = playCup(era, season);
            List<ClubMove> moves = new ArrayList<>();
            Map<Division, LeagueTable> settling = new EnumMap<>(Division.class);
            for (Division division : Division.of(Category.MEN)) {
                boolean counts = division.professional() || season >= 1946;
                settling.put(division, counts && played.containsKey(division) ? played.get(division)
                        : new LeagueTable(division, List.of()));
            }
            Map<Integer, Ground> current = new TreeMap<>();
            sides.forEach((id, side) -> current.put(id, groundOf(side)));
            SeasonMovement movement = new PromotionRelegation(era.grading()).settle(settling, clubsById, current,
                    northing);
            movement.divisions().forEach((division, ids) -> ids.forEach(id -> sides.get(id).division = division));
            moves.addAll(movement.moves());
            if (season < 1946) {
                voteOut(era, played, moves);
            }

            Map<Division, List<Integer>> tables = new EnumMap<>(Division.class);
            played.forEach((division, table) -> tables.put(division, table.clubIds()));
            honour(era, season, played, cup);
            History.Season record = new History.Season(season, tables, cup[0], cup[1], moves, era.points(),
                    era.threeDay() ? 3 : 4);
            evolve(era, season, moves, cup[0]);
            return record;
        }

        /** Elects clubs into the League as it grows, and puts a club outside the League into the National League. */
        private void restructure(Era era, int season) {
            int[] capacity = {0, 0, 0, 0};
            for (int level = 0; level < era.divisions(); level++) {
                capacity[level] = level == 0 ? era.leagueClubs() - Era.CLUBS_PER_DIVISION * (era.divisions() - 1)
                        : Era.CLUBS_PER_DIVISION;
            }
            Division[] levels = {Division.ONE, Division.TWO, Division.THREE, Division.FOUR};
            for (int level = 0; level < era.divisions(); level++) {
                int missing = capacity[level] - leagueSize(levels[level]);
                for (int added = 0; added < missing; added++) {
                    Side elected = elect(null);
                    if (elected == null) {
                        break;
                    }
                    elected.division = levels[level];
                }
            }
            if (season >= 1946) {
                for (Side side : sides.values()) {
                    if (side.exists && side.division == null) {
                        side.division = side.club.region() == Region.NORTH ? Division.NATIONAL_NORTH
                                : Division.NATIONAL_SOUTH;
                    }
                }
            }
        }

        private int leagueSize(Division division) {
            return (int) sides.values().stream().filter(side -> side.exists && side.division == division).count();
        }

        private static final int NORTHERN_PLACES = 23;
        private static final int SOUTHERN_PLACES = 25;

        /**
         * @param region the region the club must be from, or null for either
         * @return the best club outside the League, as the clubs of the day would vote, or null if there is none. The
         * League never holds more of one region than leaves the National League eleven clubs in each
         */
        private Side elect(Region region) {
            long north = sides.values().stream().filter(s -> inLeague(s) && s.club.region() == Region.NORTH).count();
            long south = sides.values().stream().filter(s -> inLeague(s) && s.club.region() == Region.SOUTH).count();
            Side best = null;
            double bestScore = Double.NEGATIVE_INFINITY;
            for (Side side : sides.values()) {
                if (!side.exists || inLeague(side) || (region != null && side.club.region() != region)) {
                    continue;
                }
                boolean northern = side.club.region() == Region.NORTH;
                if (northern ? north >= NORTHERN_PLACES : south >= SOUTHERN_PLACES) {
                    continue;
                }
                double score = side.rating + 2.5 * elections.nextGaussian();
                if (score > bestScore) {
                    best = side;
                    bestScore = score;
                }
            }
            return best;
        }

        private boolean inLeague(Side side) {
            return side.exists && side.division != null && side.division.professional();
        }

        /** The clubs that play in the division this season. Outside the League they play in their regions. */
        private List<Integer> members(Division division, Era era) {
            boolean national = !division.professional();
            Region region = division == Division.NATIONAL_NORTH ? Region.NORTH : Region.SOUTH;
            if (national && !era.nonLeague()) {
                return List.of();
            }
            return sides.values().stream()
                    .filter(side -> side.exists && (national
                            ? side.division == division || side.division == null && side.club.region() == region
                            : side.division == division))
                    .map(side -> side.club.id()).toList();
        }

        private LeagueTable playDivision(Division division, List<Integer> ids, Era era, int season) {
            List<Fixture> fixtures = new ArrayList<>();
            List<FixtureResult> played = new ArrayList<>();
            boolean national = !division.professional();
            for (CompetitionFormat format : era.formats()) {
                int legs = format == CompetitionFormat.FOUR_DAY && !national ? era.longLegs() : 1;
                for (int leg = 0; leg < legs; leg++) {
                    for (int i = 0; i < ids.size(); i++) {
                        for (int j = i + 1; j < ids.size(); j++) {
                            boolean iAtHome = (season + format.ordinal() + leg + i + j) % 2 == 0;
                            int home = iAtHome ? ids.get(i) : ids.get(j);
                            int away = iAtHome ? ids.get(j) : ids.get(i);
                            Fixture fixture = new Fixture(nextFixture++, season, 1, format, division, 0, home, away,
                                    false);
                            fixtures.add(fixture);
                            played.add(play(fixture, era));
                        }
                    }
                }
            }
            return LeagueTable.of(division, ids, fixtures, played, List.of(), era.points(), CricketTable.RULES,
                    new SplittableRandom(lotsSeed + season * 10L + division.ordinal()));
        }

        private ResultOdds odds(CompetitionFormat format, Side home, Side away, boolean threeDay, boolean neutral) {
            double ease = derbies.getOrDefault(pair(home.club.id(), away.club.id()), 1.0);
            double middle = (home.rating + away.rating) / 2;
            double half = (home.rating - away.rating) / 2 * ease;
            return ResultOdds.of(format, middle + half, middle - half, threeDay, neutral);
        }

        private FixtureResult play(Fixture fixture, Era era) {
            Side home = sides.get(Sides.home(fixture));
            Side away = sides.get(Sides.away(fixture));
            Outcome outcome = odds(fixture.format(), home, away, era.threeDay(), fixture.neutralVenue()).draw(results);
            double homeShare = switch (outcome) {
                case HOME_WIN -> 1;
                case AWAY_WIN -> 0;
                default -> 0.5;
            };
            home.points += homeShare;
            away.points += 1 - homeShare;
            home.played++;
            away.played++;
            SideScore[] scores = scores(fixture, outcome, era, home, away);
            int days = fixture.format() == CompetitionFormat.FOUR_DAY ? (era.threeDay() ? 3 : 4) : 1;
            return new FixtureResult(fixture.id(), outcome.classify(fixture), List.of(), "", days,
                    new ScoreSummary(scores[0], scores[1]));
        }

        private SideScore[] scores(Fixture fixture, Outcome outcome, Era era, Side home, Side away) {
            CompetitionFormat format = fixture.format();
            if (format == CompetitionFormat.FOUR_DAY) {
                int base = (int) (330 + 70 * results.nextGaussian());
                int lead = outcome == Outcome.HOME_WIN || outcome == Outcome.AWAY_WIN ? 40 + results.nextInt(160) : 0;
                return new SideScore[]{new SideScore(Math.max(60, base + (outcome == Outcome.HOME_WIN ? lead : 0)), 10, 0),
                        new SideScore(Math.max(60, base + (outcome == Outcome.AWAY_WIN ? lead : 0)), 10, 0)};
            }
            int allocation = format == CompetitionFormat.ONE_DAY ? 300 : 120;
            double mean = format == CompetitionFormat.ONE_DAY
                    ? Math.min(255, 190 + 0.6 * (fixture.season() - 1905)) : Math.min(165, 125 + 0.45 * (fixture.season() - 1935));
            double base = mean * (1 + 0.12 * results.nextGaussian());
            double margin = mean * 0.1 * (1 + Math.abs(results.nextGaussian()));
            boolean won = outcome == Outcome.HOME_WIN || outcome == Outcome.AWAY_WIN;
            int homeRuns = (int) Math.max(30, base + (outcome == Outcome.HOME_WIN ? margin / 2 : won ? -margin / 2 : 0));
            int awayRuns = (int) Math.max(30, base + (outcome == Outcome.AWAY_WIN ? margin / 2 : won ? -margin / 2 : 0));
            boolean homeChased = results.nextBoolean();
            int homeBalls = homeChased && outcome == Outcome.HOME_WIN ? (int) (allocation * (0.75 + 0.25 * results.nextDouble())) : allocation;
            int awayBalls = !homeChased && outcome == Outcome.AWAY_WIN ? (int) (allocation * (0.75 + 0.25 * results.nextDouble())) : allocation;
            int slot = format == CompetitionFormat.ONE_DAY ? 0 : 1;
            if (outcome != Outcome.NO_RESULT && outcome != Outcome.ABANDONED) {
                noteTotal(slot, Math.max(homeRuns, awayRuns), homeRuns >= awayRuns ? home : away, fixture.season());
            }
            return new SideScore[]{new SideScore(homeRuns, homeBalls == allocation ? 7 : 4, homeBalls),
                    new SideScore(awayRuns, awayBalls == allocation ? 7 : 4, awayBalls)};
        }

        private void noteTotal(int slot, int runs, Side side, int season) {
            if (runs > highestTotal[slot]) {
                highestTotal[slot] = runs;
                String name = slot == 0 ? "Highest 50-over total" : "Highest T20 total";
                records.put(name, new History.ClubRecord(name, side.club.id(), season, Integer.toString(runs)));
            }
        }

        /** @return the cup's winner and runner-up */
        private int[] playCup(Era era, int season) {
            List<Integer> entrants = sides.values().stream().filter(side -> side.exists).map(s -> s.club.id()).toList();
            CupDraw draw = new CupDraw();
            CupRound[] rounds = CupRound.values();
            int round = 0;
            while (entrants.size() - rounds[round].survivors() < 0
                    || 2 * (entrants.size() - rounds[round].survivors()) > entrants.size()) {
                round++;
            }
            int finalist = -1;
            for (; round < rounds.length; round++) {
                CupRoundDraw drawn = draw.draw(rounds[round], season, entrants, nextFixture, cupRandom);
                nextFixture += drawn.ties().size();
                List<FixtureResult> played = new ArrayList<>();
                for (Fixture tie : drawn.ties()) {
                    FixtureResult result = cupTie(tie, era);
                    played.add(result);
                    if (rounds[round] == CupRound.FINAL) {
                        finalist = result.classification().won(Sides.home(tie)) ? Sides.away(tie) : Sides.home(tie);
                    }
                    int winner = result.classification().won(Sides.home(tie)) ? Sides.home(tie) : Sides.away(tie);
                    sides.get(winner).cupWins++;
                }
                entrants = drawn.winners(played);
            }
            return new int[]{entrants.getFirst(), finalist};
        }

        /** A cup tie has to have a winner, so what the league match would leave level is replayed: a coin, loaded. */
        private FixtureResult cupTie(Fixture tie, Era era) {
            Side home = sides.get(Sides.home(tie));
            Side away = sides.get(Sides.away(tie));
            Outcome outcome = odds(era.cupFormat(), home, away, era.threeDay(), tie.neutralVenue()).draw(cupRandom);
            if (outcome != Outcome.HOME_WIN && outcome != Outcome.AWAY_WIN) {
                outcome = cupRandom.nextDouble() < ResultOdds.homeShare(era.cupFormat(), home.rating, away.rating,
                        tie.neutralVenue())
                        ? Outcome.HOME_WIN : Outcome.AWAY_WIN;
            }
            return new FixtureResult(tie.id(), outcome.classify(tie), List.of(), "", 1,
                    new ScoreSummary(SideScore.NONE, SideScore.NONE));
        }

        /**
         * Before the war the clubs voted out their worst: the bottom club of the lowest division stands against the best
         * club of its own region outside the League.
         */
        private void voteOut(Era era, Map<Division, LeagueTable> played, List<ClubMove> moves) {
            Division lowest = new Division[]{Division.ONE, Division.TWO, Division.THREE, Division.FOUR}[era.divisions() - 1];
            LeagueTable table = played.get(lowest);
            if (table == null) {
                return;
            }
            Side bottom = sides.get(table.clubIds().getLast());
            if (bottom.division != lowest) {
                return;
            }
            Side challenger = null;
            double best = Double.NEGATIVE_INFINITY;
            for (Side side : sides.values()) {
                if (side.exists && side.division == null && side.club.region() == bottom.club.region()) {
                    double score = side.rating + 2 * elections.nextGaussian() + championBonus(side, played);
                    if (score > best) {
                        best = score;
                        challenger = side;
                    }
                }
            }
            if (challenger != null && best > bottom.rating - 1.5) {
                Division outside = bottom.club.region() == Region.NORTH ? Division.NATIONAL_NORTH : Division.NATIONAL_SOUTH;
                moves.add(new ClubMove(bottom.club.id(), lowest, outside, ClubMove.Reason.RELEGATED));
                moves.add(new ClubMove(challenger.club.id(), outside, lowest, ClubMove.Reason.PROMOTED));
                bottom.division = null;
                challenger.division = lowest;
            }
        }

        private double championBonus(Side side, Map<Division, LeagueTable> played) {
            LeagueTable table = played.get(side.club.region() == Region.NORTH ? Division.NATIONAL_NORTH
                    : Division.NATIONAL_SOUTH);
            return table != null && table.clubIds().getFirst() == side.club.id() ? 4 : 0;
        }

        private void honour(Era era, int season, Map<Division, LeagueTable> played, int[] cup) {
            sides.get(cup[0]).cups++;
            sides.get(cup[0]).honours.add(season);
            played.forEach((division, table) -> {
                Side champion = sides.get(table.clubIds().getFirst());
                champion.titles++;
                champion.lastTitle = season;
                if (division == Division.ONE) {
                    champion.topTitles++;
                    champion.honours.add(season);
                    topFlightRecord(era, season, table, champion);
                    table.clubIds().forEach(id -> sides.get(id).topSeasons++);
                }
            });
        }

        private void topFlightRecord(Era era, int season, LeagueTable table, Side champion) {
            Standing top = table.standings().getFirst();
            int games = top.played();
            int opponents = table.standings().size() - 1;
            int best = 0;
            for (CompetitionFormat format : era.formats()) {
                int legs = format == CompetitionFormat.FOUR_DAY ? era.longLegs() : 1;
                best += opponents * legs * era.points().of(format).win();
            }
            if (games == 0 || best == 0) {
                return;
            }
            int share = (int) Math.round(100.0 * top.points() / best);
            String name = "Most points in a " + Division.ONE.label() + " season, as a share of the most possible";
            History.ClubRecord held = records.get(name);
            if (held == null || share > Integer.parseInt(held.value().replace("%", ""))) {
                records.put(name, new History.ClubRecord(name, champion.club.id(), season, share + "%"));
            }
        }

        private void evolve(Era era, int season, List<ClubMove> moves, int cupWinner) {
            Set<Integer> promoted = new HashSet<>();
            Set<Integer> relegated = new HashSet<>();
            for (ClubMove move : moves) {
                if (move.reason() == ClubMove.Reason.PROMOTED) {
                    promoted.add(move.clubId());
                } else if (move.reason() == ClubMove.Reason.RELEGATED) {
                    relegated.add(move.clubId());
                }
            }
            for (Side side : sides.values()) {
                if (!side.exists) {
                    continue;
                }
                double share = side.share();
                double target = target(side, side.division);
                double jolt = evolution.nextDouble() < 0.04 ? 5 * evolution.nextGaussian() : 0;
                side.rating += 0.25 * (target - side.rating) + 3 * (share - 0.5) + 2.6 * evolution.nextGaussian() + jolt;
                Popularity popularity = side.popularity;
                for (int step = 0; step < 10; step++) {
                    popularity = popularity.weekly(share, side.cupWins, 0);
                }
                if (promoted.contains(side.club.id())) {
                    popularity = popularity.promoted();
                } else if (relegated.contains(side.club.id())) {
                    popularity = popularity.relegated();
                }
                side.popularity = popularity;
                double prestige = prestige(side.division) + (side.club.id() == cupWinner ? 20 : 0);
                side.reputation = 0.95 * side.reputation + 0.05 * Math.min(100, prestige);
                side.wealth = 0.85 * side.wealth + 0.4 * (share - 0.5) + (promoted.contains(side.club.id()) ? 0.15 : 0)
                        - (relegated.contains(side.club.id()) ? 0.1 : 0) + 0.07 * moneyRandom.nextGaussian();
                grow(side, season);
            }
        }

        private void grow(Side side, int season) {
            double wanted = tierBase(side.division) * crowd(side.club) * (0.85 + 0.3 * side.popularity.score() / 100)
                    * eraGrowth(season);
            side.capacity = wanted > side.capacity ? side.capacity + 0.08 * (wanted - side.capacity)
                    : side.capacity * 0.995;
            side.capacityHistory.add(side.capacity);
            double chance = season >= 1960 && side.division != null && side.division.tier() <= 2 ? 0.3
                    : season >= 1935 && side.capacity >= 5_000 ? 0.1 : 0;
            if (!side.floodlights && evolution.nextDouble() < chance) {
                side.floodlights = true;
            }
        }

        private Ground groundOf(Side side) {
            Ground base = staticGrounds.get(side.club.id());
            int capacity = (int) side.capacity;
            return new Ground(side.club.id(), base.name(), List.of(new Stand("Ground", capacity)), side.floodlights,
                    Math.clamp(1 + capacity / 2_500, 1, 5), 0, base.pitchLeaning(), base.boundary());
        }

        private History finish() {
            Map<Integer, Division> start = new TreeMap<>();
            sides.forEach((id, side) -> start.put(id, side.division));
            checkShape(start);
            Map<Integer, Ground> grounds = new TreeMap<>();
            Map<Integer, History.Legacy> legacies = new TreeMap<>();
            Set<Integer> ambitious = ambitious();
            for (Side side : sides.values()) {
                grounds.put(side.club.id(), startingGround(side, ambitious.contains(side.club.id())));
                legacies.put(side.club.id(), legacy(side));
            }
            List<History.PastGreat> greats = greats();
            List<History.ClubRecord> list = new ArrayList<>(records.values());
            addCountRecords(list);
            return new History(Era.FIRST_SEASON, Era.PRESENT, seasons, start, grounds, legacies, greats, list);
        }

        private void checkShape(Map<Integer, Division> start) {
            Map<Division, Integer> counts = new EnumMap<>(Division.class);
            start.values().forEach(division -> counts.merge(division, 1, Integer::sum));
            for (Division division : Division.of(Category.MEN)) {
                int wanted = division.professional() ? 12 : 11;
                if (counts.getOrDefault(division, 0) != wanted) {
                    throw new IllegalStateException("The history left " + counts.getOrDefault(division, 0) + " clubs in "
                            + division.label());
                }
            }
        }

        /**
         * The clubs with the biggest grounds in each division, the top half of it, whose grounds already meet the
         * grading of the division above. Without them every ground would start exactly at its own division's standard
         * and the first season's promotions would all be refused. Half is a judgement: enough that most of a table's
         * top two have a ground that grades, few enough that grading still bites.
         */
        private Set<Integer> ambitious() {
            Map<Division, List<Side>> byDivision = new EnumMap<>(Division.class);
            sides.values().forEach(side -> byDivision.computeIfAbsent(side.division, _ -> new ArrayList<>()).add(side));
            Set<Integer> chosen = new HashSet<>();
            byDivision.values().forEach(list -> list.stream()
                    .sorted(Comparator.comparingDouble((Side side) -> -side.capacity).thenComparingInt(s -> s.club.id()))
                    .limit(list.size() / 2).forEach(side -> chosen.add(side.club.id())));
            return chosen;
        }

        private static Division above(Division division) {
            return switch (division) {
                case ONE -> Division.ONE;
                case TWO -> Division.ONE;
                case THREE -> Division.TWO;
                case FOUR -> Division.THREE;
                case NATIONAL_NORTH, NATIONAL_SOUTH -> Division.FOUR;
                case WOMEN_PREMIER, WOMEN_CHAMPIONSHIP -> Division.WOMEN_PREMIER;
                case WOMEN_NORTH, WOMEN_SOUTH -> Division.WOMEN_CHAMPIONSHIP;
            };
        }

        private Ground startingGround(Side side, boolean ambitious) {
            Ground base = staticGrounds.get(side.club.id());
            Division aimed = ambitious ? above(side.division) : side.division;
            GroundRequirement needed = GroundGrading.STANDARD.requirements().get(aimed);
            int staticCapacity = Math.max(1, base.capacity());
            double wanted = Math.clamp(side.capacity, 0.6 * staticCapacity, 1.8 * staticCapacity);
            if (needed != null) {
                wanted = Math.max(wanted, needed.capacity() * 1.03);
            }
            double factor = wanted / staticCapacity;
            List<Stand> stands = new ArrayList<>();
            int total = 0;
            for (Stand stand : base.stands()) {
                int capacity = (int) Math.round(stand.capacity() * factor / 50) * 50;
                stands.add(new Stand(stand.name(), capacity));
                total += capacity;
            }
            int shortfall = ((int) Math.ceil(wanted) - total + 49) / 50 * 50;
            if (shortfall > 0 && !stands.isEmpty()) {
                Stand largest = stands.stream().max(Comparator.comparingInt(Stand::capacity)).orElseThrow();
                stands.set(stands.indexOf(largest), new Stand(largest.name(), largest.capacity() + shortfall));
            }
            int pavilion = Math.max(needed == null ? 1 : needed.pavilion(), Math.clamp(1 + (int) wanted / 2_500, 1, 5));
            return new Ground(base.clubId(), base.name(), stands, side.floodlights || needed != null && needed.floodlights(),
                    Math.max(pavilion, base.pavilion()), (int) Math.round(base.hospitalityBoxes() * factor),
                    base.pitchLeaning(), base.boundary());
        }

        private History.Legacy legacy(Side side) {
            Division division = side.division;
            TierEconomics tier = TierEconomics.of(division);
            double bill = 22.0 * Standard.of(division).averageWage();
            double recentGrowth = Math.max(0, side.capacity - side.capacityHistory.get(
                    Math.max(0, side.capacityHistory.size() - 8)));
            double loans = Math.min(0.7 * tier.creditLimit(), recentGrowth * 900 * 0.6);
            double overdraft = Math.min(0.7 * tier.overdraft(), Math.max(0, -side.wealth) * bill);
            long cash = Math.round(Math.max(0.02, side.wealth) * bill / 1_000) * 1_000;
            long debt = Math.round((loans + overdraft) / 1_000) * 1_000;
            return new History.Legacy(side.club.id(), (int) Math.round(Math.clamp(side.reputation, 0, 100)),
                    (int) Math.round(side.popularity.score()), cash, debt, side.titles, side.topTitles, side.cups,
                    side.topSeasons);
        }

        private void addCountRecords(List<History.ClubRecord> list) {
            addMost(list, "Most " + Division.ONE.label() + " titles", s -> s.topTitles);
            addMost(list, "Most Challenge Cups", s -> s.cups);
            addMost(list, "Most seasons in " + Division.ONE.inSentence(), s -> s.topSeasons);
        }

        private void addMost(List<History.ClubRecord> list, String name, java.util.function.ToIntFunction<Side> count) {
            Side most = sides.values().stream().max(Comparator.comparingInt(count).thenComparing(s -> -s.club.id()))
                    .orElseThrow();
            list.add(new History.ClubRecord(name, most.club.id(), Math.max(most.lastTitle, Era.FIRST_SEASON),
                    Integer.toString(count.applyAsInt(most))));
        }

        private List<History.PastGreat> greats() {
            List<History.PastGreat> greats = new ArrayList<>();
            int id = -1;
            for (Side side : sides.values()) {
                double fame = 3 * side.topTitles + 1.5 * side.cups + 0.1 * side.topSeasons
                        + 0.5 * (side.titles - side.topTitles);
                int count = Math.min(GREATS_PER_CLUB, (int) Math.round(fame / 5));
                if (count == 0 && fame > 0) {
                    count = 1;
                }
                for (int i = 0; i < count; i++) {
                    int peak = side.honours.isEmpty()
                            ? side.club.founded() + 10 + greatsRandom.nextInt(Math.max(1, Era.PRESENT - side.club.founded() - 10))
                            : side.honours.get(greatsRandom.nextInt(side.honours.size()));
                    int born = peak - 26 - greatsRandom.nextInt(4);
                    int first = Math.max(Era.FIRST_SEASON, born + 18 + greatsRandom.nextInt(4));
                    int last = Math.min(Era.PRESENT, Math.max(first, born + 33 + greatsRandom.nextInt(8)));
                    LeaguePlayer player = players.generate(id--, new PlayerBrief(role(), nationality(side, peak),
                            side.club.region(), 27, TOP_STRENGTH + greatsRandom.nextInt(10)), avoid, greatsRandom);
                    greats.add(new History.PastGreat(player, side.club.id(), born, first, last));
                }
            }
            return greats;
        }

        private PlayerRole role() {
            int draw = greatsRandom.nextInt(20);
            return draw < 7 ? PlayerRole.BATTER : draw < 8 ? PlayerRole.WICKETKEEPER : draw < 11 ? PlayerRole.ALL_ROUNDER
                    : draw < 17 ? PlayerRole.PACE_BOWLER : PlayerRole.SPINNER;
        }

        private Nationality nationality(Side side, int peak) {
            double overseas = peak < 1960 ? 0.03 : peak < 1995 ? 0.25 : 0.35;
            if (greatsRandom.nextDouble() >= overseas) {
                return ClubIds.isWelsh(side.club.id()) ? Nationality.WELSH : Nationality.ENGLISH;
            }
            Nationality[] visitors = {Nationality.AUSTRALIAN, Nationality.SOUTH_AFRICAN, Nationality.WEST_INDIAN,
                    Nationality.NEW_ZEALANDER, Nationality.INDIAN, Nationality.PAKISTANI};
            return visitors[greatsRandom.nextInt(visitors.length)];
        }
    }

    private static int pair(int one, int other) {
        return Math.min(one, other) * 1_000 + Math.max(one, other);
    }

    private static double crowd(Club club) {
        return Math.clamp(Math.sqrt(club.population() / 1_200_000.0), 0.35, 1.7);
    }

    private static double baseRating(Club club) {
        double scale = Math.clamp((Math.log(club.population()) - 10.2) / 5.3, 0, 1);
        return 40 + 30 * scale;
    }

    /** What a club's strength settles at in a division: the division's, pulled towards what its catchment supports. */
    private static double target(Side side, Division division) {
        double standard = division == null ? 40 : Standard.of(division).strength();
        return 0.7 * standard + 0.3 * baseRating(side.club);
    }

    private static double prestige(Division division) {
        return division == null ? 10 : switch (division) {
            case ONE -> 80;
            case TWO -> 55;
            case THREE -> 40;
            case FOUR -> 30;
            case NATIONAL_NORTH, NATIONAL_SOUTH -> 15;
            case WOMEN_PREMIER, WOMEN_CHAMPIONSHIP, WOMEN_NORTH, WOMEN_SOUTH -> prestige(division.standing());
        };
    }

    private static double tierBase(Division division) {
        return division == null ? 1_200 : switch (division) {
            case ONE -> 22_000;
            case TWO -> 11_000;
            case THREE -> 6_500;
            case FOUR -> 3_800;
            case NATIONAL_NORTH, NATIONAL_SOUTH -> 2_000;
            case WOMEN_PREMIER, WOMEN_CHAMPIONSHIP, WOMEN_NORTH, WOMEN_SOUTH -> tierBase(division.standing());
        };
    }

    /** Crowds, and so grounds, were smaller in the early years. */
    private static double eraGrowth(int season) {
        return Math.clamp(0.5 + 0.5 * (season - Era.FIRST_SEASON) / 60.0, 0.5, 1.0);
    }
}
