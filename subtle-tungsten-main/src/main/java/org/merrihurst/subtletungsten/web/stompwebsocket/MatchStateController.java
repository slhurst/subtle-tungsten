package org.merrihurst.subtletungsten.web.stompwebsocket;

import org.merrihurst.subtletungsten.api.dto.Position;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.api.dto.toserver.BatterAggression;
import org.merrihurst.subtletungsten.api.dto.toserver.FieldChoice;
import org.merrihurst.subtletungsten.api.dto.toserver.FieldKeeping;
import org.merrihurst.subtletungsten.api.dto.toserver.MatchAction;
import org.merrihurst.subtletungsten.api.dto.toserver.NextBatter;
import org.merrihurst.subtletungsten.api.dto.toserver.NextOver;
import org.merrihurst.subtletungsten.api.dto.toserver.Replacement;
import org.merrihurst.subtletungsten.api.dto.toserver.ReviewDecision;
import org.merrihurst.subtletungsten.api.dto.toserver.RollerChoice;
import org.merrihurst.subtletungsten.engine.moment.MomentThreshold;
import org.merrihurst.subtletungsten.match.MatchCommand;
import org.merrihurst.subtletungsten.match.MatchService;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.stereotype.Controller;

/**
 * Plays the innings in progress over STOMP. The client id always comes from the cookie sent with the handshake, never
 * the payload, so one browser can't play in another's match. Each reply goes only to the session that sent the
 * message.
 */
@Controller
public class MatchStateController {

    /**
     * The STOMP header in which the page says which moments its user has asked to be shown, as the name of a
     * {@link MomentThreshold}, so it isn't sent scripts it won't play. It's a header, not part of the payload, because
     * it goes with every message whatever the message is for. A page that doesn't send it gets the default.
     */
    static final String MOMENTS_HEADER = "moments";

    private final MatchService matchService;

    public MatchStateController(MatchService matchService) {
        this.matchService = matchService;
    }

    /**
     * Bowls the next over of the given match, with the bowler the user has chosen for their side.
     */
    @MessageMapping("/bowler")
    @SendToUser(destinations = "/queue/state", broadcast = false)
    public MatchState bowler(@Payload NextOver nextOver, SimpMessageHeaderAccessor headers) {
        return handle(headers, nextOver.matchId, nextOver.position, new MatchCommand.Bowl(nextOver.bowlerName));
    }

    /**
     * Bowls the next over at the user's side, with the bowler chosen for the opposition. It stops when a wicket falls,
     * so the user can choose who goes in next.
     */
    @MessageMapping("/nextOver")
    @SendToUser(destinations = "/queue/state", broadcast = false)
    public MatchState nextOver(@Payload MatchAction action, SimpMessageHeaderAccessor headers) {
        return handle(headers, action, new MatchCommand.NextOver());
    }

    /**
     * Sends in the user's choice of batter after a wicket, then bowls the rest of the over.
     */
    @MessageMapping("/nextBatter")
    @SendToUser(destinations = "/queue/state", broadcast = false)
    public MatchState nextBatter(@Payload NextBatter nextBatter, SimpMessageHeaderAccessor headers) {
        return handle(headers, nextBatter.matchId, nextBatter.position,
                new MatchCommand.NextBatter(nextBatter.batterName, nextBatter.aggression));
    }

    /**
     * Brings on the user's choice of reserve for their batter just concussed, then bowls on as after any wicket.
     */
    @MessageMapping("/replacement")
    @SendToUser(destinations = "/queue/state", broadcast = false)
    public MatchState replacement(@Payload Replacement replacement, SimpMessageHeaderAccessor headers) {
        return handle(headers, replacement.matchId, replacement.position,
                new MatchCommand.Replace(replacement.playerName));
    }

    /**
     * Reviews or accepts the umpire's decision that has stopped the over, then bowls the rest of it.
     */
    @MessageMapping("/review")
    @SendToUser(destinations = "/queue/state", broadcast = false)
    public MatchState review(@Payload ReviewDecision decision, SimpMessageHeaderAccessor headers) {
        return handle(headers, decision.matchId, decision.position, new MatchCommand.Review(decision.review));
    }

