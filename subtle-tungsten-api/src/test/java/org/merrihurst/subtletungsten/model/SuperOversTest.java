package org.merrihurst.subtletungsten.model;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Difficulty;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SuperOversTest {

    private final Team you = Teams.numbered("You", 1, "You", (i, b) -> b.keeper(i == 1));
    private final Team them = Teams.numbered("Them", 2, "Them", (i, b) -> b.keeper(i == 1));

    private Match tied(TieBreak.Rule rule) {
        return new Match(5, ImmutableList.of(), you, them, MatchType.TWENTY_OVER)
                .withTieBreak(new TieBreak(rule, null))
                .withInnings(innings(them, MatchType.TWENTY_OVER, 120, 5, 20))
                .withInnings(innings(you, MatchType.TWENTY_OVER, 120, 7, 20));
    }

    private Innings innings(Team batting, MatchType type, int runs, int wickets, int overs) {
        return InningsFixtures.innings(batting, batting.equals(you) ? them : you, type)
                .runs(runs).wickets(wickets).overs(overs).build();
    }

    private Match played(Match superOver, int first, int second) {
        Team batting = superOver.nextBattingTeam();
        Match one = superOver.withInnings(innings(batting, MatchType.SUPER_OVER, first, 0, 1));
        return one.withInnings(innings(superOver.opponentOf(batting), MatchType.SUPER_OVER, second, 0, 1));
    }

    @Test
    void onlyATieIsSettledAndOnlyWhereTheMatchSaysSo() {
        assertFalse(new SuperOvers(tied(TieBreak.Rule.STANDS), List.of()).due());
        SuperOvers offered = new SuperOvers(tied(TieBreak.Rule.MAY_BE_SETTLED), List.of());
        assertTrue(offered.due());
        assertFalse(offered.awaited());
        assertTrue(new SuperOvers(tied(TieBreak.Rule.MUST_BE_SETTLED), List.of()).awaited());
        Match won = new Match(5, ImmutableList.of(), you, them, MatchType.TWENTY_OVER)
                .withTieBreak(new TieBreak(TieBreak.Rule.MUST_BE_SETTLED, null))
                .withInnings(innings(them, MatchType.TWENTY_OVER, 120, 5, 20))
                .withInnings(innings(you, MatchType.TWENTY_OVER, 110, 7, 20));
        assertFalse(new SuperOvers(won, List.of()).due());
        assertThrows(IllegalStateException.class, () -> new SuperOvers(won, List.of()).next(6));
    }

    @Test
    void aSuperOverNeverHasAPinkBall() {
        Match superOver = new SuperOvers(tied(TieBreak.Rule.MUST_BE_SETTLED), List.of()).next(6);
        assertFalse(superOver.dayNight());
        assertFalse(superOver.weatherNow().light().pinkBall());
    }

    @Test
    void aMatchGivenANewIdKeepsItsDifficultyAndWhatHappensToATie() {
        Match match = tied(TieBreak.Rule.MUST_BE_SETTLED).withDifficulty(Difficulty.HARD).withId(9);
        assertEquals(9, match.id());
        assertEquals(Difficulty.HARD, match.difficulty());
        assertEquals(TieBreak.Rule.MUST_BE_SETTLED, match.tieBreak().rule());
    }

    @Test
    void theSideThatBattedSecondBatsFirstAndTheWinnerSettlesTheMatch() {
        Match match = tied(TieBreak.Rule.MUST_BE_SETTLED);
        SuperOvers none = new SuperOvers(match, List.of());
        Match superOver = none.next(6);
        assertEquals(you, superOver.nextBattingTeam());
        assertEquals(MatchType.SUPER_OVER, superOver.type());
        assertEquals(1, superOver.maxOversForNextInnings());

        SuperOvers underWay = SuperOvers.of(match, List.of(match, superOver));
        assertEquals(superOver, underWay.underWay().orElseThrow());
        assertTrue(underWay.awaited());
        assertThrows(IllegalStateException.class, () -> underWay.next(7));

        SuperOvers settled = new SuperOvers(match, List.of(played(superOver, 8, 12)));
        assertEquals(them, settled.winner().orElseThrow());
        assertFalse(settled.awaited());
        assertEquals("Match tied (Them won the super over)", settled.summary());
        assertEquals("Them won the super over", settled.played().getFirst().result().summary());
        assertEquals("Match tied", none.summary());
    }

    @Test
    void itsWeatherIsTheMatchsWindAndAllWithoutTheRain() {
        Match match = tied(TieBreak.Rule.MUST_BE_SETTLED);
        MatchWeather weather = new MatchWeather(List.of(Weather.Sky.OVERCAST), true,
                List.of(new Stoppage(Stoppage.Cause.RAIN, 5, 2)), 1.5, List.of(new Wind(12, 40)));
        Match wet = new Match(match.id(), match.inningses(), you, them, match.type(), match.toss(), weather)
                .withTieBreak(match.tieBreak());

        assertEquals(new MatchWeather(List.of(Weather.Sky.OVERCAST), true, List.of(), 1.5,
                        List.of(new Wind(12, 40))),
                new SuperOvers(wet, List.of()).next(6).weather());
    }

    @Test
    void anotherFollowsATiedOneWithTheOrderReversedUntilThereHaveBeenEnough() {
        Match match = tied(TieBreak.Rule.MUST_BE_SETTLED);
        List<Match> played = new ArrayList<>();
        for (int i = 0; i < SuperOvers.MOST; i++) {
            Match next = new SuperOvers(match, played).next(6 + i);
            assertEquals(i + 1, next.superOver().number());
            assertEquals(i % 2 == 0 ? you : them, next.nextBattingTeam());
            played.add(played(next, 6, 6));
            assertEquals("Super over tied", played.getLast().result().summary());
        }
        SuperOvers all = new SuperOvers(match, played);
        assertTrue(all.allTied());
        assertFalse(all.due());
        assertEquals("Match tied (as were 3 super overs)", all.summary());
    }

    @Test
    void whoeverBowledOneCannotBowlTheNext() {
        Match match = tied(TieBreak.Rule.MUST_BE_SETTLED);
        Match first = played(new SuperOvers(match, List.of()).next(6), 6, 6);
        Player bowler = first.inningses().getFirst().getOvers().getFirst().bowler();

        Match second = new SuperOvers(match, List.of(first)).next(7);

        assertEquals(Set.of(bowler.name()), second.superOver().side(them).haveBowled());
        Innings innings = second.keepingToItsRules(new Innings(them, second.battingSide(you), _ -> false, second.type()));
        assertTrue(innings.isBarred(bowler));
        assertTrue(innings.hasBowledOutAllowance(bowler));
        assertEquals(Set.of(bowler), innings.getCannotBowl());
    }

    @Test
    void aBatterOutInOneCannotBatInTheNextUnlessTooFewAreLeft() {
        Match match = tied(TieBreak.Rule.MUST_BE_SETTLED);
        Match next = new SuperOvers(match, List.of()).next(6);
        Match first = next.withInnings(innings(next.nextBattingTeam(), MatchType.SUPER_OVER, 4, 1, 1))
                .withInnings(innings(them, MatchType.SUPER_OVER, 4, 0, 1));
        SuperOver.Side side = new SuperOvers(match, List.of(first)).next(7).superOver().side(you);
        assertEquals(1, side.cannotBat().size());
        assertTrue(new SuperOvers(match, List.of(first)).next(7).superOver().best(you).stream()
                .noneMatch(p -> side.cannotBat().contains(p.name())));
    }

    @Test
    void theNamedBattersOpenAndOnlyTheyMayBat() {
        Match superOver = new SuperOvers(tied(TieBreak.Rule.MUST_BE_SETTLED), List.of()).next(6);
        List<String> named = List.of(you.players().get(7).name(), you.players().get(2).name(),
                you.players().get(5).name());
        Match ready = superOver.withTieBreak(new TieBreak(TieBreak.Rule.STANDS, superOver.superOver().naming(you, named)));
        Innings innings = ready.keepingToItsRules(new Innings(them, ready.battingSide(you), _ -> false, ready.type()));

        assertEquals(named, innings.getBatters().stream().map(Player::name).toList());
        assertEquals(11, innings.getBattingTeam().players().size());
        assertEquals(2, innings.getWicketsToLose());
        assertEquals(named, innings.copyAt(0, null, _ -> false).getBatters().stream().map(Player::name).toList());
    }

    @Test
    void threeDifferentPlayersOfTheSideMustBeNamed() {
        SuperOver rules = new SuperOvers(tied(TieBreak.Rule.MUST_BE_SETTLED), List.of()).next(6).superOver();
        String one = you.players().get(0).name();
        String two = you.players().get(1).name();
        assertThrows(IllegalArgumentException.class, () -> rules.naming(you, List.of(one, two)));
        assertThrows(IllegalArgumentException.class, () -> rules.naming(you, List.of(one, two, two)));
        assertThrows(IllegalArgumentException.class, () -> rules.naming(you, List.of(one, two, "Nobody")));
        assertThrows(IllegalArgumentException.class, () -> rules.side(Teams.numbered("Us", 3, "Us", (_, b) -> b)));
        assertThrows(IllegalArgumentException.class, () -> new SuperOver(1, 0, 1, rules.sides()));
        assertThrows(IllegalArgumentException.class, () -> new SuperOver(1, 1, 9, rules.sides()));
    }

    @Test
    void nobodyChoosesASuperOverAsAFormatButASavedOneIsRead() {
        assertFalse(List.of(MatchType.values()).contains(MatchType.SUPER_OVER));
        assertEquals(MatchType.SUPER_OVER, MatchType.valueOf("SUPER_OVER"));
        assertEquals(1, MatchType.SUPER_OVER.reviewsPerInnings());
    }
}
