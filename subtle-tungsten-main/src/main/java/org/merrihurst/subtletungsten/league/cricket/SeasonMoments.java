package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.Career;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.Desk;
import org.merrihurst.career.board.UserSeason;
import org.merrihurst.career.model.Club;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.Ground;
import org.merrihurst.career.squad.Selection;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Crowd;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Kit;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Light;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.MomentGround;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Sky;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript;
import org.merrihurst.subtletungsten.engine.moment.SeasonDirector;
import org.merrihurst.subtletungsten.engine.moment.SeasonScene;
import org.merrihurst.subtletungsten.league.cricket.CareerOccasions;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * A career's moments that aren't balls ({@code docs/3d-moments.md}, "Season moments"): the title, the cup and
 * promotion, for the user's club, celebrated on the hub while the news is new.
 * <p>
 * Nothing is saved to know that: the news is new for as long as the career is in the pre-season that follows the
 * season it happened in, and what happened is read from that season's entry in the user's CV ({@link UserSeason}).
 * Whether the user has already watched it is the page's to remember.
 */
public final class SeasonMoments {

    /** How much of the cup's ground is still there for the presentation, the beaten side's supporters having gone. */
    private static final double NEUTRAL_FILL = 0.6;

    private SeasonMoments() {
    }

    /**
     * @return what the user's club has to celebrate now, the league's before the cup's; empty at any time but the
     * pre-season after a season the user ended in charge of the club, and for a club that won nothing and didn't go
     * up
     */
    public static List<SeasonMoment> current(Career career) {
        OptionalInt club = career.userClub();
        List<UserSeason> seasons = career.management().seasons();
        if (career.week() != 0 || club.isEmpty() || seasons.isEmpty()) {
            return List.of();
        }
        // The user's CV has the season only if they were the club's manager as it ended, so a manager who has joined
        // since celebrates nothing, nor does a new career whose club the pre-history made champions
        UserSeason last = seasons.getLast();
        if (last.season() != career.season() - 1 || last.clubId() != club.getAsInt()) {
            return List.of();
        }
        // The club is already in the division it will play in next
        Division now = career.competition().divisions().get(last.clubId());
        List<SeasonMoment> moments = new ArrayList<>();
        if (last.champions()) {
            moments.add(new SeasonMoment(SeasonScene.Kind.LEAGUE, last.season(), last.clubId(), last.division(),
                    last.promoted() ? now : null));
        } else if (last.promoted()) {
            moments.add(new SeasonMoment(SeasonScene.Kind.PROMOTION, last.season(), last.clubId(), now, null));
        }
        if (last.cupWinner()) {
            moments.add(new SeasonMoment(SeasonScene.Kind.CUP, last.season(), last.clubId(), null, null));
        }
        return List.copyOf(moments);
    }

    /**
     * @return the current moment of that kind, if the club has one
     */
    public static Optional<SeasonMoment> current(Career career, SeasonScene.Kind kind) {
        return current(career).stream().filter(moment -> moment.kind() == kind).findFirst();
    }

    /**
     * Scripts a moment at the club's own ground as it is now, full of its own supporters, or for the cup at the
     * cup's headquarters, where the final was played.
     */
    public static MomentScript script(Career career, Clubs names, SeasonMoment moment) {
        boolean neutral = moment.kind() == SeasonScene.Kind.CUP;
        int owner = neutral ? 0 : moment.clubId();
        Ground ground = names.ground(owner);
        Club club = names.club(moment.clubId());
        int seed = moment.seed();
        // Some are celebrated as the sun goes down, under the lights of a ground that has them
        boolean evening = ground.floodlights() && seed % 2 == 0;
        MomentGround dressed = CareerOccasions.dressed(career, owner, ground, neutral ? NEUTRAL_FILL : 1, evening,
                new Crowd(club.colour(), club.trim(), 1));
        MomentGround lit = dressed.under(seed % 3 == 0 ? Sky.CLOUDY : Sky.CLEAR, evening ? Light.EVENING : Light.DAY);
        return SeasonDirector.script(new SeasonScene(moment.kind(), seed, lit,
                new Kit(club.colour(), club.colour(), club.trim(),
                        CareerOccasions.shirtSponsor(career, moment.clubId(), false)), side(career)));
    }

    /**
     * @return the names of the side the user last picked in one of the formats, its captain first. Nothing says which
     * format's was the latest, so it's the first by name, only so that it's always the same one. There's none if the
     * user has never picked a side at the club, and whoever has since given up the game is left out
     */
    private static List<String> side(Career career) {
        Desk desk = career.squads().desk();
        Selection last = new TreeMap<>(desk.lastSides()).values().stream().findFirst().orElse(null);
        if (last == null) {
            return List.of();
        }
        Integer captain = desk.clubCaptain() != null ? desk.clubCaptain() : last.captainId();
        Map<Integer, String> names = career.market().names();
        return Stream.concat(Stream.ofNullable(captain), last.xi().stream()).distinct().map(names::get)
                .filter(Objects::nonNull).limit(SeasonDirector.SQUAD).toList();
    }
}
