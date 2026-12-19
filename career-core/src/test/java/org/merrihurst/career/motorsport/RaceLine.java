package org.merrihurst.career.motorsport;

import org.merrihurst.career.model.PlayerPerformance;
import org.merrihurst.career.squad.CareerLine;

/**
 * A driver's career figures: starts, wins, podiums and points, added up from their races' payloads as cricket's
 * innings and runs are from its.
 */
record RaceLine(int matches, int wins, int podiums, int points) implements CareerLine {

    static RaceLine of(PlayerPerformance performance) {
        RaceFigures race = (RaceFigures) performance.figures();
        return new RaceLine(1, race.place() == 1 ? 1 : 0, race.finished() && race.place() <= 3 ? 1 : 0,
                race.points());
    }

    @Override
    public RaceLine plus(CareerLine other) {
        if (other.matches() == 0) {
            return this;
        }
        RaceLine race = (RaceLine) other;
        return new RaceLine(matches + race.matches, wins + race.wins, podiums + race.podiums, points + race.points);
    }
}
