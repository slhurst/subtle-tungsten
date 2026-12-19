package org.merrihurst.subtletungsten.league.motorsport;

import java.util.random.RandomGenerator;

import org.merrihurst.subtletungsten.league.squad.PlayerModel;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

/**
 * How a driver develops: quicker each winter while young and racing, slower once past thirty-three.
 */
final class DriverModel implements PlayerModel {

    static final DriverModel INSTANCE = new DriverModel();

    @Override
    public int fullSeason() {
        return RaceCalendar.ROUNDS;
    }

    @Override
    public LeaguePlayer winter(LeaguePlayer player, Season season, RandomGenerator random) {
        Driver driver = (Driver) player.athlete();
        int age = player.age() + 1;
        int gain;
        if (age <= 26) {
            int headroom = Math.max(0, player.potential() - driver.ability());
            gain = (int) Math.round(headroom * (0.15 + 0.25 * season.appearances() / (double) fullSeason()))
                    + random.nextInt(3) - 1;
        } else if (age <= 33) {
            gain = random.nextInt(3) - 1;
        } else {
            gain = -1 - random.nextInt(3);
        }
        return new LeaguePlayer(player.id(), driver.improvedBy(gain, gain / 2), age, player.nationality(),
                player.overseas(), player.potential(), player.category(), player.acclaim());
    }

    @Override
    public boolean retires(LeaguePlayer player, int seasonsUnsigned, RandomGenerator random) {
        return player.age() >= 40 || seasonsUnsigned >= 2 || player.age() >= 35 && random.nextInt(3) == 0;
    }

    @Override
    public boolean pastPeak(LeaguePlayer player) {
        return player.age() > 33;
    }
}
