package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.squad.PlayerModel;
import org.springframework.stereotype.Component;

import java.util.random.RandomGenerator;

/**
 * Cricket's {@link PlayerModel}: its winters are {@link Development}'s and its ageing {@link Ageing}'s. It holds
 * nothing, so one serves every career.
 */
@Component
public final class CricketPlayerModel implements PlayerModel {

    @Override
    public int fullSeason() {
        return Development.FULL_SEASON;
    }

    @Override
    public LeaguePlayer winter(LeaguePlayer player, Season season, RandomGenerator random) {
        return Development.winter(player, season.appearances(), season.captained(), season.facilities(),
                season.fullTime(), season.coached(), random);
    }

    @Override
    public PlayingTime playingTime(LeaguePlayer older, Season season) {
        return Development.playingTime(older.age(), season.appearances());
    }

    @Override
    public boolean retires(LeaguePlayer player, int seasonsUnsigned, RandomGenerator random) {
        return Development.retires(player, seasonsUnsigned, random);
    }

    @Override
    public boolean pastPeak(LeaguePlayer player) {
        return player.age() > Ageing.of(Cricketer.player(player)).peak();
    }
}
