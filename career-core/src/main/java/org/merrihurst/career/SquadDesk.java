package org.merrihurst.career;

import org.merrihurst.career.market.MarketBook;
import org.merrihurst.career.market.PlayerValuation;
import org.merrihurst.career.model.Contract;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.sport.Sport;
import org.merrihurst.career.sport.StatBook;
import org.merrihurst.career.squad.Candidate;
import org.merrihurst.career.squad.CareerRecord;
import org.merrihurst.career.squad.DressingRoom;
import org.merrihurst.career.squad.InjuryRisk;
import org.merrihurst.career.squad.LineUp;
import org.merrihurst.career.squad.PlayerCondition;
import org.merrihurst.career.squad.Selection;
import org.merrihurst.career.world.ClubDirectory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.IntPredicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The user's squad: who is in it and how they are, and picking the side for a fixture. Like the engine it holds no
 * career: each call is given one and returns the next.
 */
public final class SquadDesk {

    /**
     * Carried tiredness, in the sport's measure of it (cricket's is overs of a fast bowler's effort), at which a player
     * is feeling it and at which they should be rested, which selection also uses.
     */
    private static final double TIRED = 8;
    private static final double VERY_TIRED = 20;
    /** The confidence, either way, at which a player is called confident or out of touch rather than steady. */
    private static final double CONFIDENT = 1.0 / 3;

    private final ClubDirectory repository;

