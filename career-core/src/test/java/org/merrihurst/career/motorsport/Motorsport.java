package org.merrihurst.career.motorsport;

import java.util.List;

import org.merrihurst.career.honours.SeasonHonours;
import org.merrihurst.career.sport.Glossary;
import org.merrihurst.career.sport.Sport;

/**
 * A minimal motorsport, the proof of {@code docs/sports-framework.md}'s phase 9: a sport unlike cricket, played on the
 * career's seams, which shows where they don't fit. It's the test kit of the core and never a game.
 */
final class Motorsport {

    static final Sport SPORT = new Sport("motorsport", Ladder.PYRAMID, List.of(Ladder.GRAND_PRIX),
            RaceCalendar.INSTANCE, Championship.INSTANCE, Championship.CONSTRUCTORS, Championship.DRIVERS_CHAMPIONSHIP,
            DriverModel.INSTANCE, Fitness.INSTANCE, Cockpits.INSTANCE,
            Drivers.INSTANCE, Timing.INSTANCE,
            new Glossary("The engineers work on each driver's racecraft and set the car up for the next circuit.",
                    new Glossary.SponsorLines("keen to be seen at the races", "its founder raced in %d")),
            List.of(Garage.SLOT), List.of(new Workshop()), SeasonHonours.NONE, List.of());

    private Motorsport() {
    }
}
