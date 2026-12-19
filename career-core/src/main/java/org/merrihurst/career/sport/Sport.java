package org.merrihurst.career.sport;

import org.merrihurst.career.CareerHooks;
import org.merrihurst.career.honours.SeasonHonours;
import org.merrihurst.career.WeeklyStep;
import java.util.List;
import java.util.Objects;

import org.merrihurst.career.coaches.CoachRoles;
import org.merrihurst.career.finance.SponsorSlots;
import org.merrihurst.career.market.SquadSizes;
import org.merrihurst.career.competition.CompetitionStructure;
import org.merrihurst.career.competition.PlayerChampionship;
import org.merrihurst.career.competition.PointsRule;
import org.merrihurst.career.competition.TableRules;
import org.merrihurst.career.extension.Extension;
import org.merrihurst.career.squad.Conditioning;
import org.merrihurst.career.squad.LineUp;
import org.merrihurst.career.squad.PlayerModel;
import org.merrihurst.career.world.AthleteGenerator;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Pyramid;

/**
 * A sport's rules, as the career's core asks them: what a career is founded with, so that the core reaches a sport's
 * answers through it rather than naming them. It holds only rules that keep nothing between calls; what plays a
 * sport's events, or earns its clubs money, needs the app's data and is wired into the engine beside it.
 * <p>
 * A career carries its sport ({@link org.merrihurst.career.Career#sport}), which isn't saved:
 * the app knows which sport it plays and gives it back to a career it reads. A motorsport's would hold a ladder of
 * series as its pyramid, a calendar of races and no cup as its structure, a championship's points as its table, two
 * drivers and a reserve as its line-up, and a car's development among its extensions.
 *
 * @param name       what the sport is called, for messages
 * @param pyramid    the divisions a career's clubs play in
 * @param formats    the formats its competitions are played in, in their order: a race (and perhaps a sprint) for a
 *                   motorsport
 * @param structure  how its competitions are made up: the season's fixtures, the cup, and moving between divisions
 * @param table      how a division's table is counted and its ties broken
 * @param points     what an entrant of a division's table takes from each of its events
 * @param championship the championship of players kept from the same events, or {@link PlayerChampionship#NONE}
 * @param players    how a player develops and ages
 * @param conditioning what playing does to a player's form, tiredness and fitness
 * @param lineUp     whom a side fields
 * @param squads     how big its squads are, which the market's limits go by: cricket's are some two dozen for an XI,
 *                   a motorsport's a handful of drivers for its two cars
 * @param athletes   how a new player's attributes are made up
 * @param statBook   which of a player's figures the pages show
 * @param glossary   the words the pages borrow
 * @param coachRoles the coaches its clubs employ, one in each role: cricket's head, batting and bowling coaches
 * @param sponsorSlots the kinds of sponsorship its clubs sell: cricket's include a T20 shirt and boundary boards
 * @param extensions the sport's own state on a career, every slot a save may hold
 * @param weeklySteps what the sport does to a career each week after its events, before the career's own steps:
 *                    cricket's marks down poor pitches and slow over rates, where a motorsport's would spend on
 *                    its cars' development
 * @param honours    what the sport makes of a finished season: its awards and the review its honours board keeps
 * @param hooks      what the sport's own features do at the fixed points of a career's year: cricket's keep its record
 *                   book and its groundspeople
 */
public record Sport(String name, Pyramid pyramid, List<CompetitionFormat> formats, CompetitionStructure structure,
                    TableRules table, PointsRule points, PlayerChampionship championship,
                    PlayerModel players, Conditioning conditioning, LineUp lineUp, SquadSizes squads,
                    AthleteGenerator athletes, StatBook statBook, Glossary glossary, CoachRoles coachRoles,
                    SponsorSlots sponsorSlots,
                    List<Extension<?>> extensions, List<WeeklyStep> weeklySteps,
                    SeasonHonours honours, List<CareerHooks> hooks) {

    public Sport {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(pyramid, "pyramid");
        formats = List.copyOf(formats);
        Objects.requireNonNull(structure, "structure");
        Objects.requireNonNull(table, "table");
        Objects.requireNonNull(points, "points");
        Objects.requireNonNull(championship, "championship");
        Objects.requireNonNull(players, "players");
        Objects.requireNonNull(conditioning, "conditioning");
        Objects.requireNonNull(lineUp, "lineUp");
        Objects.requireNonNull(squads, "squads");
        if (squads.side() != lineUp.size()) {
            throw new IllegalArgumentException("A squad's side of " + squads.side() + " isn't the line-up's "
                    + lineUp.size());
        }
        Objects.requireNonNull(athletes, "athletes");
        Objects.requireNonNull(statBook, "statBook");
        Objects.requireNonNull(glossary, "glossary");
        Objects.requireNonNull(coachRoles, "coachRoles");
        Objects.requireNonNull(sponsorSlots, "sponsorSlots");
        extensions = List.copyOf(extensions);
        weeklySteps = List.copyOf(weeklySteps);
        Objects.requireNonNull(honours, "honours");
        hooks = List.copyOf(hooks);
    }

    @Override
    public String toString() {
        return name;
    }
}
