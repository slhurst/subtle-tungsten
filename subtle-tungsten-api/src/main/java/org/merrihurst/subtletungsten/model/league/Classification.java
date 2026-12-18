package org.merrihurst.subtletungsten.model.league;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Set;

/**
 * How the entrants of an event finished: the order they finished in, and whether the event was played to a finish at
 * all. It is what the career's core knows of a result, whatever the sport. A race orders a whole field; a cricket
 * fixture is the two-entrant case, with the winner first, or both sharing first place when the match was tied, drawn
 * or not finished. What an ending is called in a sport (a draw, a no result) is the sport's to say from the status.
 *
 * @param status how far the event got
 * @param places the entrants, from first place down; entrants who share a place are listed together in it, in no
 *               order that means anything, so they're kept in order of id. Every
 *               entrant is in exactly one place, so an entrant that didn't finish a race is in a place of its own at
 *               the back.
 */
public record Classification(Status status, List<List<Integer>> places) {

    public enum Status {
        /** Played to a finish, so its places were earned. */
        FINISHED,
        /**
         * Started but not finished, so no one won: the entrants are level, or, where a sport keeps an order for an
         * event stopped early, in the order they were in when it stopped.
         */
        UNFINISHED,
        /** Abandoned before it started. */
        NOT_STARTED
    }

    public Classification {
        Objects.requireNonNull(status, "status");
        // Those sharing a place are in no order, so they're kept in one, and equal classifications are equal records
        places = places.stream().map(place -> place.stream().sorted().toList()).toList();
        if (places.isEmpty()) {
            throw new IllegalArgumentException("An event has entrants");
        }
        Set<Integer> seen = new HashSet<>();
        for (List<Integer> place : places) {
            if (place.isEmpty()) {
                throw new IllegalArgumentException("A place has no one in it");
            }
            for (int entrant : place) {
                if (!seen.add(entrant)) {
                    throw new IllegalArgumentException(entrant + " is placed twice");
                }
            }
        }
        if (status == Status.NOT_STARTED && places.size() > 1) {
            throw new IllegalArgumentException("An event that never started has no order: " + places);
        }
    }

    /**
     * @return entrants in the order given, from first to last
     */
    public static Classification finished(int... order) {
        List<List<Integer>> places = new ArrayList<>();
        for (int entrant : order) {
            places.add(List.of(entrant));
        }
        return new Classification(Status.FINISHED, places);
    }

    /**
     * @return an event that ended with the status given with every entrant level
     */
    public static Classification level(Status status, int... entrants) {
        return new Classification(status, List.of(Arrays.stream(entrants).boxed().toList()));
    }

    /**
     * @return every entrant, from first place down
     */
    public List<Integer> entrants() {
        return places.stream().flatMap(List::stream).toList();
    }

    public boolean includes(int entrant) {
        return places.stream().anyMatch(place -> place.contains(entrant));
    }

    /**
     * @return the place the entrant finished in, from 1, counting those who share a place as one, as a table does
     * @throws IllegalArgumentException if they weren't in it
     */
    public int placeOf(int entrant) {
        int position = 1;
        for (List<Integer> place : places) {
            if (place.contains(entrant)) {
                return position;
            }
            position += place.size();
        }
        throw new IllegalArgumentException(entrant + " wasn't in the event");
    }

    /**
     * @return the entrant that finished first alone, if the event was finished and someone did
     */
    public OptionalInt winner() {
        return status == Status.FINISHED && places.getFirst().size() == 1
                ? OptionalInt.of(places.getFirst().getFirst()) : OptionalInt.empty();
    }

    /**
     * @return whether the event was finished and the entrant won it outright
     */
    public boolean won(int entrant) {
        OptionalInt winner = winner();
        return winner.isPresent() && winner.getAsInt() == entrant;
    }

    /**
     * @return whether the event was finished and the entrant ended behind someone; false for one who wasn't in it
     */
    public boolean lost(int entrant) {
        return status == Status.FINISHED && includes(entrant) && placeOf(entrant) > 1;
    }

    /**
     * @return whether it was finished with no one ahead of anyone, as in a tied match
     */
    public boolean tied() {
        return status == Status.FINISHED && places.size() == 1;
    }

    /**
     * @return whether there was a winner
     */
    public boolean decided() {
        return winner().isPresent();
    }
}
