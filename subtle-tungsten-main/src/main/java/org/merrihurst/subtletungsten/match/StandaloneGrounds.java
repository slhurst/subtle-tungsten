package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Crowd;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Floodlights;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.MomentGround;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.StandState;
import org.merrihurst.subtletungsten.engine.moment.MomentBall;
import org.merrihurst.subtletungsten.engine.moment.Occasion;
import org.merrihurst.subtletungsten.engine.moment.Stakes;
import org.merrihurst.subtletungsten.engine.moment.Stands;
import org.merrihurst.subtletungsten.league.world.ClubDirectory;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.ground.CricketGround;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.Ground;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * The grounds a match outside a career can be played at: the neutral ground, then each club's as the static data has
 * it (a career's building doesn't reach here), then the cup's headquarters. A form names one by its key.
 */
@Component
public class StandaloneGrounds {

    /** The key of the neutral ground, which a form without a ground also gets. */
    public static final String NEUTRAL = "";

    /**
     * One ground to choose.
     *
     * @param key   what the form sends for it
     * @param label how the form names it, with its boundary and the pitch it tends to produce
     */
    public record Choice(String key, String label) {
    }

    /** How full a ground's stands are for a match outside a career. */
    static final double FILL = 0.5;

    /** A crowd that favours neither side, as nobody is at home: stone and slate. */
    static final Crowd NEUTRAL_CROWD = new Crowd("#c8c2b4", "#5f6f84", 0.5);

    private final ClubDirectory clubs;

    public StandaloneGrounds(ClubDirectory clubs) {
        this.clubs = clubs;
    }

    /**
     * @return every ground to choose from, the neutral one first
     */
    public List<Choice> choices() {
        List<Choice> choices = new ArrayList<>();
        choices.add(new Choice(NEUTRAL, "Neutral ground (" + boundary(Venue.NEUTRAL) + ")"));
        for (Club club : clubs.clubs()) {
            choices.add(choice(String.valueOf(club.id()), club.name(), clubs.ground(club.id())));
        }
        choices.add(choice(String.valueOf(ClubDirectory.HEADQUARTERS), "home of the cup final", clubs.headquarters()));
        return choices;
    }

    private static Choice choice(String key, String whose, Ground ground) {
        return new Choice(key, ground.name() + ", " + whose + " (" + boundary(Venue.of(ground)) + ", tends to a "
                + CricketGround.of(ground).pitchLeaning().label().toLowerCase(Locale.ROOT) + ")");
    }

    private static Boundary rope(Ground ground, boolean women) {
        Boundary boundary = CricketGround.of(ground).boundary();
        return women ? boundary.forWomen() : boundary;
    }

    private static String boundary(Venue venue) {
        return Math.round(venue.ground().boundary().meanM()) + " m boundary";
    }

    /**
     * A match outside a career at one of these grounds, as the 3D stage draws it: the ground's rope and its stands as
     * the static data has them, half full of a crowd in neutral colours, as neither side is at home. Nobody's colours
     * are known, so the sides wear the page's own.
     *
     * @return the occasion, or empty if the match isn't at one of these grounds or is at somebody's home ground
     */
    public Optional<Occasion> occasion(Match match) {
        MatchGround ground = match.ground();
        if (ground.homeTeamId().isPresent()) {
            return Optional.empty();
        }
        // By its rope as well as its name, so that a ground that has changed since, such as in a career, isn't taken
        // for the one the static data has. No two grounds share both, and if two ever did, the first's stands would do.
        // A women's match has the rope brought in
        boolean women = match.category() == Category.WOMEN;
        return grounds().filter(g -> g.name().equals(ground.name()) && rope(g, women).equals(ground.boundary()))
                .findFirst().map(g -> {
            int rope = Math.max(MomentBall.MIN_BOUNDARY_M, (int) Math.round(ground.boundary().meanM()));
            List<Stands.Sized> stands = g.stands().stream()
                    .map(stand -> new Stands.Sized(stand.name(), stand.capacity(), StandState.OPEN, FILL)).toList();
            MomentGround dressed = new MomentGround(rope, Stands.around(rope, stands),
                    g.floodlights() ? Floodlights.OFF : Floodlights.NONE, NEUTRAL_CROWD, null, null, List.of(),
                    MomentGround.shapeOf(ground.boundary()));
            return new Occasion(dressed, null, null, false, Stakes.NONE);
        });
    }

    private Stream<Ground> grounds() {
        return Stream.concat(clubs.clubs().stream().map(club -> clubs.ground(club.id())),
                Stream.of(clubs.headquarters()));
    }

    /**
     * @param key a key from {@link #choices()}, or {@code null} or empty for the neutral ground
     * @return the ground, or empty if no ground has that key
     */
    public Optional<Venue> venue(String key) {
        if (key == null || key.isEmpty()) {
            return Optional.of(Venue.NEUTRAL);
        }
        int id;
        try {
            id = Integer.parseInt(key);
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
        if (id == ClubDirectory.HEADQUARTERS) {
            return Optional.of(Venue.of(clubs.headquarters()));
        }
        return clubs.clubs().stream().filter(club -> club.id() == id).findFirst()
                .map(club -> Venue.of(clubs.ground(club.id())));
    }
}
