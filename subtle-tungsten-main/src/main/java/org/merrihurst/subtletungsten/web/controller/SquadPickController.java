package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.career.Career;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.Decision;
import org.merrihurst.career.Desk;
import org.merrihurst.career.SquadDesk;
import org.merrihurst.career.WomensSeason;
import org.merrihurst.career.competition.Rivalries;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.sport.StatBook;
import org.merrihurst.career.squad.Candidate;
import org.merrihurst.career.squad.CareerRecord;
import org.merrihurst.career.squad.InjuryRisk;
import org.merrihurst.career.squad.PlayerCondition;
import org.merrihurst.career.squad.Selection;
import org.merrihurst.career.squad.Temperament;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.subtletungsten.engine.TimeOfYear;
import org.merrihurst.subtletungsten.league.cricket.CricketConditioning;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.CricketLine;
import org.merrihurst.subtletungsten.league.cricket.CricketLineUp;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.cricket.ConcededMatch;
import org.merrihurst.subtletungsten.league.cricket.CricketStatBook;
import org.merrihurst.subtletungsten.league.cricket.OwnMatches;
import org.merrihurst.subtletungsten.league.cricket.WeeklyConcededMatches;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.league.cricket.Role;
import org.merrihurst.subtletungsten.league.cricket.SeasonDays;
import org.merrihurst.subtletungsten.league.cricket.SquadSelector;
import org.merrihurst.subtletungsten.league.cricket.rules.SeasonRules;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BattingPreference;
import org.merrihurst.subtletungsten.model.players.BattingRole;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.merrihurst.subtletungsten.service.CareerService;
import org.merrihurst.subtletungsten.service.ClubService;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * The team sheet for one of the user's fixtures: the XI in batting order, the wicketkeeper, the captain and the
 * reserves, from those who are fit and free to play. Every match is played, or simulated, with a side the user has
 * confirmed here. The sheet starts from the selectors' side or from the user's last side in the fixture's format, as
 * the user prefers, and shows the ratings and figures that matter in that format.
 */
@Controller
public class SquadPickController {

    private static final int XI = Team.FULL;
    private static final String SLOT = "slot_";
    private static final String RESERVE = "R";

    private final ClientSession clientSession;
    private final CareerService careers;
    private final ClubService club;
    private final SquadDesk squad;
    private final ClubRepository clubs;
    private final OwnMatches own;

