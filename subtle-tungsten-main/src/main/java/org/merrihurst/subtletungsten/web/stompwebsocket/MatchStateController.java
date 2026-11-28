package org.merrihurst.subtletungsten.web.stompwebsocket;

import org.merrihurst.subtletungsten.BasedOnPreviousSpellBowlerChooser;
import org.merrihurst.subtletungsten.BowlerChooser;
import org.merrihurst.subtletungsten.InningsCalculator;
import org.merrihurst.subtletungsten.OverOutcome;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.api.dto.toserver.BatterAggression;
import org.merrihurst.subtletungsten.api.dto.toserver.MatchAction;
import org.merrihurst.subtletungsten.api.dto.toserver.NextBatter;
import org.merrihurst.subtletungsten.api.dto.toserver.NextOver;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Interval;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;
import org.merrihurst.subtletungsten.repository.MatchRepository;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.stereotype.Controller;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.UUID;

@Controller
public class MatchStateController {

    private final MatchRepository matchRepository;
    private final InningsCalculator inningsCalculator;
    private final BowlerChooser bowlerChooser = new BasedOnPreviousSpellBowlerChooser();

    public MatchStateController(MatchRepository matchRepository, InningsCalculator inningsCalculator) {
        this.matchRepository = matchRepository;
        this.inningsCalculator = inningsCalculator;
    }

    /**
     * Bowls the next over of the given match, with the bowler the user has chosen for their side. The client id always
     * comes from the session, never the payload, so one browser can't bowl in another's match. The reply goes only to
     * the session that sent the message.
     */
    @MessageMapping("/bowler")
    @SendToUser(destinations = "/queue/state", broadcast = false)
    public MatchState bowler(@Payload NextOver nextOver, SimpMessageHeaderAccessor headers) {
        return inInnings(headers, nextOver.matchId, (match, innings) -> {
            if (isPlayerBatting(match, innings)) {
                return MatchState.error("Your side is batting! The bowlers are chosen for you");
            }
            Player bowler = inXi(innings.getBowlingTeam(), nextOver.bowlerName);
            if (bowler == null) {
                return MatchState.error(nextOver.bowlerName + " isn't in the " + innings.getBowlingTeam().name()
                        + " XI! Please choose someone else");
            }
            return reply(match, inningsCalculator.calculateNextOver(innings, bowler));
        });
    }

    /**
     * Bowls the next over at the user's side, with the bowler chosen for the opposition. It stops when a wicket falls,
     * so the user can choose who goes in next.
     */
    @MessageMapping("/nextOver")
    @SendToUser(destinations = "/queue/state", broadcast = false)
    public MatchState nextOver(@Payload MatchAction action, SimpMessageHeaderAccessor headers) {
        return inInnings(headers, action.matchId, (match, innings) -> {
            if (!isPlayerBatting(match, innings)) {
                return MatchState.error("Your side is bowling! Please choose a bowler");
            }
            Player bowler = bowlerChooser.apply(innings.getBowlingTeam(), innings.getOvers());
            return reply(match, inningsCalculator.calculateNextOver(innings, bowler, true));
        });
    }

    /**
     * Sends in the user's choice of batter after a wicket, then bowls the rest of the over.
     */
    @MessageMapping("/nextBatter")
    @SendToUser(destinations = "/queue/state", broadcast = false)
    public MatchState nextBatter(@Payload NextBatter nextBatter, SimpMessageHeaderAccessor headers) {
        return inInnings(headers, nextBatter.matchId, (match, innings) -> {
            if (!isPlayerBatting(match, innings)) {
                return MatchState.error("Your side isn't batting");
            }
            Player batter = inXi(innings.getBattingTeam(), nextBatter.batterName);
            if (batter == null) {
                return MatchState.error(nextBatter.batterName + " isn't in the " + innings.getBattingTeam().name()
                        + " XI! Please choose someone still to bat");
            }
            return reply(match, inningsCalculator.sendInBatter(innings, batter, nextBatter.aggression));
        });
    }