    public SquadDesk(ClubDirectory repository) {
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
    public record Row(LeaguePlayer player, Contract contract, StatBook.Part role, int ability, boolean borrowed,
                      boolean expiring, int form, String tiredness, InjuryRisk risk, boolean available, int weeksOut,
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
                .min(Comparator.comparingInt(Fixture::week).thenComparingInt(career.sport().structure()::startDay)
                        .thenComparingLong(Fixture::id));
    }

    /**
     * @throws IllegalStateException if the user has no club
     */
    public SquadView squad(Career career) {
        int clubId = career.userClub().orElseThrow(() -> new IllegalStateException("You have no club"));
        MarketBook book = MarketBook.open(Treasury.sync(career), career.sport().squads(), career.week());
        Optional<Fixture> next = nextFixture(career);
        int day = next.map(career.sport().structure()::startDay).orElse(Math.max(0, career.week() - 1) * 7);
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
        return new Row(player, contract, career.sport().statBook().part(player), PlayerValuation.ability(player), borrowed,
                !borrowed && contract.expirySeason() <= career.season(), (int) Math.round(condition.form()),
                tiredness(condition.load()), career.sport().conditioning().risk(player, condition.load()),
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

    /** What a player who should be rested is called. */
    public static final String EXHAUSTED = "Exhausted";

    public static String tiredness(double load) {
        return load < TIRED ? "Fresh" : load < VERY_TIRED ? "Tired" : EXHAUSTED;
    }

    private Map<Integer, Boolean> availability(Career career, MarketBook book, int clubId, Fixture fixture) {
        return career.sport().lineUp().candidates(career, new Clubs(repository, career), book, clubId, fixture).stream()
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
        return career.sport().lineUp().forSeason(career).select(candidates(career, fixture), fixture);
    }

    /**
     * @return everyone the club can pick from for the fixture, with who's free as the match will find them
     */
    public List<Candidate> candidates(Career career, Fixture fixture) {
        int clubId = career.userClub().orElseThrow(() -> new IllegalStateException("You have no club"));
        MarketBook book = MarketBook.open(Treasury.sync(career), career.sport().squads(), career.week());
        return career.sport().lineUp().candidates(career, new Clubs(repository, career), book, clubId, fixture);
    }

    /**
     * A team sheet as it opens for one of the user's fixtures: the side they saved for it, or else the one they like to
     * start from, which they confirm or change before the fixture is played.
     *
     * @param side          the side it opens with
     * @param saved         whether it's the side the user saved for the fixture, rather than a default
     * @param from          which default the user likes to start from
     * @param lastSideKnown whether the user has picked a side in the fixture's format before, to start from
     * @param changes       who of the last side can't play this time and who comes in, in words, when the sheet starts
     *                      from it
     * @param note          why the last side couldn't be started from, so that it's the selectors' side instead, or
     *                      {@code null}
     */
    public record TeamSheet(Selection side, boolean saved, Desk.Start from, boolean lastSideKnown,
                            List<String> changes, String note) {
        public TeamSheet {
            changes = List.copyOf(changes);
        }
    }

    /**
     * @return the team sheet for the user's fixture as it opens
     */
    public TeamSheet sheet(Career career, Fixture fixture) {
        return sheet(career, fixture, candidates(career, fixture));
    }

    /**
     * As {@link #sheet(Career, Fixture)}, from the candidates as {@link #candidates} has already found them.
     */
    public TeamSheet sheet(Career career, Fixture fixture, List<Candidate> roster) {
        Desk desk = career.squads().desk();
        Selection last = desk.lastSides().get(fixture.format().name());
        Optional<Selection> saved = chosen(career, fixture, roster);
        if (saved.isPresent()) {
            return new TeamSheet(saved.get(), true, desk.startFrom(), last != null, List.of(), null);
        }
        Selection computer = selectorsSide(career, fixture, roster);
        if (desk.startFrom() != Desk.Start.LAST_SIDE || last == null) {
            return new TeamSheet(computer, false, desk.startFrom(), last != null, List.of(), null);
        }
        List<String> changes = new ArrayList<>();
        Optional<Selection> adapted = fromLast(last, computer, roster, fixture, career.sport(), changes);
        Optional<String> refused = adapted.isEmpty() ? Optional.of("too many of your last side can't play")
                : problem(standingIn(adapted.get(), computer), roster, fixture, career);
        if (refused.isPresent()) {
            return new TeamSheet(computer, false, desk.startFrom(), true, List.of(),
                    "Your last side in this format can't play (" + refused.get() + "), so this is the selectors'.");
        }
        return new TeamSheet(adapted.get(), false, desk.startFrom(), true, changes, null);
    }

    /**
     * The side last picked in the fixture's format, with each who can't play now (injured, unable to get away, or
     * gone) replaced in their place by the best the selectors would pick of those who can, and the specialist by the
     * selectors' specialist. It's only a starting point, which the user may change, so it isn't otherwise checked.
     *
     * @param changes what is changed, in words, added to
     * @return the side, or empty if there aren't enough to make the side up
     */
    private static Optional<Selection> fromLast(Selection last, Selection computer, List<Candidate> roster,
                                                Fixture fixture, Sport sport, List<String> changes) {
        int day = sport.structure().startDay(fixture);
        Map<Integer, Candidate> byId = roster.stream().collect(Collectors.toMap(c -> c.player().id(), c -> c));
        IntPredicate ready = id -> {
            Candidate candidate = byId.get(id);
            return candidate != null && (ready(candidate, day) || computer.xi().contains(id));
        };
        // Those who may come in, best first as the selectors have them: their side, then the rest of their squad
        List<Integer> bench = Stream.concat(computer.xi().stream(), computer.squad().stream()).distinct()
                .filter(ready::test).toList();
        List<Integer> xi = new ArrayList<>(last.xi());
        Integer specialist = last.specialistId();
        for (int i = 0; i < xi.size(); i++) {
            int out = xi.get(i);
            if (ready.test(out)) {
                continue;
            }
            Integer in = next(bench, xi);
            if (Integer.valueOf(out).equals(specialist)) {
                // The selectors' specialist takes over: in the place left, or where they already are in the side. If
                // they can't play either the side has none, and the user chooses who stands in
                Integer theirs = computer.specialistId();
                boolean canTakeOver = theirs != null && ready.test(theirs);
                specialist = canTakeOver ? theirs : null;
                if (canTakeOver && !xi.contains(theirs)) {
                    in = theirs;
                }
            }
            if (in == null) {
                return Optional.empty();
            }
            xi.set(i, in);
            changes.add(absence(byId.get(out), day) + ": " + byId.get(in).player().name() + " comes in");
        }
        Integer captain = last.captainId() != null && xi.contains(last.captainId()) ? last.captainId() : null;
        // The last side's reserves who can still travel, made up to the squad's minimum from the selectors' squad
        long kept = last.squad().stream().filter(id -> !last.xi().contains(id) && !xi.contains(id) && ready.test(id))
                .count();
        int size = (int) Math.max(sport.lineUp().squadMinimum(), xi.size() + kept);
        List<Integer> squad = new ArrayList<>(xi);
        Stream.concat(last.squad().stream(), computer.squad().stream()).distinct()
                .filter(id -> !squad.contains(id) && ready.test(id))
                .limit(Math.max(0, size - xi.size()))
                .forEach(squad::add);
        return Optional.of(new Selection(squad.stream().limit(sport.lineUp().squadMaximum()).toList(), xi,
                specialist, captain));
    }

    /**
     * The selectors' side as the user is shown it. The selectors send for a specialist who's hurt or can't get the time
     * off sooner than do without, but the user has to manage with those who are ready: so when the specialist is the
     * only one of the side who isn't, the next best of the others takes their place, and nobody is named to stand in, as
     * that's for the user to choose. Only a club with too few ready to make a side at all has anyone else called on.
     *
     * @param roster the fixture's candidates, as {@link #candidates} finds them
     * @return the side, whose specialist is {@code null} if the user must choose somebody to stand in
     */
    public static Selection selectorsSide(Career career, Fixture fixture, List<Candidate> roster) {
        int day = career.sport().structure().startDay(fixture);
        LineUp lineUp = career.sport().lineUp().forSeason(career);
        Selection side = lineUp.select(roster, fixture);
        Map<Integer, Candidate> ready = roster.stream().filter(c -> ready(c, day))
                .collect(Collectors.toMap(c -> c.player().id(), c -> c));
        List<Integer> missing = side.xi().stream().filter(id -> !ready.containsKey(id)).toList();
        if (side.specialistId() == null || !missing.equals(List.of(side.specialistId()))) {
            return side;
        }
        // The rest of their squad, best first, and then anybody it had no room for
        List<Integer> bench = Stream.concat(side.squad().stream(), roster.stream().map(c -> c.player().id())).distinct()
                .filter(id -> ready.containsKey(id) && !side.xi().contains(id)).toList();
        for (int in : bench) {
            List<Integer> xi = side.xi().stream().map(id -> id.equals(side.specialistId()) ? in : id).toList();
            if (lineUp.refusal(new Selection(xi, xi, in), ready).isEmpty()) {
                List<Integer> squad = Stream.concat(xi.stream(), side.squad().stream()
                        .filter(id -> !xi.contains(id) && !id.equals(side.specialistId()))).toList();
                return new Selection(squad, xi, null);
            }
        }
        return side;
    }

    /**
     * Those a club can't make a side without though they're hurt or can't get the time off, as it has too few who are
     * ready. The user may pick them too, or they'd be left with no side they could play.
     *
     * @param side the selectors' side, as {@link #selectorsSide} has it
     * @return their ids, which are none for a club that can make a side of those ready to play
     */
    public static Set<Integer> calledOn(Career career, Fixture fixture, List<Candidate> roster, Selection side) {
        int day = career.sport().structure().startDay(fixture);
        return roster.stream().filter(c -> !ready(c, day) && side.xi().contains(c.player().id()))
                .map(c -> c.player().id()).collect(Collectors.toSet());
    }

    /**
     * @return a last side as it's judged when the user has still to choose who stands in for the specialist: with
     * somebody in the place, as whoever they choose will do. Otherwise the side itself
     */
    private static Selection standingIn(Selection last, Selection computer) {
        return last.specialistId() == null && computer.specialistId() == null
                ? new Selection(last.squad(), last.xi(), last.xi().getFirst(), last.captainId()) : last;
    }

    private static boolean ready(Candidate candidate, int day) {
        return candidate.available() && candidate.condition().restedTo(day).fitOn(day);
    }

    private static Integer next(List<Integer> bench, List<Integer> xi) {
        return bench.stream().filter(id -> !xi.contains(id)).findFirst().orElse(null);
    }

    /**
     * @return why one of the last side can't play, in words, such as "A Smith is injured"
     */
    private static String absence(Candidate candidate, int day) {
        if (candidate == null) {
            return "A player has left the club";
        }
        String name = candidate.player().name();
        return !candidate.condition().restedTo(day).fitOn(day) ? name + " is injured"
                : name + " can't get the time off work";
    }

    /**
     * Sets which side the user likes a team sheet to start from, and starts the fixture's sheet from it again,
     * putting aside any side saved for it.
     */
    public Career startFrom(Career career, long fixtureId, Desk.Start start) {
        upcoming(career, fixtureId);
        return career.withSquads(career.squads().withDesk(
                career.squads().desk().withStartFrom(start).withoutPick(fixtureId)));
    }

    /**
     * @return the side the user has picked for the fixture, if they have and it still stands
     */
    public Optional<Selection> picked(Career career, Fixture fixture) {
        return chosen(career, fixture, candidates(career, fixture));
    }

    /**
     * The user's pick for a fixture, if there is one and it can still be played: everyone in it is on the roster, fit and
     * free that day or {@linkplain #calledOn called on} all the same, and the sport would field it (cricket's overseas limit, say). A change since it was picked (a
     * signing, an injury) can spoil it, in which case the computer picks, rather than the match failing.
     */
    public static Optional<Selection> chosen(Career career, Fixture fixture, List<Candidate> roster) {
        Selection selection = career.squads().desk().picks().get(fixture.id());
        if (selection == null) {
            return Optional.empty();
        }
        return problem(selection, roster, fixture, career).isEmpty() ? Optional.of(selection)
                : Optional.empty();
    }

    /**
     * @return why a side the user did pick for the fixture can no longer be played, if that's so
     */
    public Optional<String> lapsed(Career career, Fixture fixture, List<Candidate> roster) {
        return Optional.ofNullable(career.squads().desk().picks().get(fixture.id()))
                .flatMap(selection -> problem(selection, roster, fixture, career));
    }

    private static Optional<String> problem(Selection selection, List<Candidate> roster, Fixture fixture,
                                            Career career) {
        Sport sport = career.sport();
        LineUp lineUp = sport.lineUp().forSeason(career);
        int day = sport.structure().startDay(fixture);
        Map<Integer, Candidate> byId = roster.stream().collect(Collectors.toMap(c -> c.player().id(), c -> c));
        if (selection.xi().size() != lineUp.size() || new HashSet<>(selection.xi()).size() != lineUp.size()) {
            return Optional.of(lineUp.wrongSize());
        }
        // Only worked out for a side with somebody who isn't ready, as most have nobody
        Set<Integer> calledOn = selection.xi().stream().map(byId::get).allMatch(c -> c == null || ready(c, day))
                ? Set.of() : calledOn(career, fixture, roster, selectorsSide(career, fixture, roster));
        for (int id : selection.xi()) {
            Candidate candidate = byId.get(id);
            if (candidate == null) {
                return Optional.of("A player picked has left the club");
            }
            if (calledOn.contains(id)) {
                continue;
            }
            String name = candidate.player().name();
            if (!candidate.condition().restedTo(day).fitOn(day)) {
                return Optional.of(name + " is injured");
            }
            if (!candidate.available()) {
                return Optional.of(name + " can't get the time off work");
            }
        }
        Map<Integer, Candidate> playable = byId.values().stream()
                .filter(c -> ready(c, day) || calledOn.contains(c.player().id()))
                .collect(Collectors.toMap(c -> c.player().id(), c -> c));
        Optional<String> refused = lineUp.refusal(selection, playable);
        if (refused.isPresent()) {
            return refused;
        }
        return selection.squad().stream().allMatch(byId::containsKey) ? Optional.empty()
                : Optional.of("A player in the squad has left the club");
    }

    /**
     * Picks the user's side for a fixture.
     *
     * @param xi       the XI's player ids, in the order the sport plays them, as cricket's batting order
     * @param reserves those in the squad but not the XI; short of a squad's minimum, the computer adds to them
     * @throws IllegalArgumentException if the side isn't a legal one, with why
     */
    public Career pick(Career career, long fixtureId, List<Integer> xi, Set<Integer> reserves, int keeper) {
        return pick(career, fixtureId, xi, reserves, keeper, null);
    }

    /**
     * As {@link #pick(Career, long, List, Set, int)}, with a captain.
     *
     * @param captain the id of who captains, or {@code null} to leave it to the selectors, who choose whoever of the
     *                XI would best captain it
     */
    public Career pick(Career career, long fixtureId, List<Integer> xi, Set<Integer> reserves, int keeper,
                       Integer captain) {
        Fixture fixture = upcoming(career, fixtureId);
        List<Candidate> roster = candidates(career, fixture);
        Set<Integer> reserve = new HashSet<>(reserves);
        reserve.removeAll(xi);
        LineUp lineUp = career.sport().lineUp().forSeason(career);
        Selection computer = lineUp.select(roster, fixture);
        List<Integer> squad = new ArrayList<>(xi);
        squad.addAll(roster.stream().map(c -> c.player().id()).filter(reserve::contains).toList());
        // The squad needs a minimum, which the computer's order of those ready to play makes up
        int fewest = lineUp.squadMinimum();
        for (int id : computer.squad()) {
            if (squad.size() >= fewest) {
                break;
            }
            if (!squad.contains(id)) {
                squad.add(id);
            }
        }
        if (captain != null && !xi.contains(captain)) {
            throw new IllegalArgumentException("The captain must be in the side");
        }
        // A club captain captains whenever they play, so naming another over them would be ignored: say so instead
        Integer clubCaptain = career.squads().desk().clubCaptain();
        if (captain != null && clubCaptain != null && xi.contains(clubCaptain) && !captain.equals(clubCaptain)) {
            String name = roster.stream().filter(c -> c.player().id() == clubCaptain.intValue()).findFirst()
                    .map(c -> c.player().name()).orElse("The club captain");
            throw new IllegalArgumentException(name + " is club captain, and captains whenever they play");
        }
        // Every match goes through the team sheet, which shows the selectors' captain chosen until the user chooses
        // another. Confirming it leaves the captaincy to the selectors, as it was, so that it takes nothing from
        // anyone the dressing room counts as captain (see DressingRoom#afterFixture)
        Map<Integer, Candidate> byId = roster.stream().collect(Collectors.toMap(c -> c.player().id(), c -> c));
        Integer named = captain != null && xi.stream().allMatch(byId::containsKey)
                && captain.equals(lineUp.selectorsCaptain(new Selection(xi, xi, null), byId)) ? null : captain;
        Selection selection;
        try {
            List<Integer> chosen = squad.stream().limit(lineUp.squadMaximum()).toList();
            // A side without its specialist is refused below in the sport's own words
            selection = new Selection(chosen, xi, xi.contains(keeper) ? keeper : null, named);
        } catch (IllegalArgumentException e) {
            // The captain isn't in the XI, which the selection says
            throw new IllegalArgumentException(e.getMessage(), e);
        }
        problem(selection, roster, fixture, career).ifPresent(why -> {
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
