package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Kit;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.MomentGround;

import java.util.Objects;

/**
 * Everything a season's moment is scripted from ({@code docs/3d-moments.md}, "Season moments"): what the club did,
 * where it's celebrated and what the side wears. It's worked out from the career each time it's asked for, and never
 * saved.
 *
 * @param seed   what the script's variety comes from, made from the season and the club, so the moment looks the same
 *               every time it's watched
 * @param ground the ground in full, its sky and light included, because a season's moment comes with no match to
 *               take them from
 * @param kit    what the club's side wears
 */
public record SeasonScene(Kind kind, int seed, MomentGround ground, Kit kit) {

    /** What a club did in a season that is worth a moment. */
    public enum Kind {
        /** Its division won, for which there is a shield to lift. */
        LEAGUE,
        /** The cup won. */
        CUP,
        /** Promotion without the title, which has no trophy: the side does a lap of honour instead. */
        PROMOTION;

        /**
         * @return whether the captain has a trophy to lift
         */
        public boolean trophy() {
            return this != PROMOTION;
        }
    }

    public SeasonScene {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(ground, "ground");
        Objects.requireNonNull(kit, "kit");
    }
}
