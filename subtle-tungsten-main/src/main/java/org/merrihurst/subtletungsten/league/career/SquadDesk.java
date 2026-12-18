package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.cricket.CricketConditioning;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.cricket.Role;
import org.merrihurst.subtletungsten.league.cricket.SquadSelector;
import org.merrihurst.subtletungsten.league.market.MarketBook;
import org.merrihurst.subtletungsten.league.market.PlayerValuation;
import org.merrihurst.subtletungsten.league.squad.Candidate;
import org.merrihurst.subtletungsten.league.squad.CareerRecord;
import org.merrihurst.subtletungsten.league.squad.DressingRoom;
import org.merrihurst.subtletungsten.league.squad.InjuryRisk;
import org.merrihurst.subtletungsten.league.squad.PlayerCondition;
import org.merrihurst.subtletungsten.league.squad.SeasonDays;
import org.merrihurst.subtletungsten.league.squad.Selection;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.players.Squad;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The user's squad: who is in it and how they are, and picking the side for a fixture. Like the engine it holds no
 * career: each call is given one and returns the next.
 */
@Component
public final class SquadDesk {

    private static final int XI = 11;

    /**
     * Carried tiredness, in overs of a fast bowler's effort, at which a player is feeling it and at which they should
     * be rested, which selection also uses.
     */
    private static final double TIRED = 8;
    private static final double VERY_TIRED = 20;
    /** The confidence, either way, at which a player is called confident or out of touch rather than steady. */
    private static final double CONFIDENT = 1.0 / 3;

    private final ClubRepository repository;

    public SquadDesk(ClubRepository repository) {
        this.repository = repository;
    }

    /**
     * One player of the user's squad.
     *
     * @param borrowed  whether they're on loan to the club
     * @param expiring  whether their contract ends with this season
     * @param available whether they can play the next fixture: part-timers have jobs, so it's only known once the
     *                  fixture's draw is. Full-timers always can
     * @param weeksOut  how many weeks they're out injured as of the next fixture, or 0
     * @param confidence how sure of themselves their form has made them, in words (see {@link #confidence(double)})
     */
    public record Row(LeaguePlayer player, Contract contract, Role role, int ability, boolean borrowed, boolean expiring,
                      int form, String tiredness, InjuryRisk risk, boolean available, int weeksOut,
                      String confidence) {

        public boolean fit() {
            return weeksOut == 0;
        }

        public boolean pickable() {
            return fit() && available;
        }
    }

    /**
     * The squad and the club's position on its contracts.
     *
     * @param lentOut      the club's players who are on loan elsewhere
     * @param next         the next fixture the club plays, if it has one
     * @param fullTime     how many full-time contracts the club holds
     * @param wageBill     what the club pays in wages a year, with loans' shares
     * @param wageBudget   what the board lets it pay
     */
    public record SquadView(int clubId, List<Row> rows, List<Row> lentOut, Optional<Fixture> next, long fullTime,
                            long wageBill, long wageBudget) {
    }

    /**
     * @return the club's next fixture: the first of this week or later that hasn't been played
     */
    public Optional<Fixture> nextFixture(Career career) {
        OptionalInt club = career.userClub();
        if (club.isEmpty()) {
            return Optional.empty();
        }
        int from = Math.max(1, career.week());
        return career.competition().fixtures().stream()
                .filter(f -> f.week() >= from && f.involves(club.getAsInt()))
                .min(Comparator.comparingInt(Fixture::week).thenComparingInt(SeasonDays::start)
                        .thenComparingLong(Fixture::id));
    }

