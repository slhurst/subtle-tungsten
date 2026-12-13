package org.merrihurst.subtletungsten.model.league;

import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.Objects;
import java.util.Optional;

/**
 * A head groundsperson, who prepares a club's pitches. Like a player they're employed by a club or free, and age, get
 * better and then worse, and retire. Unlike one they're named only for the user's sake, so they needn't be told apart
 * by name.
 *
 * @param skill      from 1 to 100: how well they prepare the pitch that's asked of them
 * @param specialism the type of pitch they prepare best, if they have one
 * @param record     the pitches they've prepared, and how often they gave what was asked
 */
public record Groundsperson(int id, String name, int age, int skill, Optional<PitchType> specialism,
                            PitchRecord record) {

    public static final int MIN_SKILL = 1;
    public static final int MAX_SKILL = 100;

    public Groundsperson {
        Objects.requireNonNull(name, "name");
        specialism = specialism == null ? Optional.empty() : specialism;
        record = record == null ? PitchRecord.NONE : record;
        if (skill < MIN_SKILL || skill > MAX_SKILL) {
            throw new IllegalArgumentException("A skill of " + skill + " is outside 1 to 100");
        }
    }

    /**
     * @return them a year older and with the given skill, which is kept within its range
     */
    public Groundsperson aged(int newSkill) {
        return new Groundsperson(id, name, age + 1, Math.clamp(newSkill, MIN_SKILL, MAX_SKILL), specialism, record);
    }

    public Groundsperson withRecord(PitchRecord newRecord) {
        return new Groundsperson(id, name, age, skill, specialism, newRecord);
    }

    /**
     * @param pitches   every pitch they've prepared for a fixture
     * @param requested those a particular type was asked for
     * @param granted   those that came out as asked
     */
    public record PitchRecord(int pitches, int requested, int granted) {
        public static final PitchRecord NONE = new PitchRecord(0, 0, 0);
    }
}
