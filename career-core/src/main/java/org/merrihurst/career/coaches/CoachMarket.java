package org.merrihurst.career.coaches;

import org.merrihurst.career.finance.Ledger;
import org.merrihurst.career.finance.StaffBudget;
import org.merrihurst.career.market.MarketRules;
import org.merrihurst.career.model.Coach;
import org.merrihurst.career.model.CoachContract;
import org.merrihurst.career.model.CoachRole;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.world.GroundspersonNames;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * How coaches are hired, paid, kept and lost. Staff aren't bound by the transfer windows, so all of it can happen in
 * any week. A coach's wage follows their skill against what's usual at the club's level, and the usual wages of a
 * club's coaches, one in each of its sport's {@link CoachRoles}, add up to its division's standard coaching spending,
 * so a club with the usual coaches spends what every club spent on coaching before there were coaches.
 * <p>
 * The computer keeps to the standard: it hires coaches of no more than the usual skill, and when a contract ends it
 * keeps the coach only if they're still near the usual skill for the club's level.
 */
public final class CoachMarket {

    /** The longest contract a coach signs. */
    public static final int MOST_SEASONS = 3;
    /** Until about this age a coach gets better each winter, and after it worse. */
    static final int PEAK_AGE = 50;
    /** The most skill a winter adds or takes away. */
    static final int MOST_CHANGE = 3;
    /** From this age a coach may retire each winter, more likely each year. */
    static final int RETIRING_AGE = 60;
    static final double RETIRING_PER_YEAR = 0.15;
    /** No one works past this age. */
    static final int LAST_AGE = 68;
    /** How many free coaches of each role a career starts with, and how many join them each winter. */
    static final int POOL_AT_START = 12;
    static final int NEWCOMERS = 3;
    /** How far a club's starting coach's skill strays from what's usual at its level. */
    static final double STARTING_SPREAD = 6;
    /** How far from the usual skill a computer club's coach may be and still be kept on when their contract ends. */
    static final int KEPT_WITHIN = 10;
    static final long WAGE_STEP = 500;
    static final long LEAST_WAGE = 1_000;
    /** The head coach's share of a club's usual coaching spending, against each other coach's. */
    private static final long HEAD_SHARES = 3;
    private static final long OTHER_SHARES = 2;

    private CoachMarket() {
    }

    /**
     * @return the skill of the coaches a club at this level usually has
     */
    public static int typicalSkill(Division division) {
        return switch (division.level()) {
            case 1 -> 70;
            case 2 -> 60;
            case 3 -> 50;
            case 4 -> 42;
            default -> 32;
        };
    }

    /**
     * @return what a coach in the role of the {@linkplain #typicalSkill usual skill} earns a year at this level: the
     * role's share of the division's standard coaching spending, three shares for the head coach and two for each
     * of the others (so sevenths, with cricket's two others)
     */
    public static long typicalWage(Division division, CoachRoles roles, CoachRole role) {
        long shares = roles.head().equals(role) ? HEAD_SHARES : OTHER_SHARES;
        double all = HEAD_SHARES + OTHER_SHARES * roles.others().size();
        return Math.round(StaffBudget.standard(division).coaching() * shares / all / WAGE_STEP) * WAGE_STEP;
    }

    /**
     * @return the least a coach will work for at a club at this level: the usual wage for their role, scaled by the
     * square of their skill against the usual skill, as the best are scarce
     */
    public static long demand(Coach coach, CoachRoles roles, Division division) {
        double ratio = (double) coach.skill() / typicalSkill(division);
        long wage = Math.round(typicalWage(division, roles, coach.role()) * ratio * ratio / WAGE_STEP) * WAGE_STEP;
        return Math.max(LEAST_WAGE, wage);
    }

    /**
     * What a club pays a coach it lets go in a week: {@link MarketRules#SEVERANCE_SHARE} percent of the wages still to
     * come under their contract, worked out as a player's is.
     */
    public static long severance(CoachContract contract, int season, int week) {
        long annual = contract.annualWage();
        long paid = annual * Math.max(0, week - 1) / Ledger.WEEKS;
        long owed = annual - paid + annual * Math.max(0, contract.expirySeason() - season);
        return owed * MarketRules.SEVERANCE_SHARE / 100;
    }

    // Founding