    /**
     * @throws IllegalStateException if the user has no club
     */
    public SquadView squad(Career career) {
        int clubId = career.userClub().orElseThrow(() -> new IllegalStateException("You have no club"));
        MarketBook book = MarketBook.open(Treasury.sync(career), career.week());
        Optional<Fixture> next = nextFixture(career);
        int day = next.map(SeasonDays::start).orElse(Math.max(0, career.week() - 1) * 7);
        Map<Integer, Boolean> free = next.map(f -> availability(career, book, clubId, f)).orElse(Map.of());
        List<Row> rows = book.roster(clubId).stream().map(p -> row(career, book, p, clubId, day, free)).toList();
        // From the contracts, as the club's own players (MarketBook.ownPlayers) leave out those it has lent
        List<Row> lentOut = book.state().contracts().stream().filter(c -> c.clubId() == clubId)
                .map(c -> book.player(c.playerId())).filter(p -> book.loanOf(p.id()).isPresent())
                .map(p -> row(career, book, p, clubId, day, free)).toList();
        long fullTime = book.state().contracts().stream().filter(c -> c.clubId() == clubId && c.fullTime()).count();
        return new SquadView(clubId, rows, lentOut, next, fullTime, book.wageBill(clubId),
                book.club(clubId).wageBudget());
    }

    private Row row(Career career, MarketBook book, LeaguePlayer player, int clubId, int day,
                    Map<Integer, Boolean> free) {
        Contract contract = book.contract(player.id()).orElseThrow();
        PlayerCondition condition = career.squads().conditions().getOrDefault(player.id(),
                new PlayerCondition(0, 0, 0, 0, 0)).restedTo(day);
        boolean borrowed = contract.clubId() != clubId;
        return new Row(player, contract, Role.of(Cricketer.player(player)), PlayerValuation.ability(player), borrowed,
                !borrowed && contract.expirySeason() <= career.season(), (int) Math.round(condition.form()),
                tiredness(condition.load()), CricketConditioning.INSTANCE.risk(player, condition.load()),
                contract.fullTime() || free.getOrDefault(player.id(), true), condition.weeksOut(day),
                confidence(condition.confidence()));
    }

    /**
     * @param confidence how sure of themselves a player is from the matches before (see
     *                   {@link PlayerCondition#confidence()})
     * @return it in words: a third of the way either way, a run of form a player would notice, is enough to change it
     */
    public static String confidence(double confidence) {
        return confidence >= CONFIDENT ? "Confident" : confidence <= -CONFIDENT ? "Out of touch" : "Steady";
    }

    public static String tiredness(double load) {
        return load < TIRED ? "Fresh" : load < VERY_TIRED ? "Tired" : "Exhausted";
    }

    private Map<Integer, Boolean> availability(Career career, MarketBook book, int clubId, Fixture fixture) {
        int opponent = fixture.homeClubId() == clubId ? fixture.awayClubId() : fixture.homeClubId();
        Matchmaking matchmaking = new Matchmaking(career, new Clubs(repository, career), book, _ -> null);
        return matchmaking.candidates(clubId, opponent, fixture, career.squads().conditions()).stream()
                .collect(Collectors.toMap(c -> c.player().id(), Candidate::available));
    }

    /**
     * @return the player's career figures, which are empty if they haven't played
     */
    public CareerRecord record(Career career, int playerId) {
        return career.squads().records().getOrDefault(playerId, CareerRecord.NONE);
    }

    // Picking

    /**
     * @return the side the computer would pick for the user's fixture
     */
    public Selection suggest(Career career, Fixture fixture) {
        return SquadSelector.select(candidates(career, fixture), fixture);
    }

    /**
     * @return everyone the club can pick from for the fixture, with who's free as the match will find them
     */
    public List<Candidate> candidates(Career career, Fixture fixture) {
        int clubId = career.userClub().orElseThrow(() -> new IllegalStateException("You have no club"));
        MarketBook book = MarketBook.open(Treasury.sync(career), career.week());
        int opponent = fixture.homeClubId() == clubId ? fixture.awayClubId() : fixture.homeClubId();
        Matchmaking matchmaking = new Matchmaking(career, new Clubs(repository, career), book, _ -> null);
        return matchmaking.candidates(clubId, opponent, fixture, career.squads().conditions());
    }

    /**
     * @return the side the user has picked for the fixture, if they have and it still stands
     */
    public Optional<Selection> picked(Career career, Fixture fixture) {
        return chosen(career, fixture, candidates(career, fixture));
    }