    /**
     * Tells one of the user's batters at the crease how to play, from the next ball on.
     */
    @MessageMapping("/aggression")
    @SendToUser(destinations = "/queue/state", broadcast = false)
    public MatchState aggression(@Payload BatterAggression request, SimpMessageHeaderAccessor headers) {
        return inInnings(headers, request.matchId, (match, innings) -> {
            if (!isPlayerBatting(match, innings)) {
                return MatchState.error("Your side isn't batting");
            }
            if (innings.getStatus() == InningsStatus.COMPLETE) {
                return inningsComplete(match);
            }
            if (request.aggression == null) {
                return MatchState.error("Please choose attack, neutral or defend");
            }
            Player batter = inXi(innings.getBattingTeam(), request.batterName);
            if (batter == null || !(batter.equals(innings.nextStriker()) || batter.equals(innings.nextNonStriker()))) {
                return MatchState.error(request.batterName + " isn't at the crease");
            }
            innings.setAggression(batter, request.aggression);
            return toMatchState(match);
        });
    }

    /**
     * Declares the user's innings closed.
     */
    @MessageMapping("/declare")
    @SendToUser(destinations = "/queue/state", broadcast = false)
    public MatchState declare(@Payload MatchAction action, SimpMessageHeaderAccessor headers) {
        return inInnings(headers, action.matchId, (match, innings) -> {
            if (!isPlayerBatting(match, innings)) {
                return MatchState.error("Your side isn't batting");
            }
            return reply(match, inningsCalculator.declare(innings));
        });
    }

    /**
     * Says where the innings has got to, without changing it. The page asks whenever it connects, so it catches up
     * if a reply was lost, e.g. because the connection dropped after an over was bowled.
     */
    @MessageMapping("/state")
    @SendToUser(destinations = "/queue/state", broadcast = false)
    public MatchState state(@Payload MatchAction action, SimpMessageHeaderAccessor headers) {
        return inInnings(headers, action.matchId, (match, innings) ->
                innings.getStatus() == InningsStatus.COMPLETE ? inningsComplete(match) : toMatchState(match));
    }

    /**
     * Runs {@code action} on the latest innings of the session's match, holding the innings' lock throughout, so the
     * reply describes the innings as the action left it, not part way through another request.
     */
    private MatchState inInnings(SimpMessageHeaderAccessor headers, Long matchId, BiFunction<Match, Innings, MatchState> action) {
        Match match = findMatch(headers, matchId);
        if (match == null) {
            return noInnings(headers, matchId);
        }
        Innings innings = match.getLatestInnings();
        synchronized (innings) {
            return action.apply(match, innings);
        }
    }

    /**
     * @return the match, if this session has one with the given id and an innings has started in it, else {@code null}
     */
    private Match findMatch(SimpMessageHeaderAccessor headers, Long matchId) {
        UUID clientId = ClientSession.clientId(headers.getSessionAttributes());
        if (clientId == null || matchId == null) {
            return null;
        }
        Match match = matchRepository.getMatch(clientId, matchId);
        return match == null || match.getLatestInnings() == null ? null : match;
    }

    private static MatchState noInnings(SimpMessageHeaderAccessor headers, Long matchId) {
        if (ClientSession.clientId(headers.getSessionAttributes()) == null || matchId == null) {
            return MatchState.error("No match in progress. Please start a match from the home page");
        }
        return MatchState.error("No innings in progress for match " + matchId);
    }

    /**
     * Looks the name up in the XI playing this match, rather than among every player, so the player used is the one
     * in the match, and a namesake on another side can't be picked by mistake.
     *
     * @return the player, or {@code null} if nobody in the XI has that name
     */
    private static Player inXi(Team team, String name) {
        return name == null ? null : team.players().stream().filter(p -> p.name().equals(name)).findFirst().orElse(null);
    }

    private static boolean isPlayerBatting(Match match, Innings innings) {
        return innings.getBattingTeam().equals(match.playerTeam());
    }

    private MatchState reply(Match match, OverOutcome outcome) {
        return switch (outcome) {
            case OverOutcome.Complete ignored -> inningsComplete(match);
            case OverOutcome.Rejected rejected -> MatchState.builder().matchId(match.id()).error(rejected.reason()).build();
            case OverOutcome.Bowled ignored -> toMatchState(match);
            case OverOutcome.NeedsBatter ignored -> toMatchState(match);
        };
    }

    private static MatchState inningsComplete(Match match) {
        return MatchState.builder().matchId(match.id()).inningsComplete(true).build();
    }

