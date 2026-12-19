package org.merrihurst.career.model;

import java.util.Objects;

/**
 * What a coach is employed to do, as their sport names it. A club has one coach in each of its sport's roles
 * ({@link org.merrihurst.career.coaches.CoachRoles}), and a sport's player model asks how much each brings its
 * players on.
 *
 * @param key     what a save and a page's form call the role, unique among the sport's: cricket's "BATTING"
 * @param label   what a coach in the role is called, with a capital: "Batting coach". Motorsport: "Race engineer"
 * @param comesOn what the coach brings on, as the start of a sentence the page finishes with how fast: "Batting comes
 *                on". Motorsport: "Pace comes on"
 */
public record CoachRole(String key, String label, String comesOn) {

    public CoachRole {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(label, "label");
        Objects.requireNonNull(comesOn, "comesOn");
        if (key.isBlank()) {
            throw new IllegalArgumentException("A coaching role needs a key");
        }
    }

    @Override
    public String toString() {
        return key;
    }
}
