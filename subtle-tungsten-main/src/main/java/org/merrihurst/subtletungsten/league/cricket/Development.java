package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.coaches.Coaching;
import org.merrihurst.career.finance.BuildingProject;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.squad.PlayerModel;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.CaptaincyAttributes;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.SplittableRandom;
import java.util.random.RandomGenerator;

/**
 * What a winter does to a player: they grow towards what they can become, or away from it with age, and in the end
 * retire. A captain also grows into the job (see {@link #captaincy}).
 * <p>
 * A player's potential is what everyone sees, scouts and computer clubs alike, and it's an estimate: each player grows
 * towards a ceiling of their own (see {@link #ceiling}), which is about their potential but hidden, so that some fall
 * short of it, most come near it and a few go past it.
 */
public final class Development {
    /** The share of the gap to their potential that a young, well coached regular closes in a winter. */
    static final double GROWTH = 0.25;

    /** Growth slows from this age. */
    static final int PROMISING_UNTIL = 23;

    /** Appearances that count as a full season's cricket. */
    static final int FULL_SEASON = 24;

    /** A player grows as the young do from playing up to this age, and as the grown do from {@link #GROWN_BY}. */
    static final int YOUNG_UNTIL = 21;

    /**
     * The age by which playing does for a player what it does for the grown. Between this and {@link #YOUNG_UNTIL}
     * how much more a season's cricket does for the young tapers year by year, so no birthday halves what a season
     * of cricket is worth.
     */
    static final int GROWN_BY = 26;

    /**
     * What no cricket at all does for a young player's growth, against a full season's 1.2 and a regular's 1.3 with
     * {@link #REGULAR_BONUS}: so a regular grows over three times as fast as one left out, and a half season's, which a
     * year at an academy of the standard spending is worth, does what it did before playing time counted for more for
     * the young.
     */
    static final double YOUNG_UNPLAYED = 0.4;

    /**
     * What a full season's cricket adds to a young player's growth, above {@link #YOUNG_UNPLAYED} and before
     * {@link #REGULAR_BONUS}.
     */
    static final double YOUNG_PLAYED = 0.8;

    /**
     * The same for a grown player, who has less to learn from playing: from 0.6 to 1.0, as it was for everyone before
     * playing time counted for more for the young.
     */
    static final double UNPLAYED = 0.6;

    /** What a full season's cricket adds to a grown player's growth, above {@link #UNPLAYED}. */
    static final double PLAYED = 0.4;

    /**
     * The appearances that make a player a regular: three quarters of a full season, so a regular is one the side
     * picks whenever fit, and an injury or a rest or two doesn't cost them the name.
     */
    static final int REGULAR = FULL_SEASON * 3 / 4;

    /**
     * What being a regular adds to a young player's growth, above what their appearances bring: a youngster kept in
     * the side learns from the run of games, not only from each, as one in and out of it doesn't. It tapers with
     * youth as the rest does, and a grown regular gets none of it.
     */
    static final double REGULAR_BONUS = 0.1;

    /**
     * Fewer appearances than this are a season sat out, which the user is told slowed a young player (see
     * {@link #playingTime}): a quarter of a full season.
     */
    static final int SAT_OUT = FULL_SEASON / 4;

    /**
     * The mean of the gap between a player's ceiling and their potential, in rating points. It's a little below
     * nothing because growth is lopsided: a ceiling above a player's potential gives them more to grow into, but one
     * below it takes nothing from a player already at it, so a gap with a mean of nothing would make the world
     * stronger on the whole.
     */
    static final double PROMISE_MEAN = -1;

    /** The standard deviation of the gap between a player's ceiling and their potential, in rating points. */
    static final double PROMISE_SPREAD = 4;

    /** The furthest a player's ceiling can be from their potential, either way. */
    static final int PROMISE_LIMIT = 10;

