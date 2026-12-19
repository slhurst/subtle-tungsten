package org.merrihurst.subtletungsten.league.cricket;

import com.google.common.base.Preconditions;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.league.career.OwnFixture;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.ClubChoices;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.CoachingStaff;
import org.merrihurst.subtletungsten.league.career.Purpose;
import org.merrihurst.subtletungsten.league.career.Streams;
import org.merrihurst.subtletungsten.league.coaches.Coaching;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.cricket.FixtureSetup;
import org.merrihurst.subtletungsten.league.cricket.FixtureSide;
import org.merrihurst.subtletungsten.league.cricket.FixtureSimulator;
import org.merrihurst.subtletungsten.league.cricket.Injuries;
import org.merrihurst.subtletungsten.league.market.MarketBook;
import org.merrihurst.subtletungsten.league.records.Matchups;
import org.merrihurst.subtletungsten.league.squad.Availability;
import org.merrihurst.subtletungsten.league.squad.Candidate;
import org.merrihurst.subtletungsten.league.squad.CareerRecord;
import org.merrihurst.subtletungsten.league.squad.DressingRoom;
import org.merrihurst.subtletungsten.league.squad.PlayerCondition;
import org.merrihurst.subtletungsten.league.squad.SeasonDays;
import org.merrihurst.subtletungsten.league.squad.Selection;
import org.merrihurst.subtletungsten.league.squad.Temperament;
import org.merrihurst.subtletungsten.league.versus.Sides;
import org.merrihurst.subtletungsten.league.world.ClubRoster;
import org.merrihurst.subtletungsten.model.HeadToHead;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.random.RandomGenerator;

/**
 * Picks the sides for fixtures and sets them up to be played: who is available, who plays, how each is playing and how
 * tired, and which ground the match is on. Everything it draws comes from generators of the fixture, so a fixture is
 * set up the same wherever and whenever it is.
 */
public final class Matchmaking {

    /**
     * What a side was picked from, which makes its team.
     */
    public record Picked(Selection selection, List<Candidate> roster) {
    }

    private final Career career;
    private final Clubs clubs;
    private final MarketBook book;
    private final ClubChoicesFor choices;
    private final Map<Integer, Coaching> coaching;

    /**
     * @param choices says whose decisions a club's are
     */
    public interface ClubChoicesFor {
        ClubChoices of(int clubId);
    }

    public Matchmaking(Career career, Clubs clubs, MarketBook book, ClubChoicesFor choices) {
        this.career = career;
        this.clubs = clubs;
        this.book = book;
        this.choices = choices;
        this.coaching = CoachingStaff.coaching(career);
    }

    /**
     * @param conditions the players' conditions, which the caller moves on after each day's play
     */
    public Picked pick(int clubId, Fixture fixture, Map<Integer, PlayerCondition> conditions) {
        List<Candidate> roster = candidates(clubId, fixture, conditions);
        ClubChoices club = choices.of(clubId);
        return new Picked(club.selection(career, clubId, fixture, roster), roster);
    }

    /**
     * Everyone a club can pick from for a fixture, as the match will find them: the draw of who is free is the
     * fixture's, so asking before the match gives the same answer, as long as the roster hasn't changed.
     */
    public List<Candidate> candidates(int clubId, Fixture fixture, Map<Integer, PlayerCondition> conditions) {
        RandomGenerator availability = Streams.of(career.seed(), Purpose.AVAILABILITY, career.season(),
                fixture.week(), Math.toIntExact(fixture.id() * 2 + fixture.entrants().indexOf(clubId)));
        PlayerCondition start = new PlayerCondition(0, 0, 0, 0, 0);
        List<Candidate> roster = new ArrayList<>();
        for (LeaguePlayer player : players(clubId, Sides.opponent(fixture, clubId))) {
            boolean fullTime = !clubs.amateur(clubId) && book.contract(player.id()).map(Contract::fullTime).orElse(false);
            roster.add(new Candidate(player, conditions.getOrDefault(player.id(), start),
                    Availability.free(fullTime, fixture, availability)));
        }
        return roster;
    }

    private List<LeaguePlayer> players(int clubId, int opponentId) {
        if (clubs.amateur(clubId)) {
            return career.world().amateurRoster(clubId).orElseThrow().players();
        }
        List<LeaguePlayer> eligible = book.eligible(clubId, opponentId);
        // A women's side outside the pyramid has no contracts, and plays as an amateur club does
        return eligible.isEmpty()
                ? career.world().amateurRoster(clubId).map(ClubRoster::players).orElse(eligible)
                : eligible;
    }

