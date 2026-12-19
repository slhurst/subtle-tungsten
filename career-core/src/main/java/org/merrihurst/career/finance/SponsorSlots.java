package org.merrihurst.career.finance;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The kinds of sponsorship a sport's clubs sell. Cricket's add a T20 shirt and boundary boards to the core's; a
 * motorsport's a car's livery.
 * <p>
 * Their order is the order a club's vacant slots are offered in, and each slot's offers are drawn in turn, so a sport
 * mustn't change it without expecting its careers to play differently.
 *
 * @param all every kind, in their order
 */
public record SponsorSlots(List<SlotType> all) {

    public SponsorSlots {
        all = List.copyOf(all);
        if (all.isEmpty()) {
            throw new IllegalArgumentException("A sport's clubs sell at least one kind of sponsorship");
        }
        Set<String> keys = new HashSet<>();
        for (SlotType type : all) {
            if (!keys.add(type.key())) {
                throw new IllegalArgumentException("Two kinds of sponsorship are " + type.key());
            }
        }
    }

    /**
     * @return where the kind comes among the sport's, from 0, as an enum's ordinal was
     * @throws IllegalArgumentException if the sport has none
     */
    public int place(SlotType type) {
        int place = all.indexOf(type);
        if (place < 0) {
            throw new IllegalArgumentException("No kind of sponsorship is " + type.key());
        }
        return place;
    }

    /**
     * @return the kind with the key
     * @throws IllegalArgumentException if the sport has none
     */
    public SlotType named(String key) {
        return all.stream().filter(t -> t.key().equals(key)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No kind of sponsorship is " + key));
    }
}
