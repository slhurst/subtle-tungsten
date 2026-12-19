package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.engine.Groundkeeping;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.finance.StaffBudget;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.ground.CricketGround;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.Ground;

/**
 * Where a fixture's cricket is played: the ground as a match keeps it, and how well it's kept.
 */
public final class Venues {

    private Venues() {
    }

    /**
     * @return the ground a fixture is played at, as its match keeps it: the home club's, or the cup's headquarters,
     * which belongs to neither side, for a fixture at a neutral venue
     */
    public static MatchGround venue(Clubs clubs, Fixture fixture) {
        Career career = clubs.career();
        Ground ground = clubs.ground(clubs.groundOwner(fixture));
        MatchGround venue = new MatchGround(ground.name(), CricketGround.of(ground).boundary(),
                career.sport().structure().host(fixture).stream().mapToLong(id -> id).findFirst());
        return ClubIds.categoryOf(fixture.entrants().getFirst()) == Category.WOMEN ? venue.forWomen() : venue;
    }

    /**
     * @return how well the ground a fixture is played at is kept, by what its club spends on groundstaff against its
     * division's standard. Headquarters and an amateur club's ground are kept as usual, as they have no budget
     */
    public static Groundkeeping groundkeeping(Clubs clubs, Fixture fixture) {
        Career career = clubs.career();
        int owner = clubs.groundOwner(fixture);
        StaffBudget staff = career.money().staff().get(ClubIds.clubOf(owner));
        Division division = career.competition().divisions().get(owner);
        return staff == null || division == null ? Groundkeeping.STANDARD : groundkeeping(staff, division);
    }

    /**
     * @return how well a club at this level keeps its ground with this budget: its groundstaff spending against the
     * division's standard, which is {@link Groundkeeping#STANDARD}
     */
    public static Groundkeeping groundkeeping(StaffBudget staff, Division division) {
        // Every division's standard is above nothing (StaffBudgetTest checks), so this is a number
        return Groundkeeping.of((double) staff.groundStaff() / StaffBudget.standard(division).groundStaff());
    }
}
