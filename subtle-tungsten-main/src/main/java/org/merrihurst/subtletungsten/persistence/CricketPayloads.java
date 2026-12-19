package org.merrihurst.subtletungsten.persistence;

import org.merrihurst.career.honours.Honour;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.Ground;
import org.merrihurst.career.model.PlayerPerformance;
import org.merrihurst.subtletungsten.league.cricket.CricketFigures;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.merrihurst.subtletungsten.league.cricket.SeasonReview;
import org.merrihurst.subtletungsten.model.ground.CricketGround;
import tools.jackson.databind.JacksonModule;
import tools.jackson.databind.module.SimpleModule;

/**
 * What the career's core keeps of a sport without naming it, read back as cricket's: a result's detail, a player's
 * figures, a season's review and how a ground plays. The save holds no type, as this app plays cricket alone.
 */
public final class CricketPayloads {

    private CricketPayloads() {
    }

    public static JacksonModule module() {
        return new SimpleModule("Cricket")
                .addAbstractTypeMapping(FixtureResult.Detail.class, ScoreSummary.class)
                .addAbstractTypeMapping(PlayerPerformance.Figures.class, CricketFigures.class)
                .addAbstractTypeMapping(Honour.Review.class, SeasonReview.class)
                .addAbstractTypeMapping(Ground.Playing.class, CricketGround.class);
    }
}