    /**
     * @return where the latest innings of the match has got to
     */
    private MatchState toMatchState(Match match) {
        Innings innings = match.getLatestInnings();
        MatchState.Builder matchState = MatchState.builder().matchId(match.id());
        Player striker = innings.nextStriker();
        Player nonStriker = innings.nextNonStriker();
        if (striker != null) {
            matchState.striker(striker.name())
                    .strikerHand(striker.battingAttributes().hand().description())
                    .strikerScore(runsScored(innings, striker))
                    .strikerAggression(innings.getAggression(striker));
        }
        matchState.nonStriker(nonStriker.name())
                .nonStrikerHand(nonStriker.battingAttributes().hand().description())
                .nonStrikerScore(runsScored(innings, nonStriker))
                .nonStrikerAggression(innings.getAggression(nonStriker))
                .runs(innings.getRuns())
                .wickets(innings.getWickets())
                .overs(innings.getOvers().size())
                .scorecard(Scorecard.of(innings))
                .summary(match.situation())
                .day(match.day())
                .nextBreak(match.nextBreakSummary())
                .canDeclare(innings.canDeclare());
        if (innings.canDeclare()) {
            matchState.declareWarning(declareWarning(match));
        }

        PartOver partOver = innings.getPartOver();
        List<BallResult> thisOver = partOver != null ? partOver.balls()
                : innings.getOvers().isEmpty() ? List.of() : innings.getOvers().getLast().ballResults();
        matchState.thisOver(thisOver.stream().map(MatchStateController::symbol).toList());
        if (isPlayerBatting(match, innings)) {
            Player bowler = partOver != null ? partOver.bowler() : bowlerChooser.apply(innings.getBowlingTeam(), innings.getOvers());
            matchState.nextBowler(bowler.name()).nextBowlerType(bowler.bowlingAttributes().bowlingType());
        } else {
            Player lastFromThisEnd = innings.bowlerTwoOversAgo();
            matchState.defaultBowler(lastFromThisEnd == null ? null : lastFromThisEnd.name());
        }
        if (partOver != null && partOver.needsBatter()) {
            BallResult out = partOver.balls().getLast();
            matchState.needsBatter(true)
                    .batterChoices(innings.yetToBat().stream()
                            .map(p -> new MatchState.Candidate(p.name(), p.battingAttributes().hand().description())).toList())
                    .wicket(out.batter().name() + " " + Scorecard.dismissal(out, partOver.bowler()) + " "
                            + runsScored(innings, out.batter()));
        }
        // A break can only come at the end of an over. One that fell between innings was shown before this one began
        Interval interval = partOver == null && !innings.getOvers().isEmpty() ? match.currentInterval() : null;
        if (interval != null) {
            matchState.intervalTitle(interval.title()).resumeLabel(interval.resumeLabel());
        }
        return matchState.build();
    }

    /**
     * @return the runs the batter has scored so far this innings, counting an over stopped part way through
     */
    public static int runsScored(Innings innings, Player batter) {
        List<BallResult> balls = new ArrayList<>();
        innings.getOvers().forEach(o -> balls.addAll(o.ballResults()));
        if (innings.getPartOver() != null) {
            balls.addAll(innings.getPartOver().balls());
        }
        return balls.stream().filter(b -> b.batter().equals(batter)).mapToInt(BallResult::runs).sum();
    }

    /**
     * Warns the batting side if declaring now would leave it behind: in its second innings that loses the match by an
     * innings straight away; in its first, it hands the other side a lead.
     *
     * @return the warning, or {@code null} if the batting side is level or ahead
     */
    public static String declareWarning(Match match) {
        Innings innings = match.getLatestInnings();
        Team batting = innings.getBattingTeam();
        Team other = batting.equals(match.playerTeam()) ? match.opposingTeam() : match.playerTeam();
        int behind = match.runsFor(other) - match.runsFor(batting);
        if (behind <= 0) {
            return null;
        }
        String runs = behind + (behind == 1 ? " run" : " runs");
        boolean secondInnings = match.inningses().stream().filter(i -> i.getBattingTeam().equals(batting)).count() > 1;
        if (secondInnings) {
            return "You're " + runs + " behind. Declaring now loses the match: " + other.name()
                    + " win by an innings and " + runs + ".";
        }
        return "You're " + runs + " behind on first innings. If you declare now, " + other.name()
                + " will start their second innings " + runs + " ahead.";
    }

    private static String symbol(BallResult ball) {
        return ball.wicket() ? "W" : ball.runs() == 0 ? "." : Integer.toString(ball.runs());
    }
}