    /**
     * Gives every club a coach in each role, of about the usual skill for its level, on a contract of up to
     * {@value #MOST_SEASONS} seasons, and fills the pool.
     *
     * @param taken the names in use, which the new ones' are added to
     */
    public static Coaches found(Map<Integer, Division> divisions, CoachRoles roles, int season, Set<String> taken,
                                RandomGenerator random) {
        List<Coach> people = new ArrayList<>();
        List<CoachContract> contracts = new ArrayList<>();
        for (int club : divisions.keySet().stream().sorted().toList()) {
            Division division = divisions.get(club);
            for (CoachRole role : roles.all()) {
                int skill = (int) Math.round(typicalSkill(division) + random.nextGaussian() * STARTING_SPREAD);
                Coach coach = new Coach(people.size() + 1, GroundspersonNames.next(taken, random),
                        32 + random.nextInt(28), role, Math.clamp(skill, 5, 95));
                people.add(coach);
                contracts.add(new CoachContract(coach.id(), club, demand(coach, roles, division),
                        season + random.nextInt(MOST_SEASONS)));
            }
        }
        for (CoachRole role : roles.all()) {
            for (int i = 0; i < POOL_AT_START; i++) {
                people.add(newcomer(people.size() + 1, role, 28 + random.nextInt(33), 15 + random.nextInt(71), taken,
                        random));
            }
        }
        return new Coaches(people, contracts);
    }

    private static Coach newcomer(int id, CoachRole role, int age, int skill, Set<String> taken,
                                  RandomGenerator random) {
        return new Coach(id, GroundspersonNames.next(taken, random), age, role, skill);
    }

    // Hiring

    /**
     * Hires a free coach for a club, letting go the one it has in that role, who joins the pool. The club pays the one
     * let go their {@linkplain #severance severance}, which is the caller's to post.
     *
     * @param seasons how many seasons the contract covers, this one included
     * @throws IllegalArgumentException if they aren't free, the contract is too long or short, or they turn the wage
     *                                  down
     */
    public static Coaches hire(Coaches coaches, CoachRoles roles, int clubId, int coachId, long wage, int seasons,
                               Division division, int season) {
        Coach coach = coaches.person(coachId)
                .orElseThrow(() -> new IllegalArgumentException("There's no such coach"));
        if (coaches.contractOf(coachId).isPresent()) {
            throw new IllegalArgumentException(coach.name() + " already works for a club");
        }
        if (seasons < 1 || seasons > MOST_SEASONS) {
            throw new IllegalArgumentException("A contract runs for 1 to " + MOST_SEASONS + " seasons");
        }
        long demand = demand(coach, roles, division);
        if (wage < demand) {
            throw new IllegalArgumentException(coach.name() + " won't work for less than "
                    + String.format(Locale.UK, "£%,d", demand) + " a year");
        }
        List<CoachContract> contracts = new ArrayList<>(coaches.contracts());
        coaches.contract(clubId, coach.role()).ifPresent(contracts::remove);
        contracts.add(new CoachContract(coachId, clubId, wage, season + seasons - 1));
        return new Coaches(coaches.people(), contracts);
    }

    /**
     * What the computer hired.
     *
     * @param hires the contracts signed, in the order they were
     */
    public record Filled(Coaches coaches, List<CoachContract> hires) {
    }

    /**
     * Fills every vacancy, the highest clubs choosing first. Each club takes the best coach whose demand is no more
     * than the usual wage for the role at its level, or the cheapest if none is. If the pool of a role runs dry a
     * newcomer of the usual skill is found, as a club must have someone.
     *
     * @param firstSeason the first season the contracts cover
     */
    public static Filled fill(Coaches coaches, CoachRoles roles, Map<Integer, Division> divisions, int firstSeason,
                              Set<String> taken, RandomGenerator random) {
        List<Integer> clubs = divisions.keySet().stream()
                .sorted(Comparator.comparingInt((Integer club) -> divisions.get(club).tier())
                        .thenComparingInt(club -> club))
                .toList();
        List<Coach> people = new ArrayList<>(coaches.people());
        List<CoachContract> contracts = new ArrayList<>(coaches.contracts());
        List<CoachContract> hires = new ArrayList<>();
        for (CoachRole role : roles.all()) {
            List<Coach> pool = new ArrayList<>(coaches.pool(role));
            for (int club : clubs) {
                if (coaches.contract(club, role).isPresent()) {
                    continue;
                }
                Division division = divisions.get(club);
                if (pool.isEmpty()) {
                    Coach found = newcomer(people.stream().mapToInt(Coach::id).max().orElse(0) + 1, role,
                            30 + random.nextInt(15), typicalSkill(division), taken, random);
                    people.add(found);
                    pool.add(found);
                }
                Coach chosen = choose(pool, roles, division);
                pool.remove(chosen);
                CoachContract contract = new CoachContract(chosen.id(), club, demand(chosen, roles, division),
                        firstSeason + MOST_SEASONS - 1);
                contracts.add(contract);
                hires.add(contract);
            }
        }
        return new Filled(new Coaches(people, contracts), hires);
    }

