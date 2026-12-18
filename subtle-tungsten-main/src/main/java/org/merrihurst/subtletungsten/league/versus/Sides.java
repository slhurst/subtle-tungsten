package org.merrihurst.subtletungsten.league.versus;

import org.merrihurst.subtletungsten.model.league.Fixture;

/**
 * A fixture read as two sides, one at home: the view only a two-sided sport has of an event's entrants. A fixture
 * lists its home side first, so this is the one place that knows what the order of its entrants means.
 */
public final class Sides {

    private Sides() {
    }

    /** The side at home, or the one named first at a neutral venue. */
    public static int home(Fixture fixture) {
        return twoSided(fixture).entrants().get(0);
    }

    /** The side away from home, or the one named second at a neutral venue. */
    public static int away(Fixture fixture) {
        return twoSided(fixture).entrants().get(1);
    }

    /** The side the given club plays. */
    public static int opponent(Fixture fixture, int clubId) {
        int home = home(fixture);
        int away = away(fixture);
        if (clubId == home) {
            return away;
        }
        if (clubId == away) {
            return home;
        }
        throw new IllegalArgumentException("Club " + clubId + " isn't in fixture " + fixture.id());
    }

    private static Fixture twoSided(Fixture fixture) {
        if (fixture.entrants().size() != 2) {
            throw new IllegalArgumentException("Fixture " + fixture.id() + " isn't between two sides: "
                    + fixture.entrants());
        }
        return fixture;
    }
}
