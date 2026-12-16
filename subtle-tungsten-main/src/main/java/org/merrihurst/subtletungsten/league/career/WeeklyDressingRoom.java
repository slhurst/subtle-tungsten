package org.merrihurst.subtletungsten.league.career;

/**
 * The week in the user's dressing room, after the market's business and the cricket have had their say.
 */
final class WeeklyDressingRoom implements WeeklyStep {

    @Override
    public Career apply(Career career, Week week) {
        return DressingRooms.afterWeek(career, week.news());
    }
}
