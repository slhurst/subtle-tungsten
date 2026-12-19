package org.merrihurst.career.motorsport;

import java.util.List;

import org.merrihurst.career.coaches.CoachRoles;
import org.merrihurst.career.honours.SeasonHonours;
import org.merrihurst.career.model.CoachRole;
import org.merrihurst.career.sport.Glossary;
import org.merrihurst.career.sport.Sport;

/**
 * A minimal motorsport, the proof of {@code docs/sports-framework.md}'s phase 9: a sport unlike cricket, played on the
 * career's seams, which shows where they don't fit. It's the test kit of the core and never a game.
 */
final class Motorsport {

    /**
     * A team manager, who keeps the drivers' form up, and a race engineer. Declared before the sport, which takes them.
     */
    static final CoachRoles COACHES = new CoachRoles(
            new CoachRole("MANAGER", "Team manager", "Racecraft comes on"),
            List.of(new CoachRole("ENGINEER", "Race engineer", "Pace comes on")));

    static final Sport SPORT = new Sport("motorsport", Ladder.PYRAMID, List.of(Ladder.GRAND_PRIX),
            RaceCalendar.INSTANCE, Championship.INSTANCE, Championship.CONSTRUCTORS, Championship.DRIVERS_CHAMPIONSHIP,
            DriverModel.INSTANCE, Fitness.INSTANCE, Cockpits.INSTANCE,
            Drivers.INSTANCE, Timing.INSTANCE,
            new Glossary("The engineers work on each driver's racecraft and set the car up for the next circuit.",
                    "Drivers", new Glossary.SponsorLines("keen to be seen at the races", "its founder raced in %d")),
            COACHES,
            List.of(Garage.SLOT), List.of(new Workshop()), SeasonHonours.NONE, List.of());

    private Motorsport() {
    }
}
