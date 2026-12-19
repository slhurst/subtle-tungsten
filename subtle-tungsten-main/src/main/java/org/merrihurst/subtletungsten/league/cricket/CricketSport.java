package org.merrihurst.subtletungsten.league.cricket;

import java.util.List;

import org.merrihurst.subtletungsten.league.groundspeople.Groundstaff;
import org.merrihurst.subtletungsten.league.records.Feats;
import org.merrihurst.subtletungsten.league.records.Matchups;
import org.merrihurst.subtletungsten.league.records.RecordBook;
import org.merrihurst.subtletungsten.league.sport.Sport;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Cricket as the career's core asks it ({@link Sport}): the county pyramid, cricket's tables, players, line-ups and
 * figures, and its extensions (the groundspeople, the record book, the matchups and the feats).
 */
@Configuration(proxyBeanMethods = false)
public class CricketSport {

    /**
     * Cricket's rules, for code outside Spring; the bean is this same value.
     */
    public static final Sport SPORT = new Sport("cricket", CountyPyramid.PYRAMID, CricketTable.RULES,
            new CricketPlayerModel(), CricketConditioning.INSTANCE, CricketLineUp.INSTANCE, CricketAthletes.INSTANCE,
            CricketStatBook.INSTANCE, CricketGlossary.GLOSSARY,
            List.of(Groundstaff.EXTENSION, RecordBook.EXTENSION, Matchups.EXTENSION, Feats.EXTENSION));

    @Bean
    public Sport sport() {
        return SPORT;
    }
}
