package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.Career;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.model.Contract;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.subtletungsten.engine.Groundkeeping;
import org.merrihurst.subtletungsten.engine.TimeOfYear;
import org.merrihurst.subtletungsten.league.cricket.groundspeople.Groundstaff;
import org.merrihurst.subtletungsten.league.cricket.groundspeople.PitchRequestRule;
import org.merrihurst.subtletungsten.model.ground.CricketGround;
import org.merrihurst.subtletungsten.model.pitch.Groundsperson;
import org.merrihurst.subtletungsten.model.pitch.PitchRequest;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.function.Supplier;

/**
 * How a fixture's pitch comes to be prepared: the ground's leaning and keeping, what its club asked for and who was
 * asked, and the time of year. The user's club asks what the user has asked; any other asks by
 * {@link PitchRequestRule}, cautiously once the inspector has marked it down in the season. A neutral venue, or a ground with no head groundsperson, takes its pitch
 * as it comes.
 * <p>
 * It draws nothing, so the pitch is known before the sides are picked, and is the same each time it's worked out.
 */
public final class Pitches {

    private Pitches() {
    }

    /**
     * @param keeping       how well the ground is kept
     * @param groundsperson who prepares it, or {@code null} for no one
     * @param time          the time of year it's prepared at
     */
    public record Order(PitchType leaning, Groundkeeping keeping, PitchRequest request, Groundsperson groundsperson,
                        TimeOfYear time) {

        /**
         * @return the pitch prepared for a fixture of this seed
         */
        public PitchSurface surface(int seed) {
            return FixtureSimulator.surfaceOf(leaning, keeping, request, groundsperson, time, seed);
        }

        /**
         * @return the setup with this order's request, groundsperson and time of year
         */
        public FixtureSetup onto(FixtureSetup setup) {
            return setup.withGroundkeeping(keeping).withPitchRequest(request, groundsperson).at(time);
        }
    }

    public static Order of(Career career, Clubs clubs, Fixture fixture) {
        return of(career, clubs, fixture, () -> squads(career));
    }

    /**
     * @param squads every club's players, which are worked out only if the computer's rule needs them
     */
    private static Order of(Career career, Clubs clubs, Fixture fixture, Supplier<Map<Integer, List<Player>>> squads) {
        int owner = clubs.groundOwner(fixture);
        PitchType leaning = CricketGround.of(clubs.ground(owner)).pitchLeaning();
        Groundkeeping keeping = Venues.groundkeeping(clubs, fixture);
        boolean neutral = fixture.neutralVenue();
        Groundsperson groundsperson = neutral ? null : career.extension(Groundstaff.EXTENSION).employedBy(owner).orElse(null);
        TimeOfYear time = TimeOfYear.ofWeek(fixture.week());
        if (groundsperson == null) {
            return new Order(leaning, keeping, PitchRequest.AS_IT_COMES, null, time);
        }
        return new Order(leaning, keeping, request(career, fixture, owner, squads), groundsperson, time);
    }

    private static PitchRequest request(Career career, Fixture fixture, int club,
                                        Supplier<Map<Integer, List<Player>>> squads) {
        OptionalInt user = career.userBusiness();
        if (user.isPresent() && user.getAsInt() == club) {
            return career.extension(Groundstaff.EXTENSION).requests().of(club, fixture.id(), fixture.format());
        }
        // Once marked down, a club keeps away from the pitches the inspector looks hardest at for the season
        boolean cautious = WeeklyPitches.offences(career.competition().deductions(), career.season(), club) > 0;
        Map<Integer, List<Player>> all = squads.get();
        return PitchRequestRule.request(fixture.format(), squad(career, all, club),
                squad(career, all, Sides.away(fixture)), recentFill(career, club), cautious);
    }

    /**
     * @return a type of pitch as a sentence names it
     */
    static String label(PitchType type) {
        return switch (type) {
            case BALANCED -> "balanced pitch";
            case GREEN_SEAMER -> "green seamer";
            case DUSTBOWL -> "dustbowl";
            case ROAD -> "road";
        };
    }

    private static List<Player> squad(Career career, Map<Integer, List<Player>> squads, int club) {
        return career.world().amateurRoster(club)
                .map(r -> r.players().stream().map(Cricketer::player).toList())
                .orElseGet(() -> squads.getOrDefault(club, List.of()));
    }

    /**
     * @return every contracted player, by club
     */
    private static Map<Integer, List<Player>> squads(Career career) {
        Map<Integer, Integer> clubOf = new HashMap<>();
        for (Contract contract : career.market().contracts()) {
            clubOf.put(contract.playerId(), contract.clubId());
        }
        Map<Integer, List<Player>> squads = new HashMap<>();
        for (LeaguePlayer player : career.market().players()) {
            Integer club = clubOf.get(player.id());
            if (club != null) {
                squads.computeIfAbsent(club, _ -> new ArrayList<>()).add(Cricketer.player(player));
            }
        }
        return squads;
    }

    private static OptionalDouble recentFill(Career career, int club) {
        return career.money().fills().getOrDefault(club, List.of()).stream().mapToDouble(Double::doubleValue)
                .average();
    }

    /**
     * @return the orders for every one of the fixtures, by fixture id
     */
    public static Map<Long, Order> of(Career career, Clubs clubs, List<Fixture> fixtures) {
        Map<Integer, List<Player>> squads = squads(career);
        Map<Long, Order> orders = new HashMap<>();
        fixtures.forEach(f -> orders.put(f.id(), of(career, clubs, f, () -> squads)));
        return orders;
    }
}
