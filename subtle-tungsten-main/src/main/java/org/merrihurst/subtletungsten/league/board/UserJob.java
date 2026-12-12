package org.merrihurst.subtletungsten.league.board;

/**
 * A job the user has held, for their CV. It is open until the user leaves it or is sacked.
 *
 * @param fromSeason the season they took it up, and {@code fromWeek} the week (0 for the off-season)
 * @param toSeason   the season it ended in, or 0 while they still hold it
 * @param ending     how it ended, {@link JobEvent.Type#SACKED} or {@link JobEvent.Type#RESIGNED}, or {@code null}
 *                   while open
 */
public record UserJob(int clubId, int fromSeason, int fromWeek, int toSeason, int toWeek, JobEvent.Type ending) {

    public boolean open() {
        return ending == null;
    }

    /**
     * @return whether the job was held at any time in the season
     */
    public boolean covers(int season) {
        return season >= fromSeason && (open() || season <= toSeason);
    }

    public UserJob endedBy(int season, int week, JobEvent.Type how) {
        return new UserJob(clubId, fromSeason, fromWeek, season, week, how);
    }
}