    /**
     * The user's fixture as its match is made: both sides picked, the home side first, and each made a team with the
     * form it carries, drawn home side first as {@link #setup} draws it, so the user plays the fixture a simulation
     * would have.
     *
     * @param userAtHome whether the user's side is the one at home, which a match lists first
     */
    public record Made(Picked home, Picked away, Team homeTeam, Team awayTeam, boolean userAtHome) {

        /**
         * @return both sides as the user's fixture keeps them, home side first
         */
        public List<OwnFixture.Pick> picks() {
            return List.of(
                    new OwnFixture.Pick(Math.toIntExact(homeTeam.id()), home.selection().xi(), home.selection().keeperId()),
                    new OwnFixture.Pick(Math.toIntExact(awayTeam.id()), away.selection().xi(), away.selection().keeperId()));
        }

        /**
         * @param seed the fixture's seed, which draws the match's own form as a simulation would
         * @return the two teams ready to play, the user's first
         */
        public List<Team> userFirst(int seed) {
            List<Team> formed = FixtureSimulator.formed(homeTeam, awayTeam, seed);
            return userAtHome ? formed : List.of(formed.get(1), formed.get(0));
        }
    }

    /**
     * @param user the club whose fixture it is
     * @param form the fixture's generator of carried form
     */
    public Made make(Fixture fixture, int user, Map<Integer, PlayerCondition> conditions, RandomGenerator form) {
        int homeId = Sides.home(fixture);
        int awayId = Sides.away(fixture);
        Picked home = pick(homeId, fixture, conditions);
        Picked away = pick(awayId, fixture, conditions);
        Team homeTeam = CricketLineUp.team(home.selection(), home.roster(), clubs.club(homeId).name(), homeId, form);
        Team awayTeam = CricketLineUp.team(away.selection(), away.roster(), clubs.club(awayId).name(), awayId, form);
        return new Made(home, away, homeTeam, awayTeam, homeId == user);
    }

    /**
     * The setup of a fixture the user played, from the XIs picked when its match was made.
     *
     * @param everyone every player of the career's clubs, by id
     */
    public static FixtureSetup played(Career career, Clubs clubs, Fixture fixture, OwnFixture own,
                                      Map<Integer, LeaguePlayer> everyone) {
        FixtureSide home = side(clubs, own.pickOf(Sides.home(fixture)), everyone);
        FixtureSide away = side(clubs, own.pickOf(Sides.away(fixture)), everyone);
        Pitches.Order pitch = Pitches.of(career, clubs, fixture);
        return pitch.onto(FixtureSetup.of(fixture, home, away, pitch.leaning(),
                FixtureSimulator.seedFor(career.seed(), fixture.id()))).withGround(clubs.venue(fixture));
    }

    private static FixtureSide side(Clubs clubs, OwnFixture.Pick pick, Map<Integer, LeaguePlayer> everyone) {
        List<LeaguePlayer> picked = pick.players().stream().map(everyone::get).toList();
        Preconditions.checkState(!picked.contains(null), "A player picked for club %s has gone", pick.clubId());
        return new FixtureSide(pick.clubId(), clubs.club(pick.clubId()).name(), picked, pick.keeper());
    }

    /**
     * @return the fixture ready to play, from its clubs' sides and conditions
     */
    public FixtureSetup setup(Fixture fixture, Map<Integer, PlayerCondition> conditions) {
        Picked home = pick(Sides.home(fixture), fixture, conditions);
        Picked away = pick(Sides.away(fixture), fixture, conditions);
        return setup(fixture, home, away, conditions);
    }

