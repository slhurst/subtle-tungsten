package org.merrihurst.subtletungsten.league.cricket;

import java.util.List;

import org.merrihurst.career.competition.PlayerChampionship;
import org.merrihurst.career.market.SquadSizes;
import org.merrihurst.career.sport.Sport;
import org.merrihurst.subtletungsten.league.cricket.PointsSystem;
import org.merrihurst.subtletungsten.league.cricket.groundspeople.Groundstaff;
import org.merrihurst.subtletungsten.league.cricket.records.Feats;
import org.merrihurst.subtletungsten.league.cricket.records.Matchups;
import org.merrihurst.subtletungsten.league.cricket.records.Bests;
import org.merrihurst.subtletungsten.league.cricket.records.Splits;
import org.merrihurst.subtletungsten.league.cricket.records.RecordBook;
import org.merrihurst.subtletungsten.league.cricket.seconds.SecondElevenWeek;
import org.merrihurst.subtletungsten.league.cricket.seconds.SecondElevens;
import org.merrihurst.subtletungsten.league.cricket.rules.RuleMaking;
import org.merrihurst.subtletungsten.league.cricket.rules.Rulebook;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Cricket as the career's core asks it ({@link Sport}): the county pyramid, its three formats and its competitions,
 * cricket's tables, players, line-ups and figures, and its extensions (the groundspeople, the record book, the matchups,
 * the feats, the bests, the players' splits, the League's rulebook, the second elevens and the day-night round).
 */
@Configuration(proxyBeanMethods = false)
public class CricketSport {

    /**
     * Cricket's rules, for code outside Spring; the bean is this same value. Each rule keeps nothing between calls, so
     * the instances here needn't be the beans other classes are given. {@code CareerMapper} gives this constant, not the
     * bean, to every career it reads, so a test that swaps the bean still reads careers back as cricket's.
     */
    /**
     * A county's squad: an XI and two more who travel, a roster of 18 to 28, of whom the computer's clubs keep 22, at
     * least nine of them home players so that an XI with its two overseas players can always be picked, and fifteen on
     * full-time contracts in the League.
     */
    public static final SquadSizes SQUADS = new SquadSizes(11, 13, 18, 22, 28, 9, 15);

    public static final Sport SPORT = new Sport("cricket", CountyPyramid.PYRAMID, CricketFormats.ALL,
            CricketCompetitions.INSTANCE, CricketTable.RULES, PointsSystem.STANDARD,
            PlayerChampionship.NONE, new CricketPlayerModel(), CricketConditioning.INSTANCE,
            CricketLineUp.INSTANCE, SQUADS, CricketAthletes.INSTANCE,
            CricketStatBook.INSTANCE, CricketGlossary.GLOSSARY, CricketCoaches.ROLES, CricketSponsors.SLOTS,
            List.of(Groundstaff.EXTENSION, RecordBook.EXTENSION, Matchups.EXTENSION, Feats.EXTENSION,
                    Bests.EXTENSION, Splits.EXTENSION, Rulebook.EXTENSION, SecondElevens.EXTENSION,
                    DayNightRounds.EXTENSION),
            List.of(new WeeklyPitches(), new WeeklyOverRates(), new WeeklyConcededMatches(), new ResultsNews(),
                    new SecondElevenWeek()),
            CricketHonours.INSTANCE,
            List.of(Chronicle.INSTANCE, Groundskeepers.INSTANCE, RuleMaking.INSTANCE, DayNightRounds.HOOKS));

    @Bean
    public Sport sport() {
        return SPORT;
    }
}