    /**
     * Lets the computer's captain choose the next batter, a concussed batter's replacement, or whether to review, for
     * the user's side, then bowls the
     * rest of the over.
     */
    @MessageMapping("/captain")
    @SendToUser(destinations = "/queue/state", broadcast = false)
    public MatchState captain(@Payload MatchAction action, SimpMessageHeaderAccessor headers) {
        return handle(headers, action, new MatchCommand.CaptainDecides());
    }

    /**
     * Tells one of the user's batters at the crease how to play, from the next ball on.
     */
    @MessageMapping("/aggression")
    @SendToUser(destinations = "/queue/state", broadcast = false)
    public MatchState aggression(@Payload BatterAggression request, SimpMessageHeaderAccessor headers) {
        return handle(headers, request.matchId, request.position,
                new MatchCommand.SetAggression(request.batterName, request.aggression));
    }

    /**
     * Sets the field of the user's side, to a preset or as adjusted, from the next ball on.
     */
    @MessageMapping("/field")
    @SendToUser(destinations = "/queue/state", broadcast = false)
    public MatchState field(@Payload FieldChoice request, SimpMessageHeaderAccessor headers) {
        return handle(headers, request.matchId, request.position, request.positions == null
                ? new MatchCommand.SetField(request.preset, request.bowlerName)
                : new MatchCommand.SetCustomField(request.positions, request.preset, request.bowlerName));
    }

    /**
     * Keeps a bowler's field, or stops keeping it.
     */
    @MessageMapping("/keepField")
    @SendToUser(destinations = "/queue/state", broadcast = false)
    public MatchState keepField(@Payload FieldKeeping request, SimpMessageHeaderAccessor headers) {
        return handle(headers, request.matchId, request.position,
                new MatchCommand.KeepField(request.bowlerName, request.keep));
    }

    /**
     * Takes a new ball for the user's side, from the next over.
     */
    @MessageMapping("/newBall")
    @SendToUser(destinations = "/queue/state", broadcast = false)
    public MatchState newBall(@Payload MatchAction action, SimpMessageHeaderAccessor headers) {
        return handle(headers, action, new MatchCommand.TakeNewBall());
    }

    /**
     * Has the pitch rolled before the user's side starts its innings or a day's play.
     */
    @MessageMapping("/roller")
    @SendToUser(destinations = "/queue/state", broadcast = false)
    public MatchState roller(@Payload RollerChoice request, SimpMessageHeaderAccessor headers) {
        return handle(headers, request.matchId, request.position, new MatchCommand.UseRoller(request.roller));
    }

    /**
     * Declares the user's innings closed.
     */
    @MessageMapping("/declare")
    @SendToUser(destinations = "/queue/state", broadcast = false)
    public MatchState declare(@Payload MatchAction action, SimpMessageHeaderAccessor headers) {
        return handle(headers, action, new MatchCommand.Declare());
    }

    /**
     * Says where the innings has got to, without changing it. The page asks whenever it connects, so it catches up
     * if a reply was lost, e.g. because the connection dropped after an over was bowled.
     */
    @MessageMapping("/state")
    @SendToUser(destinations = "/queue/state", broadcast = false)
    public MatchState state(@Payload MatchAction action, SimpMessageHeaderAccessor headers) {
        return handle(headers, action, new MatchCommand.State());
    }

    private MatchState handle(SimpMessageHeaderAccessor headers, MatchAction action, MatchCommand command) {
        return handle(headers, action.matchId, action.position, command);
    }

    private MatchState handle(SimpMessageHeaderAccessor headers, Long matchId, Position position,
                              MatchCommand command) {
        return toMatchState(matchService.handle(ClientSession.clientId(headers.getSessionAttributes()), matchId,
                position, command, MomentThreshold.parse(headers.getFirstNativeHeader(MOMENTS_HEADER))));
    }

    private static MatchState toMatchState(MatchService.Reply reply) {
        return switch (reply) {
            case MatchService.Reply.Refused refused -> MatchState.error(refused.reason());
            case MatchService.Reply.InningsComplete complete ->
                    MatchState.builder().matchId(complete.matchId()).inningsComplete(true)
                            .balls(complete.balls()).build();
            case MatchService.Reply.MovedOn movedOn ->
                    MatchState.builder().matchId(movedOn.matchId()).movedOn(true).build();
            case MatchService.Reply.InPlay inPlay -> inPlay.view().toMatchState();
        };
    }
}
