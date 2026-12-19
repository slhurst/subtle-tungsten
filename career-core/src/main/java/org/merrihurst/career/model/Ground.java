package org.merrihurst.career.model;

import java.util.List;
import java.util.Objects;

/**
 * A club's home ground, as it is now: the static data says how it starts, and a career builds on it.
 *
 * @param clubId   the club that plays there
 * @param facilities the standard of the club's own building, where its players change, train and are brought on,
 *                   from 1 (a shed) to 5, which its sport names
 *                   ({@link org.merrihurst.career.sport.Glossary#facilities()})
 * @param playing  how the ground plays, which only its sport reads: cricket's pitch and rope
 */
public record Ground(int clubId, String name, List<Stand> stands, boolean floodlights, int facilities,
                     int hospitalityBoxes, Playing playing) {

    /**
     * How a ground plays, the sport's own: the career keeps it and builds on the stands around it, and only the sport
     * reads it back. Cricket's is its pitch's leaning and where the rope is.
     */
    public interface Playing {
        /**
         * A ground nothing of the sport reads, such as a team's factory. It holds nothing to save: a sport whose
         * careers are saved maps {@code Playing} to its own record, as cricket's app does, and its grounds hold that.
         */
        Playing NONE = new Playing() {
        };
    }

    public Ground {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(playing, "playing");
        stands = List.copyOf(stands);
    }

    /**
     * A home that isn't a ground the sport plays on, for a sport whose clubs keep one, such as a team's factory.
     */
    public static Ground venue(int clubId, String name, List<Stand> stands) {
        return new Ground(clubId, name, stands, false, 1, 0, Playing.NONE);
    }

    public int capacity() {
        return stands.stream().mapToInt(Stand::capacity).sum();
    }
}