    public FixtureSetup setup(Fixture fixture, Picked home, Picked away, Map<Integer, PlayerCondition> conditions) {
        RandomGenerator form = Streams.of(career.seed(), Purpose.FORM, career.season(), fixture.week(),
                Math.toIntExact(fixture.id()));
        FixtureSide homeSide = side(Sides.home(fixture), home, form);
        FixtureSide awaySide = side(Sides.away(fixture), away, form);
        int day = SeasonDays.start(fixture);
        Map<Integer, Double> tiredness = new HashMap<>();
        Map<Integer, Double> confidence = new HashMap<>();
        for (LeaguePlayer player : java.util.stream.Stream.concat(homeSide.xi().stream(), awaySide.xi().stream())
                .toList()) {
            PlayerCondition condition = conditions.getOrDefault(player.id(), new PlayerCondition(0, 0, 0, 0, 0))
                    .restedTo(day);
            if (condition.load() > 0) {
                tiredness.put(player.id(), condition.load());
            }
            if (condition.confidence() != 0) {
                confidence.put(player.id(), condition.confidence());
            }
        }
        Pitches.Order pitch = Pitches.of(career, clubs, fixture);
        // Kept of the user's side's matches, and felt only in them, so the rest of the week plays as it did
        boolean users = career.userClub().isPresent() && fixture.involves(career.userClub().getAsInt());
        if (users) {
            // Only the user's opponents are any easier or harder; the rest of the week plays as it always does
            if (career.userClub().getAsInt() == Sides.home(fixture)) {
                awaySide = awaySide.withCaptaincy(career.difficulty());
            } else {
                homeSide = homeSide.withCaptaincy(career.difficulty());
            }
        }
        HeadToHead history = users ? career.extension(Matchups.EXTENSION).between(java.util.stream.Stream
                .concat(homeSide.xi().stream(), awaySide.xi().stream()).toList()) : HeadToHead.NONE;
        return pitch.onto(FixtureSetup.of(fixture, homeSide, awaySide, pitch.leaning(),
                        FixtureSimulator.seedFor(career.seed(), fixture.id())))
                .withTiredness(tiredness).withInjuries(Injuries.ON).withGround(clubs.venue(fixture))
                .withNerves(nerves(fixture, homeSide, awaySide)).withConfidence(confidence).withHistory(history);
    }

    /**
     * @return by player id, how much the fixture weighs on each player who feels it: nobody, unless the clubs are
     * rivals, and then most on those who have been at their club longest and are the sort to feel it
     */
    Map<Integer, Double> nerves(Fixture fixture, FixtureSide home, FixtureSide away) {
        int rivalry = clubs.rivalry(Sides.home(fixture), Sides.away(fixture));
        Map<Integer, Double> nerves = new HashMap<>();
        if (rivalry == 0) {
            return nerves;
        }
        for (FixtureSide side : List.of(home, away)) {
            for (LeaguePlayer player : side.xi()) {
                int seasons = Temperament.seasonsAt(
                        career.squads().records().getOrDefault(player.id(), CareerRecord.NONE), side.clubId());
                boolean homeGrown = career.squads().academy().homeGrown(player.id(), side.clubId());
                nerves.put(player.id(), Temperament.nerves(rivalry, Temperament.loyalty(seasons, homeGrown),
                        Temperament.susceptibility(player)));
            }
        }
        return nerves;
    }

    /**
     * The side's XI as a fixture's players, each carrying the form they have today.
     */
    private FixtureSide side(int clubId, Picked picked, RandomGenerator form) {
        Map<Integer, Candidate> byId = new HashMap<>();
        picked.roster().forEach(c -> byId.put(c.player().id(), c));
        List<LeaguePlayer> xi = new ArrayList<>();
        double lift = coaching.getOrDefault(clubId, Coaching.STANDARD).formLift();
        // Only the user's side has a dressing room, so everyone else plays as they would without one
        boolean users = career.userClub().isPresent() && career.userClub().getAsInt() == clubId;
        DressingRoom room = career.squads().dressingRoom();
        List<Integer> squad = users ? picked.roster().stream().map(c -> c.player().id()).toList() : List.of();
        for (int id : picked.selection().xi()) {
            Candidate candidate = byId.get(id);
            LeaguePlayer player = candidate.player();
            int today = career.sport().conditioning().matchForm(candidate.condition(), form,
                    users ? lift + room.formLift(id, squad) : lift);
            xi.add(new LeaguePlayer(player.id(), new Cricketer(Cricketer.player(player).withForm(today)), player.age(), player.nationality(),
                    player.overseas(), player.potential(), player.category(), player.acclaim()));
        }
        // The reserves draw no form of their own, as that would change every later draw of the fixture's form
        List<LeaguePlayer> reserves = picked.selection().squad().stream()
                .filter(id -> !picked.selection().xi().contains(id))
                .map(byId::get).filter(Objects::nonNull).map(Candidate::player).toList();
        return new FixtureSide(clubId, clubs.club(clubId).name(), xi, picked.selection().keeperId(), reserves,
                picked.selection().captainId());
    }
}
