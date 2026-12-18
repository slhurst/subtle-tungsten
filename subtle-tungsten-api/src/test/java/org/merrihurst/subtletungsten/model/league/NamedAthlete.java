package org.merrihurst.subtletungsten.model.league;

import java.util.List;

/**
 * An athlete of no sport in particular, for tests of the career's records that don't care what a player can do: an
 * average player, in the one place a squad has, whom nobody would make captain.
 */
public record NamedAthlete(String name) implements Athlete {

    /** The only place a squad of no sport in particular has. */
    public enum Anywhere implements SquadPlace {
        ANYWHERE;

        @Override
        public int wanted() {
            return 11;
        }

        @Override
        public List<Anywhere> places() {
            return List.of(values());
        }
    }

    @Override
    public int ability() {
        return 50;
    }

    @Override
    public boolean essential() {
        return false;
    }

    @Override
    public SquadPlace place() {
        return Anywhere.ANYWHERE;
    }

    @Override
    public boolean captaincyRated() {
        return false;
    }

    @Override
    public double captaincyWorth(int misjudged) {
        return 0;
    }

    @Override
    public boolean goodCaptain(int misjudged) {
        return false;
    }
}
