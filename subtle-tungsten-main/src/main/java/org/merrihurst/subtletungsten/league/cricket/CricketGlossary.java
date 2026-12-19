package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.sport.Glossary;
import org.merrihurst.subtletungsten.engine.Groundkeeping;

import java.util.List;

/**
 * Cricket's {@link Glossary}: the words the career's pages said themselves before they took them from the sport.
 */
public final class CricketGlossary {

    public static final Glossary GLOSSARY = new Glossary(
            "The batting and bowling coaches bring on what they coach, and the head coach the fielding and keeping, "
                    + "and the side's form in every match.",
            "Bowlers",
            share -> groundEffects(Groundkeeping.of(share)),
            new Glossary.SponsorLines("keen to be seen at the cricket", "its founder played for the county in %d"),
            "pavilion");

    private CricketGlossary() {
    }

    private static List<String> groundEffects(Groundkeeping keeping) {
        double reliability = keeping.reliability();
        if (keeping.isStandard()) {
            return List.of("The pitch comes out as its type should, and rain holds play up as long as usual.");
        }
        long rain = Math.round(Math.abs(1 - keeping.rainFactor()) * 100);
        String rainText = "Rain holds play up " + rain + "% " + (reliability > 1 ? "less" : "more") + " than usual.";
        String pitch = reliability > 1
                ? percent(reliability - 1) + "% of pitches have a crack or patch fewer than their type."
                : percent(1 - reliability) + "% of pitches have a crack or patch their type doesn't call for.";
        return List.of(pitch, rainText);
    }

    private static long percent(double share) {
        return Math.round(share * 100);
    }
}
