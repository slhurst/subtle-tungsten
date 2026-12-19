package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.model.league.Fixture;

/**
 * Why the world stopped: the next thing the user has to decide, or has arrived at. Continuing is only possible once any
 * decision that blocks it has been made. A later feature that needs the user's say adds a case here, and a rule in
 * {@code CareerService} for when it comes up, without changing how the world moves.
 */
public sealed interface Decision {

    /**
     * Whether Continue must wait for the user.
     */
    boolean blocking();

    /**
     * One of the user's own fixtures is next, and they must say whether to play it or have it simulated.
     */
    record OwnFixture(Fixture fixture) implements Decision {
        @Override
        public boolean blocking() {
            return true;
        }
    }

    /**
     * The user has started their fixture's match, which isn't finished.
     */
    record AwaitingMatch(Fixture fixture, long matchId) implements Decision {
        @Override
        public boolean blocking() {
            return true;
        }
    }

    /**
     * A new season's pre-season has begun: the schedule is made, sponsors and the board have had their say and the
     * transfer window is open.
     */
    record NewSeason(int season) implements Decision {
        @Override
        public boolean blocking() {
            return false;
        }
    }

    /**
     * The mid-season transfer window is in its last week.
     */
    record WindowClosing(int week) implements Decision {
        @Override
        public boolean blocking() {
            return false;
        }
    }

    /**
     * A club has bid for one of the user's players, which they can accept, refuse or counter until the window shuts.
     */
    record BidReceived(int playerId, int buyerClubId, long fee) implements Decision {
        @Override
        public boolean blocking() {
            return false;
        }
    }

    /**
     * Some of the user's players' contracts run out at the end of the season, which is the last chance to renew them.
     */
    record ContractsExpiring(int players) implements Decision {
        @Override
        public boolean blocking() {
            return false;
        }
    }

    /**
     * The board has sacked the user.
     */
    record Sacked(int clubId) implements Decision {
        @Override
        public boolean blocking() {
            return false;
        }
    }

    /**
     * A club has offered the user a job.
     */
    record JobOffered(int clubId) implements Decision {
        @Override
        public boolean blocking() {
            return false;
        }
    }

    /**
     * Sponsors have made offers for slots the club has vacant. They wait for the user until the week is played, when the
     * club's commercial staff take the best of each.
     */
    record SponsorOffers(int clubId, int slots) implements Decision {
        @Override
        public boolean blocking() {
            return false;
        }
    }

    /**
     * Work on the ground has finished.
     */
    record BuildingFinished(int clubId, String what) implements Decision {
        @Override
        public boolean blocking() {
            return false;
        }
    }

    /**
     * A bank loan is in its last weeks, or has just been paid off.
     *
     * @param weeksLeft the instalments to go, 0 if it's repaid
     */
    record LoanDue(int clubId, long outstanding, int weeksLeft) implements Decision {
        @Override
        public boolean blocking() {
            return false;
        }
    }

    /**
     * The user's club has played this week, so Continue stops for the hub to show how before it goes on to the next
     * match.
     *
     * @param season the season of the week played
     * @param week   the week played
     */
    record OwnWeekPlayed(int season, int week) implements Decision {
        @Override
        public boolean blocking() {
            return false;
        }
    }

    /**
     * Nothing needs the user: the world has played as far as one call goes without something to say. Another call
     * carries on.
     */
    record Paused(int season, int week) implements Decision {
        @Override
        public boolean blocking() {
            return false;
        }
    }
}
