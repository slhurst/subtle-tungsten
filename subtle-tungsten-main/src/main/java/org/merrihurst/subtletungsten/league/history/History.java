package org.merrihurst.subtletungsten.league.history;

import org.merrihurst.subtletungsten.league.versus.ClubMove;
import org.merrihurst.subtletungsten.league.competition.PointsSystem;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.TreeMap;

/**
 * What the pre-history leaves a career with: the League's honours, and where each club stands as the career's first
 * season begins. It is a plain value that saves as JSON, so a career keeps it as it was drawn.
 *
 * @param firstSeason       the first season played
 * @param lastSeason        the last, the year before the career's first
 * @param seasons           every season's honours, oldest first
 * @param startingDivisions the division each of the 70 clubs starts in: twelve in each of the four League divisions
 *                          and eleven in each region of the National League
 * @param grounds           each club's ground as the career starts with it, by club id: its stands have the sizes the
 *                          history grew them to, and it meets the grading for the club's division
 * @param clubs             each club's standing, by club id
 * @param greats            fictional players of the past, who are no one's squad any more
 * @param records           the club records
 */
public record History(int firstSeason, int lastSeason, List<Season> seasons, Map<Integer, Division> startingDivisions,
                      Map<Integer, Ground> grounds, Map<Integer, Legacy> clubs, List<PastGreat> greats,
                      List<ClubRecord> records) {

    public History {
        seasons = List.copyOf(seasons);
        startingDivisions = sorted(startingDivisions);
        grounds = sorted(grounds);
        clubs = sorted(clubs);
        greats = List.copyOf(greats);
        records = List.copyOf(records);
    }

    /**
     * One season's honours.
     *
     * @param year             the season
     * @param tables           each division's final order, by division, from the champions down. Only those that
     *                         existed that year
     * @param cupWinner        the club that won the Challenge Cup
     * @param cupRunnerUp      the club that lost the final
     * @param moves            the clubs that went up and down at the end of the season, and across the National
     *                         League's regions. Before the war the clubs elected into the League and voted out of it
     *                         are recorded as promoted from, and relegated to, the National League
     * @param points           what the League's results were worth that year
     * @param daysPerLongMatch three or four
     */
    public record Season(int year, Map<Division, List<Integer>> tables, int cupWinner, int cupRunnerUp,
                         List<ClubMove> moves, PointsSystem points, int daysPerLongMatch) {

        public Season {
            Objects.requireNonNull(points, "points");
            Map<Division, List<Integer>> copy = new TreeMap<>();
            tables.forEach((division, order) -> copy.put(division, List.copyOf(order)));
            tables = Collections.unmodifiableMap(copy);
            moves = List.copyOf(moves);
        }

        /**
         * @return the division's champions, or empty if it didn't exist
         */
        public OptionalInt champion(Division division) {
            List<Integer> order = tables.get(division);
            return order == null || order.isEmpty() ? OptionalInt.empty()
                    : OptionalInt.of(order.getFirst());
        }
    }

    /**
     * Where a club stands.
     *
     * @param reputation      how well thought of the club is, from 0 to 100, which a manager's name is judged against
     * @param popularity      its following, from 0 to 100, with 50 ordinary
     * @param cash            what it has in the bank, in pounds, never negative
     * @param debt            what it owes in building loans and overdraft, in pounds
     * @param leagueTitles    the championships it has won in any division of the League or National League
     * @param topFlightTitles the County Championship titles among them
     * @param cups            the Challenge Cups it has won
     * @param topFlightSeasons the seasons it spent in the County Championship
     */
    public record Legacy(int clubId, int reputation, int popularity, long cash, long debt, int leagueTitles,
                         int topFlightTitles, int cups, int topFlightSeasons) {
        /**
         * @return how well known the club is, in words
         */
        public String standing() {
            return standing(reputation);
        }

        public static String standing(int score) {
            return score >= 75 ? "Famous" : score >= 55 ? "Well known" : score >= 35 ? "Established"
                    : score >= 15 ? "Local" : "Obscure";
        }
    }

    /**
     * A player of the past, who made their name for one club.
     *
     * @param player      the player, whose id is negative so that it can't be a real player's. Their form and age are
     *                    as in their prime
     * @param born        the year they were born
     * @param firstSeason the first season they played for the club
     * @param lastSeason  the last
     */
    public record PastGreat(LeaguePlayer player, int clubId, int born, int firstSeason, int lastSeason) {
    }

    /**
     * @param name  what the record is for, e.g. "Most points in a County Championship season"
     * @param value what the record is, e.g. "84%" or "412"
     */
    public record ClubRecord(String name, int clubId, int season, String value) {

        /**
         * Careers saved before the top division was renamed have records named for "Division One", which then meant
         * the top division, so those are named again as they're loaded, without changing what's saved. Records are
         * only ever about the top division, so none named since mentions today's Division One.
         */
        public ClubRecord {
            Objects.requireNonNull(name, "name");
            if (name.contains("Division One")) {
                // "in Division One" first, as it needs "the" that the bare name doesn't
                name = name.replace("in Division One", "in " + CountyPyramid.ONE.inSentence())
                        .replace("Division One", CountyPyramid.ONE.label());
            }
        }
    }

    private static <V> Map<Integer, V> sorted(Map<Integer, V> map) {
        return Collections.unmodifiableMap(new TreeMap<>(map));
    }
}
