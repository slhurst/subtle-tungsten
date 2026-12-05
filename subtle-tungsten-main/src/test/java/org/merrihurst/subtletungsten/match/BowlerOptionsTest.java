package org.merrihurst.subtletungsten.match;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.toclient.PlayControls;
import org.merrihurst.subtletungsten.api.dto.toclient.PlayControls.BowlerOption;
import org.merrihurst.subtletungsten.engine.BasedOnPreviousSpellBowlerChooser;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BowlerOptionsTest {

    private final Team you = team("You", 1);
    private final Team them = team("Them", 2);
    private final Player quick = you.players().get(10);
    private final Player other = you.players().get(9);

    private static Team team(String name, long id) {
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(new Player(name + i, new BattingAttributes(50), new BowlingAttributes(50), i == 1));
        }
        return new Team(players.build(), name, id);
    }

    private static Innings bowling(Team bowling, Team batting, MatchType type) {
        return new Innings(bowling, batting, overs -> false, type);
    }

    private void bowl(Innings innings, Player bowler) {
        Player striker = them.players().get(0);
        Player nonStriker = them.players().get(1);
        innings.addOver(new Over(bowler, ImmutableList.copyOf(Collections.nCopies(6, new BallResult(0, false, striker, null))),
                nonStriker, striker));
    }

    private PlayControls controls(Innings innings) {
        Match match = new Match(1, ImmutableList.of(innings), you, them, innings.getMatchType());
        return InningsView.of(match, new BasedOnPreviousSpellBowlerChooser()).controls();
    }

    private static BowlerOption option(PlayControls controls, Player bowler) {
        return controls.bowlers().stream().filter(o -> o.name().equals(bowler.name())).findFirst().orElseThrow();
    }

    private static BowlerOption only(List<BowlerOption> options) {
        assertEquals(1, options.size());
        return options.getFirst();
    }

    @Test
    void beforeABallIsBowledTheCaptainsPickIsOffered() {
        PlayControls controls = controls(bowling(you, them, MatchType.TWENTY_OVER));
        assertEquals(10, controls.bowlers().size(), "everyone but the wicketkeeper");
        BowlerOption offered = only(controls.bowlers().stream().filter(BowlerOption::offered).toList());
        assertTrue(offered.suggested());
        assertEquals(controls.suggestedBowler(), offered.name());
        assertEquals("Yet to bowl", offered.figures());
        assertEquals("4 overs left", offered.oversLeft());
        assertEquals("Fresh", offered.tiredness());
        assertEquals(0, offered.tirednessPercent());
        assertNull(offered.unavailable());
        assertNull(controls.milestone());
    }

    @Test
    void theBowlerFromThisEndIsOfferedAndTheLastCantBowl() {
        Innings innings = bowling(you, them, MatchType.TWENTY_OVER);
        bowl(innings, quick);
        bowl(innings, other);
        PlayControls controls = controls(innings);
        assertEquals(quick.name(), only(controls.bowlers().stream().filter(BowlerOption::offered).toList()).name());
        assertEquals("1-1-0-0", option(controls, quick).figures());
        assertEquals("3 overs left", option(controls, quick).oversLeft());
        assertEquals("Bowled the last over", option(controls, other).unavailable());
        assertNotEquals(other.name(), controls.suggestedBowler());
    }

    @Test
    void aBowlerWhoHasBowledTheirAllowanceIsBowledOut() {
        Innings innings = bowling(you, them, MatchType.TWENTY_OVER);
        for (int i = 0; i < 3; i++) {
            bowl(innings, quick);
            bowl(innings, other);
        }
        assertEquals("1 over left", option(controls(innings), quick).oversLeft());
        bowl(innings, quick);
        bowl(innings, other);
        BowlerOption out = option(controls(innings), quick);
        assertEquals("0 overs left", out.oversLeft());
        assertEquals("Bowled out", out.unavailable());
        assertFalse(out.offered());
    }

    @Test
    void theCaptainsPickCanAlwaysBowlSoARunOfOversIsNeverRefused() {
        Innings innings = bowling(you, them, MatchType.TWENTY_OVER);
        for (int over = 1; over <= 20; over++) {
            PlayControls controls = controls(innings);
            Player pick = you.players().stream().filter(p -> p.name().equals(controls.suggestedBowler()))
                    .findFirst().orElseThrow();
            assertNull(option(controls, pick).unavailable(), "over " + over);
            bowl(innings, pick);
        }
    }

    @Test
    void aFullGaugeIsWhereABowlerBecomesExhausted() {
        Innings innings = bowling(you, them, MatchType.TEST);
        for (int i = 0; i < 12; i++) {
            bowl(innings, quick);
            bowl(innings, other);
            BowlerOption option = option(controls(innings), quick);
            assertEquals(option.tirednessPercent() == 100, option.tiredness().startsWith("Exhausted"),
                    option.tirednessPercent() + "% " + option.tiredness());
        }
        assertEquals(100, option(controls(innings), quick).tirednessPercent());
    }

    @Test
    void aLongSpellTiresABowlerAndATestHasNoAllowance() {
        Innings innings = bowling(you, them, MatchType.TEST);
        for (int i = 0; i < 10; i++) {
            bowl(innings, quick);
            bowl(innings, other);
        }
        BowlerOption tired = option(controls(innings), quick);
        assertNull(tired.oversLeft());
        assertTrue(tired.tiredness().matches("(Tiring|Tired|Exhausted), rating down \\d+"), tired.tiredness());
        assertTrue(tired.tirednessPercent() > 0);
        assertEquals("Fresh", option(controls(innings), you.players().get(5)).tiredness());
    }

    @Test
    void tirednessIsDescribedByWhatItCosts() {
        assertEquals("Fresh", BowlerOptions.describe(0.4));
        assertEquals("Tiring, rating down 1", BowlerOptions.describe(0.5));
        assertEquals("Tired, rating down 4", BowlerOptions.describe(BowlerOptions.TIRED_AT));
        assertEquals("Exhausted, rating down 8", BowlerOptions.describe(BowlerOptions.EXHAUSTED_AT));
    }

    @Test
    void theBattingSideChoosesNoBowlers() {
        PlayControls controls = controls(bowling(them, you, MatchType.TWENTY_OVER));
        assertEquals(List.of(), controls.bowlers());
        assertNull(controls.suggestedBowler());
    }

    @Test
    void theReplyCarriesTheControls() {
        Innings innings = bowling(you, them, MatchType.TWENTY_OVER);
        Match match = new Match(1, ImmutableList.of(innings), you, them, MatchType.TWENTY_OVER);
        InningsView view = InningsView.of(match, new BasedOnPreviousSpellBowlerChooser());
        assertEquals(view.controls(), view.toMatchState().controls());
    }
}