    /** Mixes a player's id into the seed of their ceiling, so it's unrelated to anything else of theirs. */
    private static final long PROMISE_SALT = 0xD1B54A32D192ED03L;

    /** How much slower a semi-professional grows, training less. */
    static final double PART_TIME = 0.6;

    /** The luck of a winter, as a standard deviation in rating points. */
    static final double SPREAD = 1.5;

    /** How far above their other discipline a player can get in one winter. */
    static final int SECONDARY_ROOM = 3;

    static final int FIELDING_PEAK = 28;

    /** The added chance of retiring for each year from the age at which they might. */
    static final double RETIREMENT_PER_YEAR = 0.08;

    /** The added chance for someone old enough to retire whom no club has kept on. */
    static final double UNWANTED = 0.25;

    /** The season without a club from which a player of any age may drift out of the game. */
    static final int DRIFTS_FROM = 2;

    /** The season without a club by which they all have. */
    static final int GONE_BY = 4;

    /** The added chance of drifting out for each season without a club. */
    static final double DRIFT_PER_SEASON = 0.25;

    /** The least chance of drifting out, however good the player, once they may. */
    static final double LEAST_DRIFT = 0.1;

    /**
     * The captaincy rating that experience of the job brings a captain towards and never past. Captaincy is drawn
     * about 50 with a spread of 15, so this is a natural leader in a hundred: a seasoned captain comes close to running
     * a side as the gifted do from the start, but experience alone doesn't make the best there are. Growth is
     * rounded each winter (see {@link #captaincy}), so it stops where a season's share of the gap rounds to nothing:
     * at 81 for a captain of full seasons, which takes eighteen of them, and lower for one who captains less, 76 for
     * half seasons. Carrying the fraction from one winter to the next would reach nearer, but would need a
     * fraction saved for every player, for points no captain gets until their second decade in the job.
     */
    static final int CAPTAINCY_CEILING = 85;

    /**
     * The share of the gap to {@link #CAPTAINCY_CEILING} that a full season as captain closes: about four points for
     * an average captain in their first, fewer each season after, so the job is learnt over years, not at once.
     */
    static final double CAPTAINCY_GROWTH = 0.1;

    private Development() {
    }

    /**
     * What a club's facilities do for its players' growth: from 0.85 at the first standard to 1.15 at the graded best,
     * and beyond it each standard half as much as the last, towards 1.225. A standard past the best costs twice the
     * last ({@code BuildingProject}), so it buys less and less, but never nothing.
     */
    static double facilities(int standard) {
        int best = BuildingProject.BEST_FACILITIES;
        double graded = 0.85 + 0.075 * (Math.clamp(standard, 1, best) - 1);
        return standard <= best ? graded : graded + 0.075 * (1 - Math.pow(0.5, standard - best));
    }

    /**
     * @param appearances the fixtures they played in the season just gone
     * @param facilities  the club's, from 1, as its pavilion's standard (see {@link #facilities})
     * @param fullTime    whether they're a professional
     * @return the player a year older, with their abilities moved
     */
    public static LeaguePlayer winter(LeaguePlayer player, int appearances, int facilities, boolean fullTime,
                                      RandomGenerator random) {
        return winter(player, appearances, facilities, fullTime, Coaching.STANDARD, random);
    }

    /**
     * @param coached what the club's coaches do: each speeds the growth of what they coach, and nothing else, so the
     *                winter draws as it would with any other coaching
     */
    public static LeaguePlayer winter(LeaguePlayer player, int appearances, int facilities, boolean fullTime,
                                      Coaching coached, RandomGenerator random) {
        return winter(player, appearances, 0, facilities, fullTime, coached, random);
    }

