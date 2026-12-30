package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Look;
import org.merrihurst.subtletungsten.engine.FieldPlacement;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the people in a moment look like. The engine has no heights or looks, so they're made up from each one's name
 * and from nothing else: a player looks the same in every moment of every match. A name says nothing of what a
 * person looks like, so nothing is read into it; it's only a number to pick by.
 */
final class Looks {

    /** How far from the usual height anybody is, as a share of it: about seven centimetres. */
    static final double HEIGHT_SPREAD = 0.04;

    /** Skin tones from light to dark, each with the hair colours that go with it. */
    private static final List<Tone> TONES = List.of(
            new Tone("#efc7a4", List.of("#c9a063", "#8a5a34", "#4b3323", "#9c4a24", "#2b2019")),
            new Tone("#e2b088", List.of("#b08a52", "#6e4a2c", "#4b3323", "#2b2019")),
            new Tone("#d9a47a", List.of("#6e4a2c", "#4b3323", "#2b2019", "#17120f")),
            new Tone("#c08a5e", List.of("#3a281c", "#2b2019", "#17120f")),
            new Tone("#a06c45", List.of("#2b2019", "#17120f")),
            new Tone("#7d5033", List.of("#2b2019", "#17120f")),
            new Tone("#5b3a26", List.of("#17120f")));

    /** Which shares of a name are a look's, after those of a bowler's action. */
    private static final int TONE = 10;
    private static final int HAIR = 11;
    private static final int HEIGHT = 12;

    private record Tone(String skin, List<String> hair) {
    }

    private Looks() {
    }

    static Look of(String name) {
        Tone tone = pick(TONES, name, TONE);
        // The mean of two shares, so that most are near the usual height
        double tall = (NameShare.of(name, HEIGHT) + NameShare.of(name, HEIGHT + 1)) / 2;
        double height = 1 + HEIGHT_SPREAD * (2 * tall - 1);
        return new Look(tone.skin(), pick(tone.hair(), name, HAIR), Math.round(height * 1_000) / 1_000.0);
    }

    private static <T> T pick(List<T> among, String name, int part) {
        return among.get((int) (NameShare.of(name, part) * among.size()));
    }

    /**
     * @return how everyone in a ball's moment looks, by the actor they are, in the contract's order. Whoever the ball
     * doesn't name, as it never does the umpires, looks the same all match
     */
    static Map<String, Look> of(MomentBall ball) {
        Map<String, Look> looks = new LinkedHashMap<>();
        looks.put(Cast.BOWLER, of(ball.bowler().name()));
        looks.put(Cast.STRIKER, of(ball.result().batter().name()));
        looks.put(Cast.NON_STRIKER, named(ball.result().nonStriker(), Cast.NON_STRIKER, ball));
        looks.put(Cast.KEEPER, named(ball.keeper(), Cast.KEEPER, ball));
        looks.put(Cast.UMPIRE, named(null, Cast.UMPIRE, ball));
        looks.put(Cast.SQUARE_LEG_UMPIRE, named(null, Cast.SQUARE_LEG_UMPIRE, ball));
        FieldPlacement placement = ball.placement();
        placement.field().positions().forEach(position -> looks.put(position.name(),
                named(placement.players().get(position), position.name(), ball)));
        return looks;
    }

    private static Look named(Player player, String actor, MomentBall ball) {
        return of(player != null ? player.name() : actor + " of match " + ball.matchId());
    }
}