    public SquadPickController(ClientSession clientSession, CareerService careers, ClubService club, SquadDesk squad,
                               ClubRepository clubs, OwnMatches own) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.club = club;
        this.squad = squad;
        this.clubs = clubs;
        this.own = own;
    }

    /**
     * A place in the batting order to choose.
     */
    public record Slot(String value, String label, boolean selected) {
    }

    /**
     * The choices a team sheet shows: a side as it was picked, or whatever the user sent, which needn't be a side at
     * all. Two may have the same place, and the captain may not be playing, which a {@link Selection} can't hold, so that a
     * refused sheet comes back as it was sent.
     *
     * @param places  each player's place by their id: a batting place from 1, or a reserve's; those left out have none
     * @param keeper  the id of who is marked to keep wicket, or {@code null} for nobody
     * @param captain the id of who is marked to captain, or {@code null} for nobody
     */
    record Shown(Map<Integer, String> places, Integer keeper, Integer captain) {
        Shown {
            places = Map.copyOf(places);
        }

        static Shown of(Selection side, Integer captain) {
            Map<Integer, String> places = new HashMap<>();
            side.squad().forEach(id -> places.put(id, RESERVE));
            for (int i = 0; i < side.xi().size(); i++) {
                places.put(side.xi().get(i), String.valueOf(i + 1));
            }
            return new Shown(places, side.specialistId(), captain);
        }

        /**
         * @param form the sheet's form as it was sent
         * @throws ResponseStatusException if it holds what no sheet offers
         */
        static Shown sent(Map<String, String> form, Integer keeper, Integer captain) {
            Map<Integer, String> places = new HashMap<>();
            form.forEach((field, place) -> {
                if (!field.startsWith(SLOT) || place.isBlank()) {
                    return;
                }
                try {
                    int id = Integer.parseInt(field.substring(SLOT.length()));
                    int at = place.equals(RESERVE) ? 0 : Integer.parseInt(place);
                    if (!place.equals(RESERVE) && (at < 1 || at > XI)) {
                        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nobody bats at " + at);
                    }
                    places.put(id, at == 0 ? RESERVE : String.valueOf(at));
                } catch (NumberFormatException e) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A batting place isn't a number");
                }
            });
            return new Shown(places, keeper, captain);
        }

        /**
         * @return the player's place in the order, or 0 if they aren't to bat
         */
        int batsAt(int id) {
            String place = places.getOrDefault(id, "");
            return place.isEmpty() || place.equals(RESERVE) ? 0 : Integer.parseInt(place);
        }

        boolean reserve(int id) {
            return RESERVE.equals(places.get(id));
        }

        /**
         * @return those to bat, in order
         * @throws IllegalArgumentException if two are in the same place
         */
        List<Integer> batting() {
            Map<Integer, Integer> order = new TreeMap<>();
            for (int id : places.keySet()) {
                if (batsAt(id) > 0 && order.put(batsAt(id), id) != null) {
                    throw new IllegalArgumentException("Two players are set to bat in the same place");
                }
            }
            return List.copyOf(order.values());
        }

        Set<Integer> reserves() {
            return places.keySet().stream().filter(this::reserve).collect(Collectors.toSet());
        }
    }

    /**
     * A player who might be picked, with what the user needs to choose between them: what kind of cricketer they are,
     * how good at each discipline, how they're playing and how worn, and what they've done in the fixture's format.
     *
     * @param style       how they bat and bowl, in shorthand, such as "RHB, LWS"
     * @param styleInFull the same in words, such as "Right-handed, left-arm wrist spin"
     * @param batting     their batting rating
     * @param bowling     their bowling rating
     * @param appearances the fixtures they've played this season
     * @param runs        their runs in the fixture's format, with their average
     * @param wickets     their wickets in the fixture's format, with their average, or "-" if they've bowled none
     * @param captain     whether they captain the side shown
     * @param captaincy   how well they'd captain, in short, such as "62/48"
     * @param captaincyInFull the same in words, with how they handle pressure
     * @param formatBatting the batting the fixture's format asks most of (see {@link FormatRatings}), or {@code null}
     *                      if it asks for nothing beyond the overall rating
     * @param formatBowling the bowling it asks most of
     * @param warning       why picking them is a risk, if they're in the side shown and it is, such as "Exhausted"
     * @param prefers       the part of the order they prefer to bat in, such as "opener", or {@code null} if they
     *                      don't mind where they bat
     * @param prefersInFull the same in words, with how much it matters to them
     * @param standInKeeping how well they'd keep wicket if they stood in, or {@code null} if they're a keeper or the club
     *                      needs nobody to
     */
    public record Candidacy(int id, String name, String role, String style, String styleInFull, int age, boolean overseas, int ability,
                            int batting, int bowling, String form, String risk, String tiredness, int appearances,
                            String runs, String wickets, boolean pickable, String why, boolean canKeep,
                            boolean keeper, String place, List<Slot> slots, boolean captain, String captaincy,
                            String captaincyInFull, Integer formatBatting, int formatBowling, String warning,
                            String prefers, String prefersInFull, Integer standInKeeping) {
    }

    /**
     * The batting and bowling a format asks most of beyond a player's overall ratings, as the selectors weigh them
     * ({@link SquadSelector}): a four-day innings wants defence and a four-day spell stamina; a one-day innings the
     * overall batting and its bowling the death overs; a T20 innings attack and its bowling the death too.
     *
     * @param batting      the heading of the format's batting column, or {@code null} if there's none
     * @param battingTitle what it means
     * @param bowling      the heading of the format's bowling column
     * @param bowlingTitle what it means
     */
    record FormatRatings(CompetitionFormat format, String batting, String battingTitle, String bowling,
                         String bowlingTitle) {
        private static final String STAMINA = "Stamina";

        static FormatRatings of(CompetitionFormat format) {
            boolean fourDay = CricketFormats.FOUR_DAY.equals(format);
            String bowling = fourDay ? STAMINA : "Death";
            String bowlingTitle = fourDay ? "Bowling stamina, which long four-day spells ask for"
                    : "Death bowling, which the last overs ask for";
            String batting = CricketFormats.pick(format, "Defence", null, "Attack");
            String battingTitle = CricketFormats.pick(format, "Defensive batting, which a four-day innings asks for",
                    null, "Attacking batting, which a T20 innings asks for");
            return new FormatRatings(format, batting, battingTitle, bowling, bowlingTitle);
        }

        Integer batting(Player player) {
            return batting == null ? null : CricketFormats.pick(format, player.battingAttributes().defensiveAbility(),
                    null, player.battingAttributes().aggressiveAbility());
        }

        int bowling(Player player) {
            return STAMINA.equals(bowling) ? player.bowlingAttributes().stamina() : player.bowlingAttributes().death();
        }
    }

    @GetMapping("/career/squad/pick")
    public ModelAndView pick(@RequestParam(name = "fixtureId", required = false) Long fixtureId,
                             HttpServletRequest request, HttpServletResponse response) {
        return page(fixtureId, null, null, request, response);
    }

    /**
     * The team sheet for a fixture.
     *
     * @param week    the fixture's
     * @param format  the fixture's format, which the candidates' figures are for
     * @param saved   whether the side shown is one the user saved for the fixture, rather than a default
     * @param fromSelectors whether the user likes the sheet to start from the selectors' side
     * @param fromLastSide  whether they like it to start from their last side in the format
     * @param lastSideKnown whether they've picked a side in the format before
     * @param refused whether the side shown is the one the user has just sent, which wasn't saved
     * @param changes who of the last side can't play and who comes in, if the sheet starts from it
     * @param anyChanges whether there are any, for the list's heading
     * @param note    why the sheet couldn't start from the last side, if it couldn't
     * @param lapsed  why a side the user saved can no longer be played, so the sheet starts afresh
     * @param playable whether the fixture is the one Continue is waiting on, which the sheet can send to be played or
     *                 simulated; a later one's side can only be saved
     * @param outlook the pitch and weather the fixture will start in, and what the time of year usually brings
     * @param message why the user's last pick was refused, if it was
     * @param derby   what the fixture means if it's a derby, and who will feel it most, otherwise {@code null}
     * @param clubCaptain what the club captain means for this side, or {@code null} if there isn't one
     * @param clubCaptainId the club captain's id, or {@code null} if there isn't one
     * @param warnings who in the side shown is a risk to pick, and why, in words, or {@code null} if nobody is
     * @param standIn  whether none of the club's keepers can play, so the user must choose who stands in
     * @param size     how many the side has: eleven, or as many as can play
     * @param shortHanded what playing short means, if fewer than eleven can, otherwise {@code null}
     * @param conceded who concedes the match for want of players, and what it costs, if either side has too few;
     *                 otherwise {@code null}
     * @param styleKey what the shorthand for how each bats and bowls stands for
     */
    record PickPage(CareerPages.Menu menu, long fixtureId, String fixture, int week, String format,
                    List<Candidacy> candidates, boolean saved, boolean fromSelectors, boolean fromLastSide,
                    boolean lastSideKnown, boolean refused, List<String> changes, boolean anyChanges, String note,
                    String lapsed, boolean playable, int maxOverseas, Outlook outlook, String message, String derby,
                    String clubCaptain, Integer clubCaptainId, String formatBattingHeading, String formatBattingTitle,
                    String formatBowlingHeading, String formatBowlingTitle, String warnings, boolean standIn,
                    int size, String shortHanded, String conceded, List<StatBook.Style> styleKey) {
    }

    /**
     * @param size how many can play
     * @return what the user is told of a side short of players, or {@code null} if it's a full one
     */
    static String shortHanded(int size) {
        if (size == Team.FULL) {
            return null;
        }
        if (size < Team.FEWEST) {
            return "As things stand only " + size + " of your players can play, and a side needs " + Team.FEWEST + ".";
        }
        return "Only " + size + " of your players can play, so you're " + (Team.FULL - size) + " short: with "
                + (size - 1) + " wickets to lose, " + (size - 2) + " fielders besides the bowler and keeper, and fewer"
                + " bowlers to turn to.";
    }

    /**
     * @param size how many of the user's own can play
     * @return who concedes the match and what comes of it, in words
     */
    private String concededInWords(ConcededMatch concession, Career career, int size) {
        int mine = career.userClub().orElseThrow();
        if (!concession.clubs().contains(mine)) {
            return new Clubs(clubs, career).club(concession.clubs().getFirst()).name() + " can't raise "
                    + Team.FEWEST + " players, so they concede the match and you win it without playing.";
        }
        Fixture fixture = concession.fixture();
        return "Only " + size + " of your players can play, and a side needs " + Team.FEWEST + ", so you must concede"
                + " the match" + (fixture.isCup() ? "." : ", which also costs you "
                + WeeklyConcededMatches.penalty(fixture) + " points.");
    }

    /**
     * @return whether the club captain leads the side shown, or why the captain is chosen for this match
     */
    static String clubCaptainNote(LeaguePlayer captain, Shown shown) {
        String name = captain.name();
        return shown.batsAt(captain.id()) > 0
                ? name + " is club captain and captains this side."
                : name + ", the club captain, isn't in this side, so another captains it.";
    }

    /** How many of the players who'll feel a derby most the team sheet names. */
    static final int NERVOUS_NAMED = 3;

    /**
     * @return what a derby means, and which of the club's players will feel it most, or {@code null} if the fixture
     * isn't one
     */
    static String derby(Career career, Clubs clubs, Fixture fixture, List<Candidate> roster) {
        int rivalry = clubs.rivalry(Sides.home(fixture), Sides.away(fixture));
        if (!Rivalries.derby(rivalry)) {
            return null;
        }
        int mine = career.userClub().orElseThrow();
        int other = Sides.opponent(fixture, mine);
        Map<Integer, CareerRecord> records = career.squads().records();
        List<String> nervous = roster.stream()
                .sorted(Comparator.comparingDouble((Candidate c) -> -Temperament.nerves(rivalry,
                        Temperament.loyalty(Temperament.seasonsAt(
                                records.getOrDefault(c.player().id(), CareerRecord.NONE), mine),
                                career.squads().academy().homeGrown(c.player().id(), mine)),
                        Temperament.susceptibility(c.player()))).thenComparing(c -> c.player().name()))
                .limit(NERVOUS_NAMED).map(c -> c.player().name()).toList();
        // As Temperament weighs a derby: by seasons at the club and coming through its academy, and by age as well as
        // nature
        String said = "A derby: " + clubs.club(other).name() + " are "
                + Rivalries.describe(rivalry).toLowerCase(java.util.Locale.UK) + ". Those long at the club or brought"
                + " up in it, and the young, feel it most";
        return nervous.isEmpty() ? said + "." : said + ", " + String.join(", ", nervous) + " above all.";
    }

    /**
     * @param message what to tell the user of what they just did, if it was refused
     * @param sent    the side they sent, if it was that which was refused, for the sheet to show again. Whoever in it
     *                isn't at the club or can't play has no place to show, so they're left out
     */
    private ModelAndView page(Long fixtureId, String message, Shown sent, HttpServletRequest request,
                              HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        Optional<ModelAndView> elsewhere = CareerPages.withClub(visit);
        if (elsewhere.isPresent()) {
            return elsewhere.get();
        }
        // The user's side's cricket is seen as its game has it, as their picks are made (ClubService)
        Career career = WomensSeason.forUser(visit.career().orElseThrow());
        Fixture fixture = SquadController.upcoming(squad, career, fixtureId);
        List<Candidate> roster = squad.candidates(career, fixture);
        SquadDesk.TeamSheet sheet = squad.sheet(career, fixture, roster);
        // The club captain leads whichever side plays, as the match will have it
        Optional<LeaguePlayer> clubCaptain = squad.clubCaptain(career);
        Integer clubCaptainId = clubCaptain.map(LeaguePlayer::id).orElse(null);
        Shown shown = sent != null ? sent : opening(sheet.side().captainedBy(clubCaptainId), roster);
        int day = SeasonDays.start(fixture);
        OwnMatches.Conditions conditions = own.conditionsOf(career, fixture);
        Map<Integer, CareerRecord> records = career.squads().records();
        FormatRatings ratings = FormatRatings.of(fixture.format());
        Selection selectors = SquadDesk.selectorsSide(career, fixture, roster);
        boolean standIn = selectors.specialistId() == null;
        int size = selectors.xi().size();
        List<Candidacy> candidates = roster.stream()
                .map(c -> {
                    CricketLine figures = CricketLine.of(records.getOrDefault(c.player().id(), CareerRecord.NONE)
                            .in(fixture.format()));
                    return candidacy(c, standIn, size, shown, day, figures, ratings);
                })
                .sorted(Comparator.comparingInt((Candidacy c) -> position(shown, c.id()))
                        .thenComparing(Comparator.comparing(Candidacy::pickable).reversed())
                        .thenComparing(Comparator.comparingInt(Candidacy::ability).reversed())).toList();
        List<String> risky = candidates.stream().filter(c -> c.warning() != null)
                .map(c -> c.name() + " (" + c.warning().toLowerCase(Locale.UK) + ")").toList();
        // What the sheet says of the side it opens with isn't so of one the user sent
        List<String> changes = sent == null ? sheet.changes() : List.of();
        boolean playable = careers.pending(visit.clientId())
                .filter(d -> d instanceof Decision.OwnFixture own && own.fixture().id() == fixture.id()).isPresent();
        // Who can play a later match isn't known yet, so only the next one can be conceded
        String conceded = playable ? own.conceded(career, fixture).map(c -> concededInWords(c, career, size))
                .orElse(null) : null;
        return PageModel.view("careerPick", new PickPage(CareerPages.menu(CareerPages.Page.SQUAD, career), fixture.id(),
                new Clubs(clubs, career).describe(fixture), fixture.week(), SquadController.format(fixture.format()),
                candidates, sheet.saved(), sent == null && sheet.from() == Desk.Start.SELECTORS,
                sent == null && sheet.from() == Desk.Start.LAST_SIDE, sheet.lastSideKnown(), sent != null,
                changes, !changes.isEmpty(), sent == null ? sheet.note() : null,
                sent == null ? squad.lapsed(career, fixture, roster).orElse(null) : null, playable,
                SeasonRules.of(career).maxOverseas(), Outlook.of(conditions.type(), conditions.weather(), conditions.surface())
                        .during(TimeOfYear.ofWeek(fixture.week())).dayNight(conditions.dayNight()),
                message, derby(career, new Clubs(clubs, career), fixture, roster),
                clubCaptain.map(p -> clubCaptainNote(p, shown)).orElse(null), clubCaptainId, ratings.batting(),
                ratings.battingTitle(), ratings.bowling(), ratings.bowlingTitle(),
                risky.isEmpty() ? null : String.join(", ", risky), standIn && size >= Team.FEWEST,
                size, shortHanded(size), conceded, career.sport().statBook().styleKey()));
    }

    /**
     * @return where the player is in the side, in words, for showing a side nobody is choosing
     */
    private static String place(Shown shown, int id) {
        int at = shown.batsAt(id);
        return at > 0 ? "Bats " + at : shown.reserve(id) ? "Reserve" : "Not selected";
    }

    private static int position(Shown shown, int id) {
        int at = shown.batsAt(id);
        return at > 0 ? at : shown.reserve(id) ? XI + 1 : XI + 2;
    }

    private static Shown opening(Selection side, List<Candidate> roster) {
        return Shown.of(side, CricketLineUp.captainIn(side, roster));
    }

    /**
     * @param captainId who captains the side shown, or {@code null} if nobody does
     * @param figures   what they've done in the fixture's format
     * @param ratings   what the fixture's format asks most of
     */
    static Candidacy candidacy(Candidate c, Selection shown, Integer captainId, int day, CricketLine figures,
                               FormatRatings ratings) {
        return candidacy(c, false, XI, Shown.of(shown, captainId), day, figures, ratings);
    }

    /**
     * As {@link #candidacy(Candidate, Selection, Integer, int, CricketLine, FormatRatings)}, for a club that may be
     * short of players.
     *
     * @param standIn whether none of the club's keepers can play, so that anybody may stand in
     * @param size    how many bat, being all who can play if that's fewer than eleven
     */
    static Candidacy candidacy(Candidate c, boolean standIn, int size, Shown shown, int day, CricketLine figures,
                               FormatRatings ratings) {
        PlayerCondition condition = c.condition().restedTo(day);
        boolean fit = condition.fitOn(day);
        boolean pickable = fit && c.available();
        String why = !fit ? "Injured, out " + condition.weeksOut(day) + " more weeks" : !c.available() ? "At work" : "";
        int id = c.player().id();
        int at = shown.batsAt(id);
        String chosen = shown.places().getOrDefault(id, "");
        List<Slot> slots = new ArrayList<>();
        slots.add(new Slot("", "-", chosen.isEmpty()));
        slots.add(new Slot(RESERVE, "Reserve", chosen.equals(RESERVE)));
        Player player = Cricketer.player(c.player());
        BattingPreference preference = player.preference();
        // A side sent when more could play may have a place beyond those left, which is shown to be changed
        for (int i = 1; i <= Math.max(size, at); i++) {
            // The places they prefer are marked, so the user sees as they choose whether a batter is in their place
            boolean preferred = !preference.none() && BattingRole.at(i) == preference.role();
            slots.add(new Slot(String.valueOf(i), "Bats " + i + (preferred ? " (preferred)" : ""),
                    chosen.equals(String.valueOf(i))));
        }
        boolean canKeep = player.wicketkeeper() || standIn;
        InjuryRisk risk = CricketConditioning.INSTANCE.risk(c.player(), condition.load());
        String tiredness = SquadDesk.tiredness(condition.load());
        // Those the side shown would play though they're worn out or likely to break down, which the user should know
        String warning = at == 0 || !pickable ? null : SquadDesk.EXHAUSTED.equals(tiredness) ? tiredness
                : risk.compareTo(InjuryRisk.HIGH) >= 0 ? risk.label() + " injury risk" : null;
        return new Candidacy(id, player.name(), Role.of(player).label(), style(player), styleInFull(player),
                c.player().age(),
                c.player().overseas(), Cricketer.ability(player), player.battingAttributes().overallRating(),
                player.bowlingAttributes().overallRating(), String.format("%+d", Math.round(condition.form())),
                risk.label(), tiredness,
                condition.appearances(), runs(figures), wickets(figures), pickable, why, canKeep,
                canKeep && Integer.valueOf(id).equals(shown.keeper()), place(shown, id), slots,
                Integer.valueOf(id).equals(shown.captain()),
                player.captaincy().management() + "/" + player.captaincy().tactics(), captaincyInFull(player),
                ratings.batting(player), ratings.bowling(player), warning,
                preference.none() ? null : preference.role().label().toLowerCase(Locale.ROOT),
                preference.none() ? null : preference.inWords(),
                standIn && !player.wicketkeeper() ? player.fielding().standInKeeping() : null);
    }

    /**
     * @return how well the player would captain, in words: their management, their tactics and how they handle
     * pressure, which is their composure against their batting
     */
    static String captaincyInFull(Player player) {
        int pressure = player.battingAttributes().composure() - player.battingAttributes().overallRating();
        String nerve = pressure >= 5 ? "thrives under pressure" : pressure <= -5 ? "feels pressure"
                : "neither thrives under pressure nor wilts";
        return "Management " + player.captaincy().management() + ", tactics " + player.captaincy().tactics() + "; "
                + nerve;
    }

    /**
     * @return how they bat and bowl in a scorebook's shorthand, such as "RHB, SLA", which keeps the team sheet narrow
     */
    static String style(Player player) {
        BowlingAttributes bowling = player.bowlingAttributes();
        return (player.battingAttributes().hand() == BattingHand.LEFT ? "LHB" : "RHB") + ", "
                + CricketStatBook.bowling(bowling.arm(), bowling.style());
    }

    /**
     * @return how they bat and bowl in words, such as "Right-handed, left-arm finger spin"
     */
    static String styleInFull(Player player) {
        BowlingAttributes bowling = player.bowlingAttributes();
        return player.battingAttributes().hand().description() + ", "
                + bowling.arm().description().toLowerCase(java.util.Locale.ROOT) + " " + bowling.style().description();
    }

    private static String runs(CricketLine figures) {
        if (figures.innings() == 0) {
            return "-";
        }
        return figures.dismissals() == 0 ? figures.runs() + ", never out"
                : figures.runs() + " at " + SquadController.number(figures.battingAverage());
    }

    private static String wickets(CricketLine figures) {
        if (figures.ballsBowled() == 0) {
            return "-";
        }
        return figures.wickets() == 0 ? "0"
                : figures.wickets() + " at " + SquadController.number(figures.bowlingAverage());
    }

    /**
     * What the team sheet's buttons do: start it again from a default ({@code start}, with {@code from} the default),
     * save the side, or save it and send the match to be played or simulated.
     */
    @PostMapping("/career/squad/pick")
    public ModelAndView save(@RequestParam("fixtureId") long fixtureId,
                             @RequestParam(name = "action", defaultValue = "save") String action,
                             @RequestParam(name = "from", required = false) String from,
                             @RequestParam(name = "keeper", defaultValue = "0") int keeper,
                             @RequestParam(name = "captain", required = false) Integer captain,
                             @RequestParam Map<String, String> form, HttpServletRequest request,
                             HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        if (action.equals("start")) {
            Desk.Start start = Arrays.stream(Desk.Start.values()).filter(s -> s.name().equals(from)).findFirst()
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "No such side " + from));
            try {
                club.startFrom(clientId, fixtureId, start);
            } catch (IllegalArgumentException | IllegalStateException e) {
                return page(fixtureId, e.getMessage(), null, request, response);
            }
            CareerNotices.Done done = start == Desk.Start.SELECTORS ? CareerNotices.Done.FROM_SELECTORS
                    : CareerNotices.Done.FROM_LAST_SIDE;
            return new ModelAndView(done.redirect("/career/squad/pick?fixtureId=" + fixtureId));
        }
        if (!List.of("save", "play", "simulate", "concede").contains(action)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No such action " + action);
        }
        // What was sent, which comes back with whatever refuses it. A match that's conceded has no side
        Shown sent = action.equals("concede") ? null : Shown.sent(form, keeper, captain);
        // Where the career was, so the hub can say how far simulating took it
        String was = careers.career(clientId).map(c -> c.season() + "-" + c.week()).orElse(null);
        // Only the match Continue waits on can be played or simulated, which is checked before the side is saved, so
        // that a refusal leaves nothing changed
        if (!action.equals("save") && careers.pending(clientId)
                .filter(d -> d instanceof Decision.OwnFixture own && own.fixture().id() == fixtureId).isEmpty()) {
            return page(fixtureId, "This isn't the match to play next, so its side can only be saved", sent,
                    request, response);
        }
        if (action.equals("concede")) {
            return concede(clientId, fixtureId, was, request, response);
        }
        try {
            club.pick(clientId, fixtureId, sent.batting(), sent.reserves(), keeper, captain);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return page(fixtureId, e.getMessage(), sent, request, response);
        }
        // The side is saved from here on, so a refusal shows it as that
        try {
            switch (action) {
                case "play" -> {
                    return new ModelAndView("redirect:/match?matchId=" + careers.playOwn(clientId, fixtureId));
                }
                case "simulate" -> {
                    // As the hub's own button: the week is played at once, and the browser goes where Continue would
                    return new ModelAndView(CareerHubController.since(
                            CareerArrivals.destination(careers.simulateOwn(clientId, fixtureId)), was));
                }
                default -> {
                    return new ModelAndView(CareerNotices.Done.PICKED.redirect(
                            "/career/squad/pick?fixtureId=" + fixtureId));
                }
            }
        } catch (IllegalArgumentException | IllegalStateException e) {
            return page(fixtureId, e.getMessage(), null, request, response);
        }
    }

    /**
     * Carries on past a match a side concedes, whichever of them it is. It's checked again here, so that a match which
     * can be played is never given up by a page left open.
     */
    private ModelAndView concede(UUID clientId, long fixtureId, String was, HttpServletRequest request,
                                 HttpServletResponse response) {
        Career career = WomensSeason.forUser(careers.career(clientId).orElseThrow());
        if (own.conceded(career, squad.upcoming(career, fixtureId)).isEmpty()) {
            return page(fixtureId, "Both sides can play this match, so it can't be conceded", null, request, response);
        }
        // Simulating it records the concession, as no side is there to play
        return new ModelAndView(CareerHubController.since(
                CareerArrivals.destination(careers.simulateOwn(clientId, fixtureId)), was));
    }
}