    /**
     * The user's pick for a fixture, if there is one and it can still be played: everyone in it is on the roster, fit and
     * free that day, and the overseas limit holds. A change since it was picked (a signing, an injury) can spoil it, in
     * which case the computer picks, rather than the match failing.
     */
    static Optional<Selection> chosen(Career career, Fixture fixture, List<Candidate> roster) {
        Selection selection = career.squads().desk().picks().get(fixture.id());
        if (selection == null) {
            return Optional.empty();
        }
        return problem(selection, roster, fixture).isEmpty() ? Optional.of(selection) : Optional.empty();
    }

    /**
     * @return why a side the user did pick for the fixture can no longer be played, if that's so
     */
    public Optional<String> lapsed(Career career, Fixture fixture, List<Candidate> roster) {
        return Optional.ofNullable(career.squads().desk().picks().get(fixture.id()))
                .flatMap(selection -> problem(selection, roster, fixture));
    }

    private static Optional<String> problem(Selection selection, List<Candidate> roster, Fixture fixture) {
        int day = SeasonDays.start(fixture);
        Map<Integer, Candidate> byId = roster.stream().collect(Collectors.toMap(c -> c.player().id(), c -> c));
        if (selection.xi().size() != XI || new HashSet<>(selection.xi()).size() != XI) {
            return Optional.of("An XI is eleven different players");
        }
        for (int id : selection.xi()) {
            Candidate candidate = byId.get(id);
            if (candidate == null) {
                return Optional.of("A player picked has left the club");
            }
            String name = candidate.player().name();
            if (!candidate.condition().restedTo(day).fitOn(day)) {
                return Optional.of(name + " is injured");
            }
            if (!candidate.available()) {
                return Optional.of(name + " can't get the time off work");
            }
        }
        if (selection.xi().stream().filter(id -> byId.get(id).player().overseas()).count()
                > SquadSelector.MAX_OVERSEAS) {
            return Optional.of("An XI has at most " + SquadSelector.MAX_OVERSEAS + " overseas players");
        }
        if (!Cricketer.player(byId.get(selection.keeperId()).player()).wicketkeeper()) {
            return Optional.of(byId.get(selection.keeperId()).player().name() + " isn't a wicketkeeper");
        }
        return selection.squad().stream().allMatch(byId::containsKey) ? Optional.empty()
                : Optional.of("A player in the squad has left the club");
    }

    /**
     * Picks the user's side for a fixture.
     *
     * @param batting  the XI's player ids in batting order
     * @param reserves those in the squad but not the XI; short of a squad's minimum, the computer adds to them
     * @throws IllegalArgumentException if the side isn't a legal one, with why
     */
    public Career pick(Career career, long fixtureId, List<Integer> batting, Set<Integer> reserves, int keeper) {
        return pick(career, fixtureId, batting, reserves, keeper, null);
    }

    /**
     * As {@link #pick(Career, long, List, Set, int)}, with a captain.
     *
     * @param captain the id of who captains, or {@code null} to leave it to the selectors, who choose whoever of the
     *                XI would best captain it
     */
    public Career pick(Career career, long fixtureId, List<Integer> batting, Set<Integer> reserves, int keeper,
                       Integer captain) {
        Fixture fixture = upcoming(career, fixtureId);
        List<Candidate> roster = candidates(career, fixture);
        Set<Integer> reserve = new HashSet<>(reserves);
        reserve.removeAll(batting);
        Selection computer = SquadSelector.select(roster, fixture);
        List<Integer> squad = new ArrayList<>(batting);
        squad.addAll(roster.stream().map(c -> c.player().id()).filter(reserve::contains).toList());
        // The squad needs a minimum, which the computer's order of those ready to play makes up
        for (int id : computer.squad()) {
            if (squad.size() >= Squad.MIN_PLAYERS) {
                break;
            }
            if (!squad.contains(id)) {
                squad.add(id);
            }
        }
        if (captain != null && !batting.contains(captain)) {
            throw new IllegalArgumentException("The captain must be in the XI");
        }
        // A club captain captains whenever they play, so naming another over them would be ignored: say so instead
        Integer clubCaptain = career.squads().desk().clubCaptain();
        if (captain != null && clubCaptain != null && batting.contains(clubCaptain) && !captain.equals(clubCaptain)) {
            String name = roster.stream().filter(c -> c.player().id() == clubCaptain.intValue()).findFirst()
                    .map(c -> c.player().name()).orElse("The club captain");
            throw new IllegalArgumentException(name + " is club captain, and captains whenever they play");
        }
        Selection selection;
        try {
            selection = new Selection(squad.stream().limit(Squad.MAX_PLAYERS).toList(), batting, keeper, captain);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("The wicketkeeper must be in the XI");
        }
        problem(selection, roster, fixture).ifPresent(why -> {
            throw new IllegalArgumentException(why);
        });
        return career.withSquads(career.squads().withDesk(career.squads().desk().withPick(fixtureId, selection)));
    }