    /**
     * @param captained the fixtures of the season just gone in which they captained their side, which bring on their
     *                  captaincy (see {@link #captaincy}) and draw nothing, so the winter draws as it would without
     */
    public static LeaguePlayer winter(LeaguePlayer player, int appearances, int captained, int facilities,
                                      boolean fullTime, Coaching coached, RandomGenerator random) {
        Player before = Cricketer.player(player);
        PlayerType type = PlayerType.of(before);
        int age = player.age() + 1;
        double coaching = playing(age, appearances)
                * facilities(facilities)
                * (fullTime ? 1 : PART_TIME);

        Ageing bat = Ageing.batting(before);
        Ageing ball = Ageing.bowling(before);
        BattingAttributes batting = before.battingAttributes();
        BowlingAttributes bowling = before.bowlingAttributes();
        boolean bowler = type.bowls();
        int ceiling = ceiling(player);
        // The ceiling is for the main discipline; the other only creeps on
        int battingPotential = bowler ? Math.min(ceiling, batting.overallRating() + SECONDARY_ROOM) : ceiling;
        int bowlingPotential = bowler ? ceiling : Math.min(ceiling, bowling.overallRating() + SECONDARY_ROOM);
        int battingChange = change(batting.overallRating(), battingPotential, age,
                bat, coaching, coached.growth(CricketCoaches.BATTING), random);
        int bowlingChange = change(bowling.overallRating(), bowlingPotential, age, ball, coaching,
                coached.growth(CricketCoaches.BOWLING), random);
        FieldingAttributes fielding = before.fielding();
        double head = coached.growth(CricketCoaches.HEAD);
        int fieldingChange = change(fielding.fielding(), Math.max(ceiling, fielding.fielding()), age,
                FIELDING_PEAK, 0.6, coaching / 2, head, random);
        int keepingChange = before.wicketkeeper() ? change(fielding.keeping(),
                Math.max(ceiling, fielding.keeping()), age, Ageing.KEEPER, coaching, head, random) : 0;

        BattingAttributes battingAfter = new BattingAttributes(rating(batting.overallRating(), battingChange),
                rating(batting.seamAbility(), battingChange), rating(batting.spinAbility(), battingChange),
                rating(batting.aggressiveAbility(), battingChange), rating(batting.defensiveAbility(), battingChange),
                batting.hand(), rating(batting.runningAbility(), battingChange),
                rating(batting.powerAbility(), battingChange), rating(batting.shortBallAbility(), battingChange),
                rating(batting.composure(), battingChange));
        // Pace goes with age before skill does
        int speed = ball == Ageing.QUICK && age > ball.peak()
                ? Math.max(BowlingAttributes.MIN_SPEED_IN_MPH, bowling.speedInMph() - random.nextInt(2))
                : bowling.speedInMph();
        BowlingAttributes bowlingAfter = new BowlingAttributes(rating(bowling.overallRating(), bowlingChange),
                bowling.arm(), bowling.style(), speed, rating(bowling.accuracy(), bowlingChange),
                rating(bowling.movement(), bowlingChange), rating(bowling.stamina(), bowlingChange),
                rating(bowling.death(), bowlingChange), bowling.detail());
        // A bowler's finer detail is held as gaps from their ratings, so it moves with them and needs no step here.
        // An arm, like speed, only goes with age
        FieldingAttributes fieldingAfter = new FieldingAttributes(rating(fielding.fielding(), fieldingChange),
                rating(fielding.keeping(), keepingChange), rating(fielding.speed(), Math.min(0, fieldingChange)),
                rating(fielding.closeCatching(), fieldingChange), rating(fielding.throwing(), Math.min(0, fieldingChange)));
        // Form is carried in PlayerCondition, so a player comes out of the winter with none. Captaincy isn't a physical
        // skill, so age doesn't move it, and only doing the job does
        Player after = new Player(before.name(), battingAfter, bowlingAfter, before.wicketkeeper(), 0,
                fieldingAfter, captaincy(before.captaincy(), captained), before.preference());
        return new LeaguePlayer(player.id(), new Cricketer(after), age, player.nationality(), player.overseas(), player.potential(),
                player.category(), player.acclaim());
    }

