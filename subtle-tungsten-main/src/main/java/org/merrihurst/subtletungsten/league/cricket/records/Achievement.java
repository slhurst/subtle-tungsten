package org.merrihurst.subtletungsten.league.cricket.records;

/**
 * A goal that rewards trying something ({@code docs/achievements.md}). Those of a season are found from the manager's
 * CV; those of a match can't be, as a season's matches aren't kept, so they're saved as they happen ({@link Feat}).
 * The constants' names are saved in careers, so they must never change.
 */
public enum Achievement {
    CHAMPIONS(Kind.SEASON, "Champions", "Win a league title."),
    PROMOTION(Kind.SEASON, "Going up", "Win promotion."),
    CUP_WINNERS(Kind.SEASON, "Silverware", "Win the cup."),
    THE_DOUBLE(Kind.SEASON, "The double", "Win a league title and the cup in one season."),
    BOUNCE_BACK(Kind.SEASON, "Bounce back", "Be relegated, and win promotion with the same club the next season."),
    THREE_IN_A_ROW(Kind.SEASON, "Dynasty", "Win three titles in a row."),
    ABOVE_STATION(Kind.SEASON, "Above your station", "Finish four places or more above the board's target."),
    FROM_THE_NATIONAL_LEAGUE(Kind.SEASON, "From the bottom up", "Take a National League club to the top division."),
    LOYAL_SERVANT(Kind.SEASON, "Loyal servant", "Manage one side for ten seasons."),

    INNINGS_VICTORY(Kind.MATCH, "By an innings", "Win a match by an innings."),
    FOLLOW_ON(Kind.MATCH, "Turning the tables", "Win a match after following on."),
    TEN_WICKETS(Kind.MATCH, "Without loss", "Win by ten wickets."),
    LAST_WICKET(Kind.MATCH, "Last pair standing", "Win by one wicket."),
    BY_A_WHISKER(Kind.MATCH, "By a whisker", "Win by fewer than five runs."),
    DEFEND_UNDER_120(Kind.MATCH, "Backs to the wall", "Defend under 120 in a T20."),
    CHASE_300(Kind.MATCH, "No total too big", "Chase 300 or more to win a one-day match."),
    DOUBLE_HUNDRED(Kind.MATCH, "Double hundred", "Have a batter score 200."),
    T20_HUNDRED(Kind.MATCH, "Ton in a hurry", "Have a batter score a hundred in a T20."),
    SEVEN_WICKETS(Kind.MATCH, "Seven up", "Have a bowler take seven wickets in an innings."),
    RECORD_BREAKERS(Kind.MATCH, "Record breakers", "Have your side or one of its players break a career record.");

    /**
     * How an achievement is found.
     */
    public enum Kind {
        SEASON, MATCH
    }

    private final Kind kind;
    private final String title;
    private final String description;

    Achievement(Kind kind, String title, String description) {
        this.kind = kind;
        this.title = title;
        this.description = description;
    }

    public Kind kind() {
        return kind;
    }

    public String title() {
        return title;
    }

    public String description() {
        return description;
    }
}
