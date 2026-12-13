package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.engine.moment.MomentThreshold;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Plays a match to its end through the service, as a page that takes the first choice offered would: it sends in the
 * next batter in the order, bowls the bowler suggested and accepts every decision. For tests of what a finished
 * match shows.
 */
public final class MatchPlayer {

    private MatchPlayer() {
    }

    /**
     * A ball that came with a script as it was bowled, by its address in the match, each number counting from 1.
     */
    public record Live(int innings, int over, int delivery, MatchState.Moment moment) {
    }

    /**
     * @param id      a match that has been tossed for, of one innings a side
     * @param setting what the page playing it says it shows
     * @return every moment that was sent with its script while it was played, in order
     */
    public static List<Live> playOut(MatchService service, MatchSetup setup, UUID client, long id,
                                     MomentThreshold setting) {
        List<Live> live = new ArrayList<>();
        Match match = service.match(client, id);
        while (!match.isComplete()) {
            // The user's side bats first if the toss left the choice to it
            Team batting = match.nextBattingTeam() == null ? match.playerTeam() : match.nextBattingTeam();
            Team bowling = batting.equals(match.playerTeam()) ? match.opposingTeam() : match.playerTeam();
            InningsView view = setup.startInnings(client, id, batting.id(), bowling.id());
            int innings = service.match(client, id).inningses().size();
            while (view != null) {
                MatchCommand command = view.reviews().decision() != null ? new MatchCommand.Review(false)
                        : view.wicket() != null
                        ? new MatchCommand.NextBatter(view.batterChoices().getFirst().name(), null)
                        : view.playerBatting() ? new MatchCommand.NextOver()
                        : new MatchCommand.Bowl(view.controls().suggestedBowler());
                MatchService.Reply reply = service.handle(client, id,
                        InningsView.position(service.match(client, id)), command, setting);
                List<MatchState.Ball> balls;
                switch (reply) {
                    case MatchService.Reply.InPlay(InningsView next) -> {
                        balls = next.balls();
                        view = next;
                    }
                    case MatchService.Reply.InningsComplete(long _, List<MatchState.Ball> last) -> {
                        balls = last;
                        view = null;
                    }
                    default -> throw new IllegalStateException("The match can't be played on: " + reply);
                }
                for (int i = 0; i < balls.size(); i++) {
                    MatchState.Moment moment = balls.get(i).moment();
                    if (moment != null && moment.script() != null) {
                        live.add(new Live(innings, balls.get(i).over(), i + 1, moment));
                    }
                }
            }
            match = service.match(client, id);
        }
        return live;
    }
}