    /**
     * @param age         their age after the winter
     * @param appearances the fixtures they played in the season just gone
     * @return how much the season's cricket speeds their growth: a young player's more than a grown one's, since a
     * youngster learns most from playing, so that one left out grows more slowly and a regular more quickly. The
     * difference tapers from {@link #YOUNG_UNTIL} to {@link #GROWN_BY} (see {@link #youth}). A half season's is
     * worth what it was before, to old and young alike
     */
    static double playing(int age, int appearances) {
        double season = Math.min(1, (double) appearances / FULL_SEASON);
        double youth = youth(age);
        double unplayed = UNPLAYED + (YOUNG_UNPLAYED - UNPLAYED) * youth;
        double played = PLAYED + (YOUNG_PLAYED - PLAYED) * youth;
        double regular = appearances >= REGULAR ? REGULAR_BONUS * youth : 0;
        return unplayed + played * season + regular;
    }

    /**
     * @param age their age after the winter
     * @return how young they are as far as learning from playing goes: 1 up to {@link #YOUNG_UNTIL}, nothing from
     * {@link #GROWN_BY}, and an even step down each year between
     */
    static double youth(int age) {
        return Math.clamp((double) (GROWN_BY - age) / (GROWN_BY - YOUNG_UNTIL), 0, 1);
    }

    /**
     * What the user is told of a player's season of cricket, after the winter: only a youngster who's at least half
     * as young as {@link #youth} goes is told of, as only to them does playing make a difference worth the news.
     *
     * @param age         their age after the winter
     * @param appearances the fixtures they played in the season just gone
     */
    static PlayerModel.PlayingTime playingTime(int age, int appearances) {
        // Half as young as youth goes is 23 or under, as docs/league.md says, while the taper runs from 21 to 26
        if (youth(age) < 0.5) {
            return PlayerModel.PlayingTime.UNREMARKABLE;
        }
        if (appearances >= REGULAR) {
            return PlayerModel.PlayingTime.REGULAR;
        }
        return appearances < SAT_OUT ? PlayerModel.PlayingTime.SAT_OUT : PlayerModel.PlayingTime.UNREMARKABLE;
    }

    /**
     * @return the rating the player's main discipline grows towards: their potential, give or take a gap of their own,
     * which nobody sees. It's worked out from their id and name, by a generator of its own, so it's the same every winter,
     * draws nothing from the career's, and needs nothing saved; the name sets one career's player apart from another's
     * with the same id. Limited to 0 to 100, the range ratings are kept in. A ceiling below a player's rating only stops
     * their growth: it never takes anything away, as only age does
     */
    static int ceiling(LeaguePlayer player) {
        return Math.clamp(player.potential() + promise(player.id(), player.name()), 0, 100);
    }

    /**
     * @return how far the ceiling of the player with this id and name is from their potential
     */
    static int promise(int id, String name) {
        // The name's hash needn't be mixed any better: SplittableRandom mixes its seed itself
        SplittableRandom random = new SplittableRandom(id * PROMISE_SALT ^ name.hashCode());
        long gap = Math.round(PROMISE_MEAN + random.nextGaussian() * PROMISE_SPREAD);
        return (int) Math.clamp(gap, -PROMISE_LIMIT, PROMISE_LIMIT);
    }

    /**
     * A captain's management and tactics after a season in which they captained {@code captained} fixtures: each closes
     * {@link #CAPTAINCY_GROWTH} of its gap to {@link #CAPTAINCY_CEILING} for a full season's captaincy, and a share of
     * that for less. Nothing is drawn, so it's the same however the season was played and adds nothing to the
     * winter's generator. A rating at or above the ceiling, which only a natural leader has, stays where it is, and
     * none falls, as what a captain has learnt isn't forgotten for a season out of the job. The rounding is to the
     * nearest point, so a few fixtures as stand-in captain teach nothing that shows, and growth stops a few points
     * short of the ceiling.
     *
     * @param captained fixtures captained in the season; 0 leaves captaincy as it is
     */
    public static CaptaincyAttributes captaincy(CaptaincyAttributes before, int captained) {
        if (captained <= 0) {
            return before;
        }
        double season = Math.min(1, (double) captained / FULL_SEASON);
        return new CaptaincyAttributes(learnt(before.management(), season), learnt(before.tactics(), season));
    }