    static Coach choose(List<Coach> pool, CoachRoles roles, Division division) {
        return pool.stream().filter(c -> demand(c, roles, division) <= typicalWage(division, roles, c.role()))
                .max(Comparator.comparingInt(Coach::skill).thenComparing(Comparator.comparingInt(Coach::id).reversed()))
                .orElseGet(() -> pool.stream().min(Comparator.comparingLong((Coach c) -> demand(c, roles, division))
                        .thenComparingInt(Coach::id)).orElseThrow());
    }

    // Winter

    /**
     * What a winter did.
     *
     * @param retired those who retired, in the order they came into the career
     * @param renewed the contracts that had ended and were renewed
     * @param released the contracts that had ended and that the computer let lapse
     */
    public record Winter(Coaches coaches, List<Retirement> retired, List<CoachContract> renewed,
                         List<CoachContract> released) {
    }

    /**
     * @param clubId the club they left, or empty if they were free
     */
    public record Retirement(Coach coach, OptionalInt clubId) {
    }

    /**
     * A year on: everyone a year older and better or worse for it, some retire, newcomers join the pool, and the
     * contracts that ended are renewed at what the coach is now worth at the club's level, unless the club is the
     * computer's and the coach has strayed more than {@value #KEPT_WITHIN} from the usual skill for it. The clubs left
     * without anyone are for {@link #fill} to see to.
     *
     * @param season    the season just ended
     * @param divisions the divisions the clubs play in next season
     * @param userClubs the clubs whose coaches are the user's business, which keep everyone whose contract ends
     */
    public static Winter winter(Coaches coaches, CoachRoles roles, Map<Integer, Division> divisions,
                                Set<Integer> userClubs, int season, Set<String> taken, RandomGenerator random) {
        List<Coach> people = new ArrayList<>();
        List<Retirement> retired = new ArrayList<>();
        Set<Integer> gone = new HashSet<>();
        for (Coach coach : coaches.people().stream().sorted(Comparator.comparingInt(Coach::id)).toList()) {
            int change = random.nextInt(MOST_CHANGE + 1);
            Coach older = coach.aged(coach.age() < PEAK_AGE ? coach.skill() + change : coach.skill() - change);
            boolean retires = older.age() > LAST_AGE || older.age() >= RETIRING_AGE
                    && random.nextDouble() < (older.age() - RETIRING_AGE + 1) * RETIRING_PER_YEAR;
            if (retires) {
                gone.add(coach.id());
                retired.add(new Retirement(older, coaches.contractOf(coach.id())
                        .map(c -> OptionalInt.of(c.clubId())).orElseGet(OptionalInt::empty)));
            } else {
                people.add(older);
            }
        }
        int next = coaches.nextId();
        for (CoachRole role : roles.all()) {
            for (int i = 0; i < NEWCOMERS; i++) {
                people.add(newcomer(next++, role, 28 + random.nextInt(14), 15 + random.nextInt(46), taken, random));
            }
        }
        List<CoachContract> contracts = new ArrayList<>();
        List<CoachContract> renewed = new ArrayList<>();
        List<CoachContract> released = new ArrayList<>();
        Coaches aged = new Coaches(people, List.of());
        for (CoachContract contract : coaches.contracts()) {
            Division division = divisions.get(contract.clubId());
            if (gone.contains(contract.coachId()) || division == null) {
                continue;
            }
            if (contract.expirySeason() > season) {
                contracts.add(contract);
                continue;
            }
            Coach coach = aged.person(contract.coachId()).orElseThrow();
            if (!userClubs.contains(contract.clubId())
                    && Math.abs(coach.skill() - typicalSkill(division)) > KEPT_WITHIN) {
                released.add(contract);
                continue;
            }
            CoachContract again = new CoachContract(coach.id(), contract.clubId(), demand(coach, roles, division),
                    season + MOST_SEASONS);
            contracts.add(again);
            renewed.add(again);
        }
        return new Winter(new Coaches(people, contracts), retired, renewed, released);
    }
}
