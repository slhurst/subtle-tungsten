package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * How well a ground is kept, from what its club spends on groundstaff ({@code docs/grounds.md}): how reliably its
 * pitch comes out as its type should, and how quickly its covers and drainage get play going again after rain. It
 * decides nothing about a ball. At {@link #STANDARD}, what a club at its level ordinarily spends, everything is as it
 * was before groundstaff were counted, with nothing more drawn.
 *
 * @param reliability the spending against the standard: 1 at the standard, from 0 for none to {@link #MOST} at most
 */
public record Groundkeeping(double reliability) {

    /** Spending beyond twice the standard buys nothing more. */
    public static final double MOST = 2;

    /** What a club at its level ordinarily spends, which changes nothing. */
    public static final Groundkeeping STANDARD = new Groundkeeping(1);

    /**
     * How much shorter a rain stoppage is for each standard's worth spent above the standard, and longer below it.
     */
    static final double RAIN_PER_RELIABILITY = 0.3;

    public Groundkeeping {
        if (!(reliability >= 0 && reliability <= MOST)) {
            throw new IllegalArgumentException("Reliability is from 0 to " + MOST + ", not " + reliability);
        }
    }

    /**
     * @param spending the spending against the standard, which may be below nothing or beyond what buys anything,
     *                 but must be a number
     */
    public static Groundkeeping of(double spending) {
        double reliability = Math.clamp(spending, 0, MOST);
        return reliability == 1 ? STANDARD : new Groundkeeping(reliability);
    }

    public boolean isStandard() {
        return reliability == 1;
    }

    /**
     * How long rain keeps the players off, against the standard: shorter with better covers and drainage, and longer
     * with worse. Bad light is the sky's, and no groundstaff can shorten it.
     */
    public double rainFactor() {
        return 1 - RAIN_PER_RELIABILITY * (reliability - 1);
    }

    /**
     * @return the weather as this ground has it: each rain stoppage shortened or lengthened by whole overs, where it
     * starts, and never to nothing, as the covers take time to come off. Rounding means a shower of an over or two
     * gains nothing from spending, though neglect can lengthen it. One lengthened stops where the next begins,
     * which keeps its time. The weather is drawn first, so none of this draws anything
     */
    public MatchWeather weather(MatchWeather drawn) {
        if (isStandard() || drawn.stoppages().isEmpty()) {
            return drawn;
        }
        List<Stoppage> drawnStoppages = drawn.stoppages();
        List<Stoppage> kept = new ArrayList<>();
        for (int i = 0; i < drawnStoppages.size(); i++) {
            Stoppage stoppage = drawnStoppages.get(i);
            if (stoppage.cause() != Stoppage.Cause.RAIN) {
                kept.add(stoppage);
                continue;
            }
            int overs = Math.max(1, (int) Math.round(stoppage.overs() * rainFactor()));
            if (overs > stoppage.overs() && i + 1 < drawnStoppages.size()) {
                // The drawn stoppages don't overlap, so this leaves at least the drawn length
                overs = Math.min(overs, drawnStoppages.get(i + 1).from() - stoppage.from());
            }
            kept.add(new Stoppage(stoppage.cause(), stoppage.from(), overs));
        }
        return drawn.withStoppages(kept);
    }

    /**
     * How many features of each kind the pitch gets, settled before any is drawn. At the standard they're the
     * type's, with nothing drawn. Below it a crack or a low patch the type doesn't call for may come, and above it one
     * of the type's may be smoothed away, each the likelier the further the spending is from the standard. Either way
     * one number is drawn, and then the features as {@link PitchPreparation} draws them.
     */
    public Features features(PitchType type, RandomGenerator random) {
        Features usual = new Features(type.cracks(), type.lowPatches(), type.highSpots());
        if (isStandard()) {
            return usual;
        }
        double draw = random.nextDouble();
        if (reliability < 1) {
            // The one draw decides both whether a feature comes and which: a crack in the lower half of the chance
            double chance = 1 - reliability;
            if (draw >= chance) {
                return usual;
            }
            return draw < chance / 2 ? usual.withCracks(usual.cracks() + 1)
                    : usual.withLowPatches(usual.lowPatches() + 1);
        }
        if (draw >= reliability - 1) {
            return usual;
        }
        // Cracks go first, as the groundstaff can roll and water them out; a high spot only when there's nothing else
        if (usual.cracks() > 0) {
            return usual.withCracks(usual.cracks() - 1);
        }
        if (usual.lowPatches() > 0) {
            return usual.withLowPatches(usual.lowPatches() - 1);
        }
        return usual.highSpots() > 0 ? usual.withHighSpots(usual.highSpots() - 1) : usual;
    }

    /**
     * How many of each feature a pitch has.
     */
    public record Features(int cracks, int lowPatches, int highSpots) {
        public Features {
            if (cracks < 0 || lowPatches < 0 || highSpots < 0) {
                throw new IllegalArgumentException("A pitch can't have fewer than no features");
            }
        }

        Features withCracks(int count) {
            return new Features(count, lowPatches, highSpots);
        }

        Features withLowPatches(int count) {
            return new Features(cracks, count, highSpots);
        }

        Features withHighSpots(int count) {
            return new Features(cracks, lowPatches, count);
        }
    }
}
