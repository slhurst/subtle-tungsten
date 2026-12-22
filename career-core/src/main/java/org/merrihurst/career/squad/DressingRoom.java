package org.merrihurst.career.squad;

import org.merrihurst.career.market.SquadSizes;
import org.merrihurst.career.model.LeaguePlayer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * How the players of the user's side feel about it. Only the user's side has a dressing room: it's there to give the
 * user's selection and contracts a cost, and the computer's clubs play as they always have. A side in which everyone is
 * content plays exactly as one with no dressing room, which is also what a career saved before there was one has.
 *
 * @param moods    by player id; a player not in it is content
 * @param captain  the id of whoever the user last named as captain, for a fixture or as club captain, or {@code null}
 *                 if they never have or have since ended a club captain's appointment
 * @param signings by player id, the terms those who have lately signed with the club agreed to, which they don't
 *                 resent while they last; a player not in it has none
 */
public record DressingRoom(Map<Integer, Mood> moods, Integer captain, Map<Integer, Signing> signings) {

    /** A side in which nobody has had cause to feel anything. */
    public static final DressingRoom EMPTY = new DressingRoom(Map.of(), null);

    /** The mood at or below which a player plays below themselves, and is called unhappy. */
    static final double UNHAPPY = -0.3;
    /** The mood at or below which a player asks to leave... */
    static final double ASKS_TO_LEAVE = -0.6;
    /** ...and the one they must get back to before they withdraw it, so that they don't change their mind weekly. */
    static final double STAYS_AGAIN = -0.2;
    /** The average mood at which a squad is a happy one. */
    static final double HAPPY_SQUAD = 0.3;

    /** The rating points a happy squad adds to the form of everyone in it who isn't unhappy. */
    static final double HAPPY_LIFT = 1;
    /** The rating points an unhappy player loses for each whole point of mood, so four at their most miserable. */
    static final double SULK = 4;

    static final double PLAYED = 0.04;
    static final double LEFT_OUT = 0.1;
    static final double UNDERPAID = 0.08;
    static final double DECAPTAINED = 0.5;
    /** The share of a feeling still there after a week in which nothing renews it. */
    static final double KEPT_PER_WEEK = 0.95;
    /** ...and after a winter. */
    static final double KEPT_PER_WINTER = 0.5;

    /** A player this young minds being left out half as much. */
    private static final int YOUNG = 21;

    /** A wage below this share of the median of comparable team-mates' is one a player resents. */
    private static final double RESENTED_WAGE = 0.7;
    /** How near in ability a team-mate has to be to compare with. */
    private static final int PEER = 4;
    private static final int FEWEST_PEERS = 3;
    /** Juniors and old hands are paid less by custom, so they don't compare. */
    private static final int FROM_AGE = 22;
    private static final int TO_AGE = 33;
    /**
     * How far the middle wage of a lately signed player's peers must rise beyond what they agreed to before they
     * resent it after all: as when a team-mate is signed on much more, or they've come on so far that their peers are
     * better paid ones.
     */
    static final double SIGNED_GRACE = 1.25;

    /**
     * The terms a player agreed to on signing, a new contract or a new club, which they don't hold against the club
     * for the season they were signed for.
     *
     * @param season    the first season of the contract, after which the grace ends
     * @param tolerates the middle wage of their peers above which they resent their own after all: a good deal above
     *                  the one they signed beside, or the one at which they'd have begun to resent it, whichever is
     *                  more
     */
    public record Signing(int season, double tolerates) {
    }

    /** Why a player last became less happy. */
    public enum Grievance {
        LEFT_OUT("Not getting picked"), UNDERPAID("Paid less than team-mates"), CAPTAINCY("Lost the captaincy");

        private final String label;