    private static int learnt(int rating, double season) {
        if (rating >= CAPTAINCY_CEILING) {
            return rating;
        }
        return rating + (int) Math.round((CAPTAINCY_CEILING - rating) * CAPTAINCY_GROWTH * season);
    }

    private static int change(int rating, int potential, int age, Ageing ageing, double coaching, double growth,
                              RandomGenerator random) {
        return change(rating, potential, age, ageing.peak(), ageing.decline(), coaching, growth, random);
    }

    /**
     * @param potential what they grow towards: their ceiling (see {@link #ceiling})
     * @param growth    how much the club's coach speeds growth towards it: 1 for the usual coach
     */
    private static int change(int rating, int potential, int age, int peak, double decline, double coaching,
                              double growth, RandomGenerator random) {
        double change;
        if (age <= peak) {
            double youth = age <= PROMISING_UNTIL ? 1 : 0.5;
            change = Math.max(0, potential - rating) * GROWTH * youth * coaching * growth;
        } else {
            change = -(age - peak) * decline;
        }
        change += random.nextGaussian() * SPREAD * (age <= peak ? coaching : 1);
        // Round by chance, so that slow growth isn't rounded away every year
        int whole = (int) Math.floor(change + random.nextDouble());
        // Luck never takes anyone past their ceiling
        return Math.min(whole, Math.max(0, potential - rating));
    }

    private static int rating(int before, int change) {
        return Math.clamp((long) before + change, 0, 100);
    }

    /**
     * @param seasonsUnsigned how many seasons running have ended with no club having them under contract, 0 for a
     *                        player who has one
     * @return whether the player, as they are after the winter, gives the game up, through age or for want of a club.
     * One draw decides both
     */
    public static boolean retires(LeaguePlayer player, int seasonsUnsigned, RandomGenerator random) {
        double stays = (1 - retirementChance(player, seasonsUnsigned == 0))
                * (1 - driftChance(player, seasonsUnsigned));
        return random.nextDouble() >= stays;
    }

    /**
     * @return the chance that the player, having gone so long without a club, drifts out of the game whatever their
     * age. Without this the youngsters clubs let go would pile up for years, until they were old enough to retire
     */
    static double driftChance(LeaguePlayer player, int seasonsUnsigned) {
        if (seasonsUnsigned < DRIFTS_FROM) {
            return 0;
        }
        if (seasonsUnsigned >= GONE_BY) {
            return 1;
        }
        double chance = (seasonsUnsigned - DRIFTS_FROM + 1) * DRIFT_PER_SEASON + (55 - ability(player)) * 0.01;
        return Math.clamp(chance, LEAST_DRIFT, 1);
    }

    private static int ability(LeaguePlayer player) {
        return Math.max(Cricketer.player(player).battingAttributes().overallRating(),
                Cricketer.player(player).bowlingAttributes().overallRating());
    }

    /**
     * @return the chance that the player, at their age and ability, retires for their years
     */
    static double retirementChance(LeaguePlayer player, boolean attached) {
        Ageing ageing = Ageing.of(Cricketer.player(player));
        if (player.age() >= ageing.retiredBy()) {
            return 1;
        }
        if (player.age() < ageing.retiringFrom()) {
            return 0;
        }
        double chance = (player.age() - ageing.retiringFrom() + 1) * RETIREMENT_PER_YEAR
                + Math.max(0, 55 - ability(player)) * 0.01 + (attached ? 0 : UNWANTED);
        return Math.min(1, chance);
    }
}
