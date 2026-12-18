package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Honour;
import org.merrihurst.subtletungsten.league.career.NewsItem;
import org.merrihurst.subtletungsten.league.career.Women;
import org.merrihurst.subtletungsten.league.market.MarketState;
import org.merrihurst.subtletungsten.league.squad.Accolade;
import org.merrihurst.subtletungsten.league.squad.CareerLine;
import org.merrihurst.subtletungsten.league.squad.CareerRecord;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A season's awards, one set for each division of both pyramids: its player, its young player and its team of the
 * season, judged on what was done in the division's matches. They're worked out from the players' figures, so nothing
 * is drawn. What they do for a winner is a matter of {@link LeaguePlayer#acclaim}, which raises what they're worth and
 * ask and halves each winter after.
 * <p>
 * The career's rollover hands the awards out, so what it calls is public; the awards are cricket's own figures.
 */
public final class SeasonAwards {

    /** The oldest a young player of the season may be, at the season's end. */
    static final int YOUNG = 23;

    static final int PLAYER_ACCLAIM = 10;
    static final int YOUNG_ACCLAIM = 6;
    static final int TEAM_ACCLAIM = 4;

    private static final int BATTERS = 5;
    private static final int BOWLERS = 5;

    private static final int WICKET = 22;
    private static final int CATCH = 8;
    private static final int STUMPING = 10;
    private static final int MATCH_AWARD = 15;

    private SeasonAwards() {
    }

    /**
     * A player with their figures in a division.
     */
    private record Entrant(LeaguePlayer player, int clubId, CareerLine line, int matchAwards) {
        int overall() {
            return line.runs() + line.wickets() * WICKET + line.catches() * CATCH + line.stumpings() * STUMPING
                    + matchAwards * MATCH_AWARD;
        }

        int batting() {
            return line.runs();
        }

        int keeping() {
            return line.runs() + line.catches() * CATCH + line.stumpings() * STUMPING;
        }

        int bowling() {
            return line.wickets() * WICKET;
        }

        SeasonReview.Winner winner() {
            List<String> parts = new ArrayList<>();
            if (line.runs() > 0) {
                parts.add(line.runs() + " runs");
            }
            if (line.wickets() > 0) {
                parts.add(line.wickets() + " wickets");
            }
            if (Cricketer.player(player).wicketkeeper() && line.catches() + line.stumpings() > 0) {
                parts.add(line.catches() + line.stumpings() + " dismissals");
            }
            return new SeasonReview.Winner(player.id(), player.name(), clubId, String.join(", ", parts));
        }
    }

    /**
     * @return the awards of the season the career has just played, from the top division down, the men's first
     */
    public static List<SeasonReview.DivisionAwards> of(Career career) {
        Map<Integer, LeaguePlayer> players = players(career)
                .collect(Collectors.toMap(LeaguePlayer::id, p -> p, (a, _) -> a));
        Map<Division, List<Entrant>> divisions = new EnumMap<>(Division.class);
        // In id order, so that a tie goes the same way however the map is kept
        new TreeMap<>(career.squads().records()).forEach((id, record) -> {
            LeaguePlayer player = players.get(id);
            if (player == null) {
                return;
            }
            Map<Division, List<CareerRecord.Entry>> played = new EnumMap<>(Division.class);
            record.of(career.season()).stream().filter(e -> e.division() != null)
                    .forEach(e -> played.computeIfAbsent(e.division(), _ -> new ArrayList<>()).add(e));
            played.forEach((division, entries) -> {
                CareerLine line = entries.stream().map(CareerRecord.Entry::line)
                        .reduce(CareerLine.NONE, CareerLine::plus);
                // The club they played most of the division's matches for
                Map<Integer, Integer> matches = new TreeMap<>();
                entries.forEach(e -> matches.merge(e.clubId(), e.line().matches(), Integer::sum));
                int club = matches.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
                int awards = career.squads().accolades().getOrDefault(id, List.of()).stream()
                        .filter(a -> a.season() == career.season() && a.division() == division
                                && a.kind() == Accolade.Kind.PLAYER_OF_THE_MATCH)
                        .mapToInt(Accolade::count).sum();
                divisions.computeIfAbsent(division, _ -> new ArrayList<>())
                        .add(new Entrant(player, club, line, awards));
            });
        });
        List<SeasonReview.DivisionAwards> awards = new ArrayList<>();
        divisions.forEach((division, entrants) -> awards.add(awards(division, entrants)));
        return awards;
    }

    private static SeasonReview.DivisionAwards awards(Division division, List<Entrant> everyone) {
        // Only those who played half as much as anyone did, so that one good day doesn't win a season's award
        int most = everyone.stream().mapToInt(e -> e.line().matches()).max().orElse(0);
        List<Entrant> entrants = everyone.stream().filter(e -> e.line().matches() * 2 >= most).toList();
        List<Entrant> player = best(entrants, Entrant::overall, 1, Set.of());
        List<Entrant> young = best(entrants.stream().filter(e -> e.player().age() <= YOUNG).toList(),
                Entrant::overall, 1, Set.of());
        Set<Integer> picked = new HashSet<>();
        List<Entrant> keeper = best(entrants.stream().filter(e -> Cricketer.player(e.player()).wicketkeeper()).toList(),
                Entrant::keeping, 1, picked);
        keeper.forEach(e -> picked.add(e.player().id()));
        List<Entrant> batters = best(entrants, Entrant::batting, BATTERS, picked);
        batters.forEach(e -> picked.add(e.player().id()));
        List<Entrant> bowlers = best(entrants, Entrant::bowling, BOWLERS, picked);
        return new SeasonReview.DivisionAwards(division,
                player.isEmpty() ? null : player.getFirst().winner(),
                young.isEmpty() ? null : young.getFirst().winner(),
                Stream.of(batters, keeper, bowlers).flatMap(List::stream).map(Entrant::winner).toList());
    }

    private static List<Entrant> best(List<Entrant> entrants, ToIntFunction<Entrant> score, int size,
                                      Set<Integer> taken) {
        return entrants.stream()
                .filter(e -> !taken.contains(e.player().id()) && score.applyAsInt(e) > 0)
                .sorted(Comparator.comparingInt(score).reversed().thenComparingInt(e -> e.player().id()))
                .limit(size).toList();
    }

    /**
     * @return those of the awards that are the category's
     */
    public static List<SeasonReview.DivisionAwards> of(List<SeasonReview.DivisionAwards> awards, Category category) {
        return awards.stream().filter(a -> a.division().category() == category).toList();
    }

    /**
     * Gives the winners their awards, and every player the winter's fading of those before.
     */
    public static Career honour(Career career, List<SeasonReview.DivisionAwards> awards) {
        Map<Integer, List<Accolade>> accolades = career.squads().accolades();
        Map<Integer, Integer> earned = new HashMap<>();
        for (SeasonReview.DivisionAwards division : awards) {
            List<Map.Entry<Accolade.Kind, SeasonReview.Winner>> won = new ArrayList<>();
            if (division.player() != null) {
                won.add(Map.entry(Accolade.Kind.PLAYER_OF_THE_SEASON, division.player()));
                earned.merge(division.player().playerId(), PLAYER_ACCLAIM, Integer::sum);
            }
            if (division.young() != null) {
                won.add(Map.entry(Accolade.Kind.YOUNG_PLAYER, division.young()));
                earned.merge(division.young().playerId(), YOUNG_ACCLAIM, Integer::sum);
            }
            for (SeasonReview.Winner winner : division.team()) {
                won.add(Map.entry(Accolade.Kind.TEAM_OF_THE_SEASON, winner));
                earned.merge(winner.playerId(), TEAM_ACCLAIM, Integer::sum);
            }
            for (var award : won) {
                accolades = Accolade.plus(accolades, award.getValue().playerId(), career.season(),
                        division.division(), award.getKey());
            }
        }
        Women women = career.women();
        // The women's are kept with their own honours, as their season is
        List<Honour> honours = new ArrayList<>(women.competition().honours());
        if (!honours.isEmpty() && honours.getLast().season() == career.season()) {
            Honour last = honours.removeLast();
            honours.add(new Honour(last.season(), last.champions(), last.cupWinner(), last.moves(),
                    new SeasonReview(null, null, null, null, of(awards, Category.WOMEN))));
        }
        return career.withSquads(career.squads().withAccolades(accolades))
                .withMarket(acclaimed(career.market(), earned))
                .withWomen(new Women(women.competition().withHonours(honours),
                        acclaimed(women.market(), earned), women.outside()));
    }

    private static MarketState acclaimed(MarketState market, Map<Integer, Integer> earned) {
        return market.withPlayers(market.players().stream()
                .map(p -> p.withAcclaim(p.acclaim() / 2 + earned.getOrDefault(p.id(), 0))).toList());
    }

    private static Stream<LeaguePlayer> players(Career career) {
        return Stream.concat(career.market().players().stream(), career.women().market().players().stream());
    }

    /**
     * @return how many of the player and young player awards went to the side's players, which its manager's
     * reputation gains by
     */
    public static int won(List<SeasonReview.DivisionAwards> awards, int clubId) {
        return (int) awards.stream().flatMap(d -> Stream.of(d.player(), d.young()))
                .filter(w -> w != null && w.clubId() == clubId).count();
    }

    /**
     * @return news of the awards the user's players won, one item for each division they won any in
     */
    public static List<NewsItem> news(List<SeasonReview.DivisionAwards> awards, int clubId, int season) {
        List<NewsItem> news = new ArrayList<>();
        for (SeasonReview.DivisionAwards division : awards) {
            List<String> won = new ArrayList<>();
            if (division.player() != null && division.player().clubId() == clubId) {
                won.add(division.player().name() + " is Player of the Season");
            }
            if (division.young() != null && division.young().clubId() == clubId) {
                won.add(division.young().name() + " is Young Player of the Season");
            }
            String team = division.team().stream().filter(w -> w.clubId() == clubId).map(SeasonReview.Winner::name)
                    .collect(Collectors.joining(", "));
            if (!team.isEmpty()) {
                won.add("named in the Team of the Season: " + team);
            }
            if (!won.isEmpty()) {
                news.add(new NewsItem(season, 24, division.division().label() + " awards: " + String.join("; ", won)));
            }
        }
        return news;
    }
}