        Grievance(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /**
     * @param value     from -1, as unhappy as can be, through 0, content, to 1
     * @param wantsAway whether they have asked to leave
     * @param grievance what last made them less happy, or {@code null} if nothing has
     */
    public record Mood(double value, boolean wantsAway, Grievance grievance) {
        static final Mood CONTENT = new Mood(0, false, null);

        Mood moved(double by, Grievance why) {
            return new Mood(Math.clamp(value + by, -1, 1), wantsAway, by < 0 ? why : grievance);
        }

        Mood faded(double kept) {
            return new Mood(value * kept, wantsAway, grievance);
        }

        /** Whether they've asked to leave, given what they felt before. */
        Mood decided() {
            boolean wants = value <= ASKS_TO_LEAVE || wantsAway && value < STAYS_AGAIN;
            return new Mood(value, wants, grievance);
        }
    }

    /**
     * A player as the dressing room sees them.
     *
     * @param ability as the market rates it, out of 100
     * @param wage    what the club pays them a year
     */
    public record Member(LeaguePlayer player, int ability, long wage) {
        public int id() {
            return player.id();
        }
    }

    public DressingRoom {
        moods = moods == null ? Map.of() : ById.copyOf(moods);
        // A career saved before signings were remembered reads as one in which nobody has lately signed
        signings = signings == null ? Map.of() : ById.copyOf(signings);
    }

    public DressingRoom(Map<Integer, Mood> moods, Integer captain) {
        this(moods, captain, Map.of());
    }

    public Mood mood(int playerId) {
        return moods.getOrDefault(playerId, Mood.CONTENT);
    }

    public boolean wantsAway(int playerId) {
        return mood(playerId).wantsAway();
    }

    /**
     * @return the ids of those who have asked to leave
     */
    public Set<Integer> wantingAway() {
        return moods.entrySet().stream().filter(e -> e.getValue().wantsAway()).map(Map.Entry::getKey)
                .collect(Collectors.toSet());
    }

    /**
     * @return the mood in a word or two
     */
    public String describe(int playerId) {
        Mood mood = mood(playerId);
        if (mood.wantsAway()) {
            return "Wants to leave";
        }
        return mood.value() <= UNHAPPY ? "Unhappy" : mood.value() >= HAPPY_SQUAD ? "Happy" : "Settled";
    }

    /**
     * @param squad the ids of the players of the side
     * @return what the player's mood adds to their form for a match, in rating points: less than nothing for an unhappy
     * one, a little for anyone else in a happy squad, and otherwise nothing
     */
    public double formLift(int playerId, Collection<Integer> squad) {
        double value = mood(playerId).value();
        if (value <= UNHAPPY) {
            return value * SULK;
        }
        double average = squad.stream().mapToDouble(id -> mood(id).value()).average().orElse(0);
        return average >= HAPPY_SQUAD ? HAPPY_LIFT : 0;
    }

    /**
     * After one of the side's fixtures, those who played are happier and those who expected to and didn't, less.
     *
     * @param squad     everyone under contract to the club
     * @param played    the ids of those who played
     * @param excused   the ids of those who couldn't have, injured, at work or lent out, who don't mind
     * @param named     the captain the user named for the fixture, or {@code null} if it was left to the selectors
     * @param squads    how big the sport's squads are: as many of the best as its side expect to play, and those
     *                  who travel with it hope to, minding half as much
     */
    public DressingRoom afterFixture(List<Member> squad, Set<Integer> played, Set<Integer> excused, Integer named,
                                     SquadSizes squads) {
        List<Member> best = squad.stream()
                .sorted(Comparator.comparingInt(Member::ability).reversed().thenComparingInt(Member::id)).toList();
        Map<Integer, Mood> updated = new HashMap<>(moods);
        for (int rank = 0; rank < best.size(); rank++) {
            Member member = best.get(rank);
            if (played.contains(member.id())) {
                move(updated, member.id(), PLAYED, null);
            } else if (!excused.contains(member.id()) && rank < squads.hopefuls()) {
                double expected = (rank < squads.side() ? 1 : 0.5) * (member.player().age() <= YOUNG ? 0.5 : 1);
                move(updated, member.id(), -LEFT_OUT * expected, Grievance.LEFT_OUT);
            }
        }
        // Only the user's own choice of someone else takes it from a captain, and only one who could have led
        if (named != null && captain != null && !named.equals(captain) && !excused.contains(captain)
                && squad.stream().anyMatch(m -> m.id() == captain)) {
            move(updated, captain, -DECAPTAINED, Grievance.CAPTAINCY);
        }
        return new DressingRoom(updated, named == null ? captain : named, signings);
    }

    /**
     * The user appoints a club captain, or ends the appointment. Whoever led before, by appointment or because the user
     * last named them for a fixture, loses it there and then, as it's a decision the whole club hears of rather than a
     * team sheet. Nobody led before, or the same player again, takes nothing from anyone.
     *
     * @param appointee the new club captain's id, or {@code null} to go back to choosing one fixture by fixture
     * @param squad     the ids of everyone under contract to the club, as only one still there can mind
     */
    public DressingRoom appointed(Integer appointee, Collection<Integer> squad) {
        Map<Integer, Mood> updated = new HashMap<>(moods);
        if (captain != null && !captain.equals(appointee) && squad.contains(captain)) {
            move(updated, captain, -DECAPTAINED, Grievance.CAPTAINCY);
        }
        return new DressingRoom(updated, appointee, signings);
    }

    /**
     * A player has just signed with the club, joining it or on new terms. They agreed to the wage, so for the season
     * the contract starts in they don't resent it unless their peers' pay moves well beyond what it was. A signing
     * replaces any earlier one of theirs.
     *
     * @param member as the club now has them, on their new terms
     * @param squad  everyone under contract to the club, them included
     * @param season the first season of the new contract
     */
    public DressingRoom signed(Member member, List<Member> squad, int season) {
        double resentedFrom = member.wage() / RESENTED_WAGE;
        double tolerates = SIGNED_GRACE * Math.max(peersMedian(member, squad).orElse(0), resentedFrom);
        Map<Integer, Signing> updated = new HashMap<>(signings);
        updated.put(member.id(), new Signing(season, tolerates));
        return new DressingRoom(moods, captain, updated);
    }

    /**
     * The week's turn: feelings fade, those paid less than their like resent it, and players decide whether to ask to
     * leave. Those no longer at the club are forgotten, as are signings whose season has passed.
     *
     * @param squad  everyone under contract to the club
     * @param season the season the week is in
     */
    public DressingRoom afterWeek(List<Member> squad, int season) {
        Map<Integer, Mood> updated = new HashMap<>();
        Map<Integer, Signing> current = new HashMap<>();
        for (Member member : squad) {
            Signing signing = signings.get(member.id());
            if (signing != null && signing.season() >= season) {
                current.put(member.id(), signing);
            } else {
                signing = null;
            }
            Mood mood = moods.getOrDefault(member.id(), Mood.CONTENT).faded(KEPT_PER_WEEK);
            if (underpaid(member, squad, signing)) {
                mood = mood.moved(-UNDERPAID, Grievance.UNDERPAID);
            }
            mood = mood.decided();
            if (!mood.equals(Mood.CONTENT)) {
                updated.put(member.id(), mood);
            }
        }
        return new DressingRoom(updated, captain, current);
    }

    /**
     * @return the dressing room after the winter, which takes the edge off everything. Signings are kept, as one made
     * at the season's end is for the season to come, and the next week forgets those whose season has passed.
     */
    public DressingRoom afterWinter() {
        Map<Integer, Mood> updated = new HashMap<>();
        moods.forEach((id, mood) -> updated.put(id, mood.faded(KEPT_PER_WINTER).decided()));
        return new DressingRoom(updated, captain, signings);
    }

    /**
     * @return whether the player is paid well below the middle wage of team-mates of much the same ability
     */
    static boolean underpaid(Member member, List<Member> squad) {
        return underpaid(member, squad, null);
    }

    /**
     * @param signing the terms they lately agreed to, or {@code null} if they've agreed to none this season
     * @return whether the player is paid well below the middle wage of team-mates of much the same ability, and, if
     * they've lately signed, whether that middle wage has risen well beyond the one they accepted
     */
    static boolean underpaid(Member member, List<Member> squad, Signing signing) {
        OptionalDouble median = peersMedian(member, squad);
        return median.isPresent() && member.wage() < RESENTED_WAGE * median.getAsDouble()
                && (signing == null || median.getAsDouble() > signing.tolerates());
    }

    /**
     * @return the middle wage of team-mates of much the same ability, or nothing if the player is of an age that
     * doesn't compare or has too few such team-mates to compare with
     */
    private static OptionalDouble peersMedian(Member member, List<Member> squad) {
        if (member.player().age() < FROM_AGE || member.player().age() > TO_AGE) {
            return OptionalDouble.empty();
        }
        List<Long> peers = new ArrayList<>(squad.stream()
                .filter(m -> m.id() != member.id() && Math.abs(m.ability() - member.ability()) <= PEER)
                .map(Member::wage).sorted().toList());
        if (peers.size() < FEWEST_PEERS) {
            return OptionalDouble.empty();
        }
        return OptionalDouble.of((peers.get((peers.size() - 1) / 2) + peers.get(peers.size() / 2)) / 2.0);
    }

    private static void move(Map<Integer, Mood> moods, int id, double by, Grievance why) {
        moods.put(id, moods.getOrDefault(id, Mood.CONTENT).moved(by, why));
    }
}
