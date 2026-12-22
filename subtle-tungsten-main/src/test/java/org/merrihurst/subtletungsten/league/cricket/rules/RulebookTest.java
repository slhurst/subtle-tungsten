package org.merrihurst.subtletungsten.league.cricket.rules;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.PointsSystem;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RulebookTest {

    private static final RuleChange MORE_OVERSEAS = new RuleChange(2028, Rule.OVERSEAS, 2, 3);
    private static final RuleChange FEWER_T20S = new RuleChange(2029, Rule.T20_ROUNDS, 11, 10);
    private static final RuleChange BACK_TO_TWO = new RuleChange(2031, Rule.OVERSEAS, 3, 2);

    private static final Rulebook BOOK = Rulebook.EMPTY.with(MORE_OVERSEAS).with(FEWER_T20S).with(BACK_TO_TWO);

    @Test
    void aSeasonsRulesAreTheStandardOnesWithEveryChangeMadeForItOrBefore() {
        assertEquals(SeasonRules.STANDARD, BOOK.rules(2027));
        assertEquals(3, BOOK.rules(2028).maxOverseas());
        assertEquals(11, BOOK.rules(2028).rounds(CricketFormats.T20));
        assertEquals(3, BOOK.rules(2030).maxOverseas());
        assertEquals(10, BOOK.rules(2030).rounds(CricketFormats.T20));
        assertEquals(2, BOOK.rules(2031).maxOverseas());
        assertEquals(10, BOOK.rules(2040).rounds(CricketFormats.T20));
    }

    @Test
    void changesGivenOutOfOrderAreKeptInTheOrderOfTheirSeasons() {
        Rulebook shuffled = new Rulebook(List.of(BACK_TO_TWO, MORE_OVERSEAS, FEWER_T20S));
        assertEquals(BOOK, shuffled);
        assertEquals(2, shuffled.rules(2031).maxOverseas());
    }

    @Test
    void theChangesMadeBySeasonAreListedLatestFirst() {
        assertEquals(List.of(FEWER_T20S, MORE_OVERSEAS), BOOK.madeBy(2030));
        assertEquals(List.of(), BOOK.madeBy(2027));
    }

    @Test
    void theStandardRulesAreTheGamesAsItWasBeforeAnyChange() {
        SeasonRules rules = SeasonRules.STANDARD;
        assertEquals(2, rules.maxOverseas());
        assertSame(PointsSystem.STANDARD, rules.points(PointsSystem.STANDARD));
        assertEquals(8, rules.pitchPenalty(CricketFormats.FOUR_DAY));
        assertEquals(2, rules.pitchPenalty(CricketFormats.T20));
        CricketFormats.ALL.forEach(f -> assertEquals(11, rules.rounds(f)));
    }

    @Test
    void aChangedDrawIsPaidOnlyInTheFourDayGame() {
        PointsSystem points = SeasonRules.STANDARD.with(Rule.DRAW_POINTS, 6).points(PointsSystem.STANDARD);
        assertEquals(new PointsSystem.FormatPoints(12, 6, 6, 2), points.fourDay());
        assertEquals(PointsSystem.STANDARD.oneDay(), points.oneDay());
        assertEquals(PointsSystem.STANDARD.t20(), points.t20());
    }

    @Test
    void aHarsherInspectorDocksAQuarterAsMuchInALimitedOversMatch() {
        SeasonRules harsh = SeasonRules.STANDARD.with(Rule.PITCH_PENALTY, 12);
        assertEquals(12, harsh.pitchPenalty(CricketFormats.FOUR_DAY));
        assertEquals(3, harsh.pitchPenalty(CricketFormats.ONE_DAY));
        assertEquals(1, SeasonRules.STANDARD.with(Rule.PITCH_PENALTY, 4).pitchPenalty(CricketFormats.T20));
    }

    @Test
    void aRuleOutsideItsBoundsOrMissingIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> SeasonRules.STANDARD.with(Rule.OVERSEAS, 1));
        assertThrows(IllegalArgumentException.class, () -> SeasonRules.STANDARD.with(Rule.T20_ROUNDS, 12));
        Map<Rule, Integer> missing = new EnumMap<>(SeasonRules.STANDARD.values());
        missing.remove(Rule.DRAW_POINTS);
        assertThrows(IllegalArgumentException.class, () -> new SeasonRules(missing));
        assertThrows(IllegalArgumentException.class, () -> new RuleChange(2028, Rule.OVERSEAS, 2, 2));
        assertThrows(IllegalArgumentException.class, () -> new RuleChange(2028, Rule.OVERSEAS, 3, 4));
    }

    @Test
    void roundsAreTheSameOnlyIfEveryFormatsAre() {
        assertTrue(SeasonRules.STANDARD.sameRounds(BOOK.rules(2028)));
        assertTrue(!SeasonRules.STANDARD.sameRounds(BOOK.rules(2029)));
    }

    @Test
    void eachChangeSaysWhatItMeans() {
        assertEquals("an XI may field three overseas players, not two", MORE_OVERSEAS.describe());
        assertEquals("the T20 league is cut to 10 rounds, from 11", FEWER_T20S.describe());
        assertEquals("the four-day league goes back up to 10 rounds, from 9",
                new RuleChange(2030, Rule.FOUR_DAY_ROUNDS, 9, 10).describe());
        assertEquals("every club meets every other in its division in the one-day league again",
                new RuleChange(2030, Rule.ONE_DAY_ROUNDS, 10, 11).describe());
        assertEquals("a poor pitch costs 12 points in a four-day match, up from 8, and 3 in a limited-overs match",
                new RuleChange(2030, Rule.PITCH_PENALTY, 8, 12).describe());
        assertEquals("a poor pitch costs 4 points in a four-day match, down from 8, and 1 in a limited-overs match",
                new RuleChange(2030, Rule.PITCH_PENALTY, 8, 4).describe());
        assertEquals("a drawn four-day match is worth 5 points, not 4",
                new RuleChange(2030, Rule.DRAW_POINTS, 4, 5).describe());
        assertEquals("twelve", RuleChange.words(12));
        assertEquals("13", RuleChange.words(13));
        assertEquals("-1", RuleChange.words(-1));
    }

    @Test
    void theRulesAreSpeltOutFormatByFormat() {
        List<String> lines = BOOK.rules(2029).describe();
        assertEquals("An XI may field no more than three overseas players.", lines.get(0));
        assertTrue(lines.get(1).startsWith("A poor pitch costs the home side 8 points in a four-day match and 2 "),
                lines.get(1));
        assertEquals("Four-day matches: each club meets every other in its division once.", lines.get(2));
        assertEquals("T20 matches: no more than 10 rounds, so in a full division not every club meets every other.",
                lines.get(4));
    }
}
