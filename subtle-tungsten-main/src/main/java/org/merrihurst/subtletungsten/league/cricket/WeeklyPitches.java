package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.NewsItem;
import org.merrihurst.subtletungsten.league.career.SeasonDeduction;
import org.merrihurst.subtletungsten.league.career.WeeklyStep;
import org.merrihurst.subtletungsten.league.competition.PointsDeduction;
import org.merrihurst.subtletungsten.league.cricket.FixtureSimulator;
import org.merrihurst.subtletungsten.league.cricket.groundspeople.Groundstaff;
import org.merrihurst.subtletungsten.league.cricket.groundspeople.PitchInspector;
import org.merrihurst.subtletungsten.league.versus.Sides;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.Groundsperson;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The week's pitches after the cricket: each goes on the record of the groundsperson who prepared it, the inspector
 * looks at those that made for cricket over too soon, and the requests for the fixtures played are forgotten. A pitch
 * is worked out again from the order it was prepared to, which draws as the fixture did.
 */
public final class WeeklyPitches implements WeeklyStep {

    @Override
    public Career apply(Career career, Week week) {
        Groundstaff staff = career.extension(Groundstaff.EXTENSION);
        List<SeasonDeduction> deductions = new ArrayList<>(career.competition().deductions());
        Set<Long> played = new HashSet<>();
        Map<Long, Pitches.Order> orders = orders(week);
        for (Fixture fixture : week.fixtures()) {
            FixtureResult result = week.results().get(fixture.id());
            if (result == null) {
                continue;
            }
            played.add(fixture.id());
            Pitches.Order order = Objects.requireNonNull(orders.get(fixture.id()),
                    () -> "no pitch order for fixture " + fixture.id());
            if (order.groundsperson() == null) {
                continue;
            }
            PitchType prepared = order.surface(FixtureSimulator.seedFor(career.seed(), fixture.id())).type();
            staff = staff.withPerson(recorded(staff.person(order.groundsperson().id()).orElseThrow(), order,
                    prepared));
            Optional<PointsDeduction> deduction = PitchInspector.inspect(fixture, result, prepared,
                    offences(deductions, week.season(), Sides.home(fixture)));
            if (deduction.isPresent()) {
                deductions.add(new SeasonDeduction(week.season(), deduction.get()));
                week.news().add(new NewsItem(week.season(), week.week(), "The pitch inspector has docked "
                        + week.clubs().club(Sides.home(fixture)).name() + " " + deduction.get().points()
                        + " points for the " + Pitches.label(prepared) + " they prepared against "
                        + week.clubs().club(Sides.away(fixture)).name()));
            }
        }
        Career recorded = career.withExtension(Groundstaff.EXTENSION, staff.withRequests(staff.requests().without(played)));
        return deductions.size() == career.competition().deductions().size() ? recorded
                : recorded.withCompetition(career.competition().withDeductions(deductions));
    }

    private static Groundsperson recorded(Groundsperson person, Pitches.Order order, PitchType prepared) {
        Groundsperson.PitchRecord record = person.record();
        boolean asked = order.request().asked().isPresent();
        boolean granted = order.request().asked().filter(prepared::equals).isPresent();
        return person.withRecord(new Groundsperson.PitchRecord(record.pitches() + 1,
                record.requested() + (asked ? 1 : 0), record.granted() + (granted ? 1 : 0)));
    }

    /**
     * @return how many times the club's pitch has been marked down in the season
     */
    static int offences(List<SeasonDeduction> deductions, int season, int clubId) {
        return (int) deductions.stream().filter(d -> d.season() == season && d.deduction().clubId() == clubId
                && PitchInspector.REASON.equals(d.deduction().reason())).count();
    }

    /**
     * @return how each of the week's fixtures had its pitch ordered, by fixture id: from the career the week's fixtures
     * were set up from, and for the user's own from the career as the week began, as the pick page showed them, so
     * that a pitch is the one it was prepared to whatever the week changed afterwards
     */
    private static Map<Long, Pitches.Order> orders(Week week) {
        Map<Long, Pitches.Order> orders = new HashMap<>(Pitches.of(week.setUp(), week.clubs(), week.fixtures()));
        Career start = week.start();
        orders.putAll(Pitches.of(start, week.clubs().of(start), week.fixtures().stream()
                .filter(f -> start.own().stream().anyMatch(o -> o.fixtureId() == f.id())).toList()));
        return orders;
    }
}
