package org.merrihurst.career.coaches;

import org.merrihurst.career.model.CoachRole;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The coaches a sport's clubs employ, one in each role: a head coach, who also lifts the side's form in every event,
 * and the others, who each bring on what the sport's player model says they do. Cricket's are its batting and bowling
 * coaches; a motorsport's might be a race engineer.
 * <p>
 * The roles' order is the order coaches are drawn in, so a sport mustn't change it without expecting its careers to
 * play differently.
 *
 * @param head   the head coach
 * @param others the rest, in their order
 */
public record CoachRoles(CoachRole head, List<CoachRole> others) {

    public CoachRoles {
        Objects.requireNonNull(head, "head");
        others = List.copyOf(others);
        Set<String> keys = new HashSet<>();
        keys.add(head.key());
        for (CoachRole role : others) {
            if (!keys.add(role.key())) {
                throw new IllegalArgumentException("Two coaching roles are " + role.key());
            }
        }
    }

    /**
     * @return every role, the head coach first
     */
    public List<CoachRole> all() {
        List<CoachRole> all = new ArrayList<>(others.size() + 1);
        all.add(head);
        all.addAll(others);
        return List.copyOf(all);
    }

    /**
     * @return the role with the key
     * @throws IllegalArgumentException if the sport has none
     */
    public CoachRole named(String key) {
        return all().stream().filter(r -> r.key().equals(key)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No coaching role is " + key));
    }
}