    /**
     * Appoints a club captain, who captains every fixture they play in until the user says otherwise, or ends the
     * appointment. Whoever led before minds losing it (see {@link DressingRoom#appointed}).
     *
     * @param playerId the new club captain, or {@code null} to go back to choosing a captain fixture by fixture
     * @throws IllegalArgumentException if they aren't one of the club's own players at the club, who are the only
     *                                  ones it can make captain
     */
    public Career appoint(Career career, Integer playerId) {
        // The appointment as it stands changes nothing: in particular, ending one when there's none takes nothing from
        // whoever was last named for a fixture, and the club captain is kept while they're out on loan
        if (Objects.equals(playerId, career.squads().desk().clubCaptain())) {
            return career;
        }
        SquadView view = squad(career);
        // Appointed from those at the club now, as the squad page offers them: one out on loan can't lead it
        if (playerId != null && view.rows().stream().noneMatch(r -> !r.borrowed() && r.player().id() == playerId.intValue())) {
            throw new IllegalArgumentException("Only one of the club's own players, not out on loan, can be club"
                    + " captain");
        }
        List<Integer> own = ownPlayers(view).stream().map(LeaguePlayer::id).toList();
        return career.withSquads(career.squads()
                .withDesk(career.squads().desk().withClubCaptain(playerId))
                .withDressingRoom(career.squads().dressingRoom().appointed(playerId, own)));
    }

    /**
     * @return the club captain, if the user has appointed one who is still one of the club's players
     */
    public Optional<LeaguePlayer> clubCaptain(Career career) {
        return career.squads().desk().clubCaptain() == null ? Optional.empty() : clubCaptain(career, squad(career));
    }

    /**
     * As {@link #clubCaptain(Career)}, from the squad as {@link #squad} has already found it.
     */
    public Optional<LeaguePlayer> clubCaptain(Career career, SquadView view) {
        Integer id = career.squads().desk().clubCaptain();
        return id == null ? Optional.empty()
                : ownPlayers(view).stream().filter(p -> p.id() == id.intValue()).findFirst();
    }

    /**
     * @return the club's own players, those it has lent out included, as they're still its players, and those it has
     * borrowed left out, as they're another club's
     */
    private static List<LeaguePlayer> ownPlayers(SquadView view) {
        return Stream.concat(view.rows().stream(), view.lentOut().stream()).filter(r -> !r.borrowed())
                .map(Row::player).toList();
    }

    /**
     * Puts the computer's side in for the user's fixture, for them to change.
     */
    public Career useSuggestion(Career career, long fixtureId) {
        Fixture fixture = upcoming(career, fixtureId);
        return career.withSquads(career.squads().withDesk(
                career.squads().desk().withPick(fixtureId, suggest(career, fixture))));
    }

    /**
     * Takes back the user's pick, leaving the computer to pick.
     */
    public Career clearPick(Career career, long fixtureId) {
        upcoming(career, fixtureId);
        return career.withSquads(career.squads().withDesk(career.squads().desk().withoutPick(fixtureId)));
    }

    /**
     * @return the user's fixture, which must be the next they have to play or a later one
     */
    public Fixture upcoming(Career career, long fixtureId) {
        OptionalInt club = career.userClub();
        return career.competition().fixtures().stream()
                .filter(f -> f.id() == fixtureId && club.isPresent() && f.involves(club.getAsInt())
                        && f.week() >= Math.max(1, career.week()))
                .findFirst().orElseThrow(() -> new IllegalArgumentException(
                        "Fixture " + fixtureId + " isn't one of your club's still to play"));
    }
}
