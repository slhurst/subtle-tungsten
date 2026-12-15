package org.merrihurst.subtletungsten.model.league;

import java.util.Objects;

/**
 * A coach, who helps a club's players reach their potential and keeps them in form. Like a groundsperson they're
 * employed by a club or free, and age, get better and then worse, and retire.
 *
 * @param skill from 1 to 100: how much good they do, judged against what's usual at the club's level
 */
public record Coach(int id, String name, int age, CoachRole role, int skill) {

    public static final int MIN_SKILL = 1;
    public static final int MAX_SKILL = 100;

    public Coach {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(role, "role");
        if (skill < MIN_SKILL || skill > MAX_SKILL) {
            throw new IllegalArgumentException("A skill of " + skill + " is outside 1 to 100");
        }
    }

    /**
     * @return them a year older and with the given skill, which is kept within its range
     */
    public Coach aged(int newSkill) {
        return new Coach(id, name, age + 1, role, Math.clamp(newSkill, MIN_SKILL, MAX_SKILL));
    }
}
