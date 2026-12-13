package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.FixtureSimulator;
import org.merrihurst.subtletungsten.league.groundspeople.Groundstaff;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.Groundsperson;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Adds the week's pitches to the records of the groundspeople who prepared them, and forgets the requests for the
 * fixtures played. A pitch is worked out again from the order it was prepared to, which draws as the fixture did.
 */
final class WeeklyPitches implements WeeklyStep {

    @Override
    public Career apply(Career career, Week week) {
        Groundstaff staff = career.groundstaff();
        Set<Long> played = new HashSet<>();
        for (Fixture fixture : week.fixtures()) {
            if (!week.results().containsKey(fixture.id())) {
                continue;
            }
            played.add(fixture.id());
            Pitches.Order order = Objects.requireNonNull(week.pitches().get(fixture.id()),
                    () -> "no pitch order for fixture " + fixture.id());
            if (order.groundsperson() == null) {
                continue;
            }
            PitchType prepared = order.surface(FixtureSimulator.seedFor(career.seed(), fixture.id())).type();
            Groundsperson person = staff.person(order.groundsperson().id()).orElseThrow();
            Groundsperson.PitchRecord record = person.record();
            boolean asked = order.request().asked().isPresent();
            boolean granted = order.request().asked().filter(prepared::equals).isPresent();
            staff = staff.withPerson(person.withRecord(new Groundsperson.PitchRecord(record.pitches() + 1,
                    record.requested() + (asked ? 1 : 0), record.granted() + (granted ? 1 : 0))));
        }
        return career.withGroundstaff(staff.withRequests(staff.requests().without(played)));
    }
}
