package org.merrihurst.subtletungsten.match;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.toclient.Highlight;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.engine.moment.Moment;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.MomentGround;
import org.merrihurst.subtletungsten.engine.moment.MomentThreshold;
import org.merrihurst.subtletungsten.engine.moment.Occasion;
import org.merrihurst.subtletungsten.engine.moment.Stakes;
import org.merrihurst.subtletungsten.match.MatchService.RequestRefused;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HighlightsTest extends MatchFixture {

    private final Highlights highlights = new Highlights(service);

    /**
     * A T20 in which You make 18 for 1 (sixes off the first ball, the eighth and the last, and the fifteenth bowls the
     * striker), and Them pass it with three sixes and a single off the 21st ball.
     *
     * @return the match, and the moments sent with their scripts as it was played at the setting
     */
    private Played quietMatch(MomentThreshold setting) {
        int[] bowled = {0, 0};
        ballCalculator = d -> {
            boolean yours = d.batter().name().startsWith("You");
            int ball = bowled[yours ? 0 : 1]++;
            Set<Integer> sixes = yours ? Set.of(0, 7, 119) : Set.of(0, 7, 13);
            if (sixes.contains(ball)) {
                return new BallResult(6, false, d.batter(), null);
            }
            if (yours && ball == 14) {
                return new BallResult(0, true, d.batter(), WicketType.BOWLED);
            }
            return new BallResult(!yours && ball == 20 ? 1 : 0, false, d.batter(), null);
        };
        long id = newMatch(MatchType.TWENTY_OVER);
        return new Played(id, MatchPlayer.playOut(service, setup, client, id, setting));
    }

    private record Played(long id, List<MatchPlayer.Live> live) {
    }

    /** A T20 in which every ball of both innings is hit for six, so it's tied on its last ball. */
    private long busyMatch() {
        ballCalculator = d -> new BallResult(6, false, d.batter(), null);
        long id = newMatch(MatchType.TWENTY_OVER);
        MatchPlayer.playOut(service, setup, client, id, MomentThreshold.OFF);
        return id;
    }

    private static List<String> told(List<Highlight> reel) {
        return reel.stream().map(h -> h.innings() + ":" + h.ball() + " " + h.moment().kind()).toList();
    }

    private static RequestRefused.Reason refused(Supplier<?> request) {
        return assertThrows(RequestRefused.class, request::get).reason();
    }

    @Test
    void theReelIsTheMatchsMomentsInOrderAcrossItsInnings() {
        long id = quietMatch(MomentThreshold.OFF).id();
        List<Highlight> reel = highlights.reel(client, id, MomentThreshold.EVERY_WICKET_AND_SIX);
        assertEquals(List.of("1:0.1 SIX", "1:1.2 SIX", "1:2.3 WICKET", "1:19.6 SIX", "2:0.1 SIX", "2:1.2 SIX",
                "2:2.2 SIX", "2:3.3 RESULT"), told(reel));
        assertTrue(reel.stream().allMatch(h -> h.scripted() && h.moment().script() == null),
                "the list says which can be played, but leaves the scripts to be asked for");
    }

    @Test
    void onlyTheMatchsLastBallIsItsResult() {
        long id = quietMatch(MomentThreshold.OFF).id();
        List<Highlight> reel = highlights.reel(client, id, MomentThreshold.EVERY_WICKET_AND_SIX);
        assertEquals(List.of(reel.getLast()),
                reel.stream().filter(h -> h.moment().kind().equals(Moment.Kind.RESULT.name())).toList());
        Highlight endOfFirst = reel.get(3);
        assertEquals("SIX", endOfFirst.moment().kind(), "the first innings' last ball ended nothing");
    }

    @Test
    void aHighlightSaysWhatItsCaptionNeeds() {
        long id = quietMatch(MomentThreshold.OFF).id();
        Highlight wicket = highlights.reel(client, id, MomentThreshold.EVERY_WICKET_AND_SIX).get(2);
        assertEquals(1, wicket.innings());
        assertEquals(3, wicket.over());
        assertEquals(3, wicket.delivery());
        assertEquals("", wicket.inningsName(), "a side of a T20 bats once, so its innings needs no number");
        assertEquals("You", wicket.battingTeam());
        assertEquals("You 12/1", wicket.where());
        assertEquals("Wicket", wicket.title());
        assertEquals("12/1", wicket.score());
        assertEquals(wicket.ball() + " " + wicket.bowler() + " to You1", wicket.matchup());
        assertEquals(wicket.matchup() + ": WICKET! You1 b " + wicket.bowler(), wicket.caption());
        assertEquals(55, wicket.moment().weight());
    }

    @Test
    void aHighlightHasTheScoreEitherSideOfIt() {
        long id = quietMatch(MomentThreshold.OFF).id();
        List<Highlight> reel = highlights.reel(client, id, MomentThreshold.EVERY_WICKET_AND_SIX);
        assertEquals(new MatchState.Scoreline("You 12/0 (2.2 ov)", "You 12/1 (2.3 ov)"), reel.get(2).moment().scoreline(),
                "nobody is chasing in the first innings");
        assertEquals(new MatchState.Scoreline("Them 6/0 (1.1 ov), need 13 runs from 113 balls",
                "Them 12/0 (1.2 ov), need 7 runs from 112 balls"), reel.get(5).moment().scoreline());
        assertEquals(new MatchState.Scoreline("Them 18/0 (3.2 ov), need 1 run from 100 balls", "Them 19/0 (3.3 ov)"),
                reel.getLast().moment().scoreline(), "once it's won there's nothing left to need");
    }

    @Test
    void theReelHasOnlyTheKindOfMomentChosen() {
        long id = quietMatch(MomentThreshold.OFF).id();
        assertEquals(List.of("1:2.3 WICKET"), told(highlights.reel(client, id,
                new HighlightChoice(MomentThreshold.BIG_MOMENTS, HighlightChoice.Kinds.WICKETS, null))),
                "a reel isn't padded with moments of other kinds");
        assertEquals(List.of("1:0.1 SIX", "1:1.2 SIX", "1:19.6 SIX", "2:0.1 SIX", "2:1.2 SIX", "2:2.2 SIX"),
                told(highlights.reel(client, id, new HighlightChoice(MomentThreshold.EVERY_WICKET_AND_SIX,
                        HighlightChoice.Kinds.BOUNDARIES, null))));
        assertEquals(List.of("2:3.3 RESULT"), told(highlights.reel(client, id,
                new HighlightChoice(MomentThreshold.BIG_MOMENTS, HighlightChoice.Kinds.MILESTONES, null))));
    }

    @Test
    void theReelHasOnlyTheInningsChosen() {
        long id = quietMatch(MomentThreshold.OFF).id();
        assertEquals(List.of("2:0.1 SIX", "2:1.2 SIX", "2:2.2 SIX", "2:3.3 RESULT"), told(highlights.reel(client, id,
                new HighlightChoice(MomentThreshold.EVERY_WICKET_AND_SIX, HighlightChoice.Kinds.ALL, 2))));
        assertEquals(List.of(), highlights.reel(client, id,
                new HighlightChoice(MomentThreshold.BIG_MOMENTS, HighlightChoice.Kinds.ALL, 3)),
                "a match has no moments in an innings it didn't have");
    }

    @Test
    void theReelHasOnlyThePlayerChosen() {
        long id = quietMatch(MomentThreshold.OFF).id();
        Highlight wicket = highlights.reel(client, id, MomentThreshold.EVERY_WICKET_AND_SIX).get(2);
        HighlightChoice bowler = new HighlightChoice(HighlightChoice.Size.EVERY_WICKET_AND_SIX,
                HighlightChoice.Kinds.ALL, null, wicket.bowler(), HighlightChoice.Length.STANDARD);
        List<Highlight> theirs = highlights.reel(client, id, bowler);
        assertTrue(theirs.contains(wicket));
        assertTrue(theirs.stream().allMatch(h -> h.bowler().equals(wicket.bowler())
                || h.batter().equals(wicket.bowler())), "what they bowled, and what they faced in their own innings");
        assertEquals(List.of("1:0.1 SIX", "1:2.3 WICKET"), told(highlights.reel(client, id,
                new HighlightChoice(HighlightChoice.Size.EVERY_WICKET_AND_SIX, HighlightChoice.Kinds.ALL, null,
                        "You1", HighlightChoice.Length.STANDARD))), "who hit the first six and was bowled");
        assertEquals(List.of(), highlights.reel(client, id, new HighlightChoice(HighlightChoice.Size.BIG_MOMENTS,
                HighlightChoice.Kinds.ALL, null, "Nobody", null)));
    }

    @Test
    void theEndPageIsOfferedThePlayersWithMoments() {
        long id = quietMatch(MomentThreshold.OFF).id();
        Highlights.Offer offer = highlights.offer(client, id);
        assertEquals(highlights.reel(client, id, HighlightChoice.DEFAULT), offer.reel());
        assertEquals(List.of("You", "Them"), offer.sides().stream().map(Highlights.Side::team).toList());
        List<String> yours = offer.sides().getFirst().players();
        assertTrue(yours.contains("You1") && yours.indexOf("You1") < yours.indexOf("You2"),
                "listed in the side's order");
        Highlight wicket = highlights.reel(client, id, MomentThreshold.EVERY_WICKET_AND_SIX).get(2);
        assertTrue(offer.sides().getLast().players().contains(wicket.bowler()), "who bowled the wicket");
        assertTrue(offer.sides().getLast().players().stream().noneMatch(p -> p.startsWith("You")));
    }

    @Test
    void theReelIsAsLongAsChosen() {
        long id = busyMatch();
        assertEquals(6, highlights.reel(client, id, new HighlightChoice(HighlightChoice.Size.EVERY_WICKET_AND_SIX,
                HighlightChoice.Kinds.ALL, null, null, HighlightChoice.Length.SHORT)).size());
        List<Highlight> longer = highlights.reel(client, id, new HighlightChoice(HighlightChoice.Size.EVERY_WICKET_AND_SIX,
                HighlightChoice.Kinds.ALL, null, null, HighlightChoice.Length.LONG));
        assertEquals(HighlightChoice.Length.LONG.most(), longer.size());
        List<Highlight> biggest = highlights.reel(client, id, new HighlightChoice(HighlightChoice.Size.BIGGEST,
                HighlightChoice.Kinds.ALL, null, null, HighlightChoice.Length.LONG));
        assertTrue(biggest.size() >= Highlights.FEWEST && biggest.size() < longer.size());
        assertTrue(biggest.stream().allMatch(h -> h.moment().weight() >= 85), "hundreds and the result, not fifties");
    }

    @Test
    void theTurningPointsAreTheBallsThatSwungItAndTheResult() {
        long id = quietMatch(MomentThreshold.OFF).id();
        assertEquals(List.of("2:3.3 RESULT"), told(highlights.reel(client, id,
                new HighlightChoice(MomentThreshold.BIG_MOMENTS, HighlightChoice.Kinds.TURNING_POINTS, null))),
                "nothing swung a match this one-sided but the end of it");
    }

    @Test
    void anInningsIsNamedAsTheSidesOwn() {
        // A Test in which each side hits its first ball of each innings for six, and then loses a wicket every ball
        int[] bowled = {0};
        ballCalculator = d -> bowled[0]++ % 11 == 0 ? new BallResult(6, false, d.batter(), null)
                : new BallResult(0, true, d.batter(), WicketType.BOWLED);
        long id = newMatch(MatchType.TEST);
        MatchPlayer.playOut(service, setup, client, id, MomentThreshold.OFF);
        var match = service.match(client, id);
        assertEquals(4, match.inningses().size());
        String first = match.inningses().getFirst().getBattingTeam().name();
        String second = match.inningses().get(1).getBattingTeam().name();
        assertEquals(List.of(first + ", 1st innings", second + ", 1st innings", first + ", 2nd innings",
                        second + ", 2nd innings"),
                List.of(0, 1, 2, 3).stream().map(i -> Highlights.sideInnings(match, i)).toList());
        List<Highlight> third = highlights.reel(client, id, new HighlightChoice(MomentThreshold.EVERY_WICKET_AND_SIX,
                HighlightChoice.Kinds.ALL, 3));
        assertTrue(!third.isEmpty() && third.stream().allMatch(h -> h.inningsName().equals("2nd innings")
                && h.battingTeam().equals(first)), "the match's 3rd innings is the side's 2nd");
    }

    @Test
    void aMatchWithFewBigMomentsShowsItsHeaviestFew() {
        long id = quietMatch(MomentThreshold.OFF).id();
        List<String> heaviest = List.of("1:0.1 SIX", "1:2.3 WICKET", "2:3.3 RESULT");
        assertEquals(heaviest, told(highlights.reel(client, id, MomentThreshold.BIG_MOMENTS)),
                "only the result is a big moment, so the wicket and the first of the sixes join it");
        assertEquals(heaviest, told(highlights.reel(client, id, MomentThreshold.OFF)),
                "a reel is asked for, so a user who watches nothing as they play gets the default");
    }

    @Test
    void aLongReelIsCutToItsHeaviestMoments() {
        long id = busyMatch();
        List<Highlight> reel = highlights.reel(client, id, MomentThreshold.EVERY_WICKET_AND_SIX);
        assertEquals(Highlights.MOST, reel.size());
        assertEquals(reel.stream().sorted(Comparator.comparingInt(Highlight::innings)
                .thenComparingInt(Highlight::over).thenComparingInt(Highlight::delivery)).toList(), reel);
        assertTrue(reel.stream().allMatch(h -> h.moment().weight() >= 75), "fifties and hundreds, not every six");
        assertEquals("RESULT", reel.getLast().moment().kind());
        assertEquals("The result", reel.getLast().title());
    }

    @Test
    void aHighlightIsTheMomentThatWasShownAsItWasBowled() {
        Played played = quietMatch(MomentThreshold.EVERY_WICKET_AND_SIX);
        List<Highlight> reel = highlights.reel(client, played.id(), MomentThreshold.EVERY_WICKET_AND_SIX);
        assertEquals(8, played.live().size());
        assertEquals(played.live(), reel.stream().map(h -> {
            Highlight whole = highlights.one(client, played.id(), h.innings(), h.over(), h.delivery());
            assertNotNull(whole.moment().script());
            assertEquals(h, whole.withoutScript());
            return new MatchPlayer.Live(whole.innings(), whole.over(), whole.delivery(), whole.moment());
        }).toList());
    }

    @Test
    void aMatchThatIsAnOccasionHasItsStakesAndItsGroundInTheReel() {
        long id = quietMatch(MomentThreshold.OFF).id();
        Occasion cupTie = new Occasion(new MomentGround(55), null, null, false, new Stakes(30));
        Highlights dressed = new Highlights(service, (_, _) -> cupTie);

        assertEquals(8, dressed.reel(client, id, MomentThreshold.BIG_MOMENTS).size(),
                "every six and the wicket are big moments with a cup riding on them");
        assertEquals(55 + 30, dressed.reel(client, id, MomentThreshold.BIG_MOMENTS).get(2).moment().weight());
        assertEquals(55 + 30, dressed.one(client, id, 1, 3, 3).moment().weight());
        assertEquals(55, dressed.stage(client, id).setting().ground().boundaryM());
        assertEquals(Occasion.PLAIN.boundaryM(), highlights.stage(client, id).setting().ground().boundaryM());
        assertEquals("Them", dressed.stage(client, id).battingTeam(), "who batted last, whose kit is the batting one");
        assertEquals(RequestRefused.Reason.NOT_FOUND, refused(() -> dressed.stage(UUID.randomUUID(), id)));
    }

    @Test
    void onlyAFinishedMatchOfTheClientsHasHighlights() {
        long id = quietMatch(MomentThreshold.OFF).id();
        UUID stranger = UUID.randomUUID();
        assertEquals(RequestRefused.Reason.NOT_FOUND, refused(() -> highlights.reel(client, id + 1, MomentThreshold.DEFAULT)));
        assertEquals(RequestRefused.Reason.NOT_FOUND, refused(() -> highlights.reel(stranger, id, MomentThreshold.DEFAULT)));
        assertEquals(RequestRefused.Reason.NOT_FOUND, refused(() -> highlights.one(stranger, id, 1, 1, 1)));

        long unfinished = newMatch(MatchType.TWENTY_OVER);
        assertEquals(RequestRefused.Reason.CONFLICT, refused(() -> highlights.reel(client, unfinished, MomentThreshold.DEFAULT)));
        setup.startInnings(client, unfinished, you.id(), them.id());
        service.handle(client, unfinished, at(unfinished), new MatchCommand.NextOver());
        assertEquals(RequestRefused.Reason.CONFLICT, refused(() -> highlights.one(client, unfinished, 1, 1, 1)));
    }

    @Test
    void onlyABallWithAScriptCanBeAskedFor() {
        long id = quietMatch(MomentThreshold.OFF).id();
        assertEquals("SIX", highlights.one(client, id, 1, 1, 1).moment().kind());
        assertEquals(RequestRefused.Reason.NOT_FOUND, refused(() -> highlights.one(client, id, 1, 1, 2)), "a dot ball");
        for (int[] nowhere : new int[][]{{0, 1, 1}, {3, 1, 1}, {1, 0, 1}, {1, 21, 1}, {1, 1, 0}, {1, 1, 7}, {2, 5, 1}}) {
            assertEquals(RequestRefused.Reason.NOT_FOUND,
                    refused(() -> highlights.one(client, id, nowhere[0], nowhere[1], nowhere[2])));
        }
    }

    private static MatchState.Ball ball(String symbol, boolean wicket) {
        return new MatchState.Ball(1, 1, "Bowler", "Batter", symbol, wicket, wicket ? "Batter" : null,
                wicket ? "run out" : null, null, 0, 0, "0.1", null, null, null);
    }

    @Test
    void aBallsOutcomeIsWordedAsTheInningsPageWordsIt() {
        assertEquals("no run", Highlights.outcome(ball(".", false)));
        assertEquals("1 run", Highlights.outcome(ball("1", false)));
        assertEquals("3 runs", Highlights.outcome(ball("3", false)));
        assertEquals("FOUR", Highlights.outcome(ball("4", false)));
        assertEquals("SIX", Highlights.outcome(ball("6", false)));
        assertEquals("wide", Highlights.outcome(ball("1wd", false)));
        assertEquals("wide, 5 runs", Highlights.outcome(ball("5wd", false)));
        assertEquals("no-ball, 1 run", Highlights.outcome(ball("1nb", false)));
        assertEquals("1 bye", Highlights.outcome(ball("1b", false)));
        assertEquals("4 leg byes", Highlights.outcome(ball("4lb", false)));
        assertEquals("5 penalty runs", Highlights.outcome(ball("5p", false)));
        assertEquals("WICKET! Batter run out", Highlights.outcome(ball("W", true)));
        assertEquals("1 run, then WICKET! Batter run out", Highlights.outcome(ball("1W", true)));
    }

    @Test
    void everyKindOfMomentAndInningsHasItsWords() {
        assertEquals(List.of("The result", "Record", "Milestone", "Review", "Retired hurt", "Wicket", "Six", "Four",
                        "Dropped", "Turning point"),
                List.of(Moment.Kind.values()).stream().map(Highlights::title).toList());
        assertEquals(List.of("1st innings", "2nd innings", "3rd innings", "4th innings"),
                List.of(1, 2, 3, 4).stream().map(Highlights::inningsName).toList());
    }
}
