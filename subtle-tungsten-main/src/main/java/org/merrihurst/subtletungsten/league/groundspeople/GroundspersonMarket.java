package org.merrihurst.subtletungsten.league.groundspeople;

import org.merrihurst.subtletungsten.league.finance.Ledger;
import org.merrihurst.subtletungsten.league.market.MarketRules;
import org.merrihurst.subtletungsten.league.world.GroundspersonNames;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Groundsperson;
import org.merrihurst.subtletungsten.model.league.GroundspersonContract;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * How head groundspeople are hired, paid, kept and lost. Staff aren't bound by the transfer windows, so all of it can
 * happen in any week, and a groundsperson's wage follows their skill against what's usual at the club's level, as a
 * player's follows his ability, so wages don't creep up over a career.
 * <p>
 * The computer keeps the groundsperson it has for as long as it can, renewing their contract each time it ends, and
 * hires only to fill a vacancy, so the pool keeps good people for the user.
 */
public final class GroundspersonMarket {

    /** The longest contract a groundsperson signs. */
    public static final int MOST_SEASONS = 3;
    /** Until about this age a groundsperson gets better each winter, and after it worse. */
    static final int PEAK_AGE = 50;
    /** The most skill a winter adds or takes away. */
    static final int MOST_CHANGE = 3;
    /** From this age a groundsperson may retire each winter, more likely each year. */
    static final int RETIRING_AGE = 60;
    static final double RETIRING_PER_YEAR = 0.15;
    /** No one works past this age. */
    static final int LAST_AGE = 67;
    /** How many free groundspeople a career starts with, and how many join them each winter. */
    static final int POOL_AT_START = 30;
    static final int NEWCOMERS = 6;
    /** How far a club's starting groundsperson's skill strays from what's usual at its level. */
    static final double STARTING_SPREAD = 8;
    /** How often a club's starting groundsperson specialises in the pitch its ground leans to. */
    static final double SPECIALIST_AT_HOME = 0.6;
    /** How often a groundsperson in the pool has no specialism. */
    static final double NO_SPECIALISM = 0.4;
    /** The most of what's usual at its level the computer pays, and the most when it's in the red. */
    static final double AFFORDABLE = 1.5;
    static final double AFFORDABLE_IN_THE_RED = 1.0;
    /** How much skill a specialism in the pitch a club wants is worth to the computer. */
    static final int SPECIALISM_WORTH = 10;
    static final long WAGE_STEP = 500;
    static final long LEAST_WAGE = 1_000;

    private GroundspersonMarket() {
    }

    /**
     * @return the skill of the head groundsperson a club at this level usually has
     */
    public static int typicalSkill(Division division) {
        return switch (division) {
            case ONE -> 70;
            case TWO -> 60;
            case THREE -> 50;
            case FOUR -> 42;
            case NATIONAL_NORTH, NATIONAL_SOUTH -> 32;
            case WOMEN_PREMIER, WOMEN_CHAMPIONSHIP, WOMEN_NORTH, WOMEN_SOUTH -> typicalSkill(division.standing());
        };
    }

    /**
     * @return what a groundsperson of the {@linkplain #typicalSkill usual skill} earns a year at this level
     */
    public static long typicalWage(Division division) {
        return switch (division) {
            case ONE -> 90_000;
            case TWO -> 40_000;
            case THREE -> 20_000;
            case FOUR -> 12_000;
            case NATIONAL_NORTH, NATIONAL_SOUTH -> 3_000;
            case WOMEN_PREMIER, WOMEN_CHAMPIONSHIP, WOMEN_NORTH, WOMEN_SOUTH -> typicalWage(division.standing());
        };
    }

    /**
     * @return the least a groundsperson will work for at a club at this level: the usual wage, scaled by the square of
     * their skill against the usual skill, as the best are scarce
     */
    public static long demand(Groundsperson person, Division division) {
        double ratio = (double) person.skill() / typicalSkill(division);
        long wage = Math.round(typicalWage(division) * ratio * ratio / WAGE_STEP) * WAGE_STEP;
        return Math.max(LEAST_WAGE, wage);
    }

    /**
     * What a club pays a groundsperson it lets go in a week: {@link MarketRules#SEVERANCE_SHARE} percent of the wages
     * still to come under their contract, worked out as a player's is.
     */
    public static long severance(GroundspersonContract contract, int season, int week) {
        long annual = contract.annualWage();
        long paid = annual * Math.max(0, week - 1) / Ledger.WEEKS;
        long owed = annual - paid + annual * Math.max(0, contract.expirySeason() - season);
        return owed * MarketRules.SEVERANCE_SHARE / 100;
    }

    // Founding

    /**
     * Gives every club a head groundsperson suited to its level, often one who specialises in the pitch its ground
     * leans to, on a contract of up to {@value #MOST_SEASONS} seasons, and fills the pool.
     *
     * @param leanings each club's ground's leaning, by club id
     * @param taken    the names in use, which the new ones' are added to
     */
    public static Groundstaff found(Map<Integer, Division> divisions, Map<Integer, PitchType> leanings, int season,
                                    Set<String> taken, RandomGenerator random) {
        List<Groundsperson> people = new ArrayList<>();
        List<GroundspersonContract> contracts = new ArrayList<>();
        for (int club : divisions.keySet().stream().sorted().toList()) {
            Division division = divisions.get(club);
            int skill = (int) Math.round(typicalSkill(division) + random.nextGaussian() * STARTING_SPREAD);
            int age = 28 + random.nextInt(33);
            PitchType leaning = leanings.getOrDefault(club, PitchType.BALANCED);
            Optional<PitchType> specialism = leaning != PitchType.BALANCED && random.nextDouble() < SPECIALIST_AT_HOME
                    ? Optional.of(leaning) : specialism(random);
            Groundsperson person = new Groundsperson(people.size() + 1, GroundspersonNames.next(taken, random), age,
                    Math.clamp(skill, 5, 95), specialism, Groundsperson.PitchRecord.NONE);
            people.add(person);
            contracts.add(new GroundspersonContract(person.id(), club, demand(person, division),
                    season + random.nextInt(MOST_SEASONS)));
        }
        for (int i = 0; i < POOL_AT_START; i++) {
            people.add(newcomer(people.size() + 1, 25 + random.nextInt(36), 15 + random.nextInt(71), taken, random));
        }
        return new Groundstaff(people, contracts);
    }

    private static Optional<PitchType> specialism(RandomGenerator random) {
        if (random.nextDouble() < NO_SPECIALISM) {
            return Optional.empty();
        }
        PitchType[] types = PitchType.values();
        return Optional.of(types[random.nextInt(types.length)]);
    }

    private static Groundsperson newcomer(int id, int age, int skill, Set<String> taken, RandomGenerator random) {
        return new Groundsperson(id, GroundspersonNames.next(taken, random), age, skill, specialism(random),
                Groundsperson.PitchRecord.NONE);
    }

    // Hiring

    /**
     * Hires a free groundsperson for a club, letting go the one it has, who joins the pool. The club pays the one let
     * go their {@linkplain #severance severance}, which is the caller's to post.
     *
     * @param seasons how many seasons the contract covers, this one included
     * @throws IllegalArgumentException if they aren't free, the contract is too long or short, or they turn the wage
     *                                  down
     */
    public static Groundstaff hire(Groundstaff staff, int clubId, int groundspersonId, long wage, int seasons,
                                   Division division, int season) {
        Groundsperson person = staff.person(groundspersonId)
                .orElseThrow(() -> new IllegalArgumentException("There's no such groundsperson"));
        if (staff.contractOf(groundspersonId).isPresent()) {
            throw new IllegalArgumentException(person.name() + " already works for a club");
        }
        if (seasons < 1 || seasons > MOST_SEASONS) {
            throw new IllegalArgumentException("A contract runs for 1 to " + MOST_SEASONS + " seasons");
        }
        long demand = demand(person, division);
        if (wage < demand) {
            throw new IllegalArgumentException(person.name() + " won't work for less than "
                    + String.format(Locale.UK, "£%,d", demand) + " a year");
        }
        List<GroundspersonContract> contracts = new ArrayList<>(staff.contracts());
        contracts.removeIf(c -> c.clubId() == clubId);
        contracts.add(new GroundspersonContract(groundspersonId, clubId, wage, season + seasons - 1));
        return new Groundstaff(staff.people(), contracts, staff.requests());
    }

    /**
     * What the computer hired.
     *
     * @param hires the contracts signed, in the order they were
     */
    public record Filled(Groundstaff staff, List<GroundspersonContract> hires) {
    }

    /**
     * Fills every vacancy, the highest clubs choosing first. Each club takes the best it can afford, counting a
     * specialism in the pitch it wants as worth {@value #SPECIALISM_WORTH} points of skill, or the cheapest if it can
     * afford none. If the pool runs dry a newcomer is found, as a club must have someone.
     *
     * @param wanted     the type of pitch each club would like its groundsperson to specialise in, if any
     * @param balances   each club's bank balance, by which it decides what it can afford
     * @param firstSeason the first season the contracts cover
     */
    public static Filled fill(Groundstaff staff, Map<Integer, Division> divisions, Map<Integer, PitchType> wanted,
                              Map<Integer, Long> balances, int firstSeason, Set<String> taken,
                              RandomGenerator random) {
        List<Integer> vacant = divisions.keySet().stream().filter(club -> staff.contract(club).isEmpty())
                .sorted(Comparator.comparingInt((Integer club) -> divisions.get(club).tier())
                        .thenComparingInt(club -> club))
                .toList();
        if (vacant.isEmpty()) {
            return new Filled(staff, List.of());
        }
        List<Groundsperson> people = new ArrayList<>(staff.people());
        List<GroundspersonContract> contracts = new ArrayList<>(staff.contracts());
        List<Groundsperson> pool = new ArrayList<>(staff.pool());
        List<GroundspersonContract> hires = new ArrayList<>();
        for (int club : vacant) {
            Division division = divisions.get(club);
            if (pool.isEmpty()) {
                Groundsperson found = newcomer(people.stream().mapToInt(Groundsperson::id).max().orElse(0) + 1,
                        25 + random.nextInt(15), typicalSkill(division), taken, random);
                people.add(found);
                pool.add(found);
            }
            Groundsperson chosen = choose(pool, division, wanted.get(club), balances.getOrDefault(club, 0L));
            pool.remove(chosen);
            GroundspersonContract contract = new GroundspersonContract(chosen.id(), club, demand(chosen, division),
                    firstSeason + MOST_SEASONS - 1);
            contracts.add(contract);
            hires.add(contract);
        }
        return new Filled(new Groundstaff(people, contracts, staff.requests()), hires);
    }

    static Groundsperson choose(List<Groundsperson> pool, Division division, PitchType wanted, long balance) {
        long most = Math.round(typicalWage(division) * (balance < 0 ? AFFORDABLE_IN_THE_RED : AFFORDABLE));
        Comparator<Groundsperson> byWorth = Comparator.comparingInt((Groundsperson p) -> worth(p, wanted))
                .thenComparing(Comparator.comparingInt(Groundsperson::id).reversed());
        return pool.stream().filter(p -> demand(p, division) <= most).max(byWorth)
                .orElseGet(() -> pool.stream().min(Comparator.comparingLong((Groundsperson p) -> demand(p, division))
                        .thenComparingInt(Groundsperson::id)).orElseThrow());
    }

    private static int worth(Groundsperson person, PitchType wanted) {
        return person.skill() + (wanted != null && person.specialism().filter(wanted::equals).isPresent()
                ? SPECIALISM_WORTH : 0);
    }

    // Winter

    /**
     * What a winter did.
     *
     * @param retired those who retired, in the order they came into the career
     * @param renewed the contracts that had ended and were renewed
     */
    public record Winter(Groundstaff staff, List<Retirement> retired, List<GroundspersonContract> renewed) {
    }

    /**
     * @param clubId the club they left, or empty if they were free
     */
    public record Retirement(Groundsperson person, OptionalInt clubId) {
    }

    /**
     * A year on: everyone a year older and better or worse for it, some retire, newcomers join the pool, and the
     * contracts that ended are renewed at what the groundsperson is now worth at the club's level. The clubs left
     * without anyone are for {@link #fill} to see to.
     *
     * @param season    the season just ended
     * @param divisions the divisions the clubs play in next season
     */
    public static Winter winter(Groundstaff staff, Map<Integer, Division> divisions, int season, Set<String> taken,
                                RandomGenerator random) {
        List<Groundsperson> people = new ArrayList<>();
        List<Retirement> retired = new ArrayList<>();
        Set<Integer> gone = new HashSet<>();
        for (Groundsperson person : staff.people().stream().sorted(Comparator.comparingInt(Groundsperson::id))
                .toList()) {
            int change = random.nextInt(MOST_CHANGE + 1);
            Groundsperson older = person.aged(person.age() < PEAK_AGE ? person.skill() + change
                    : person.skill() - change);
            boolean retires = older.age() > LAST_AGE || older.age() >= RETIRING_AGE
                    && random.nextDouble() < (older.age() - RETIRING_AGE + 1) * RETIRING_PER_YEAR;
            if (retires) {
                gone.add(person.id());
                retired.add(new Retirement(older, staff.contractOf(person.id())
                        .map(c -> OptionalInt.of(c.clubId())).orElseGet(OptionalInt::empty)));
            } else {
                people.add(older);
            }
        }
        int next = staff.nextId();
        for (int i = 0; i < NEWCOMERS; i++) {
            people.add(newcomer(next + i, 24 + random.nextInt(14), 15 + random.nextInt(41), taken, random));
        }
        List<GroundspersonContract> contracts = new ArrayList<>();
        List<GroundspersonContract> renewed = new ArrayList<>();
        Groundstaff aged = new Groundstaff(people, List.of());
        for (GroundspersonContract contract : staff.contracts()) {
            Division division = divisions.get(contract.clubId());
            if (gone.contains(contract.groundspersonId()) || division == null) {
                continue;
            }
            if (contract.expirySeason() > season) {
                contracts.add(contract);
                continue;
            }
            Groundsperson person = aged.person(contract.groundspersonId()).orElseThrow();
            GroundspersonContract again = new GroundspersonContract(person.id(), contract.clubId(),
                    demand(person, division), season + MOST_SEASONS);
            contracts.add(again);
            renewed.add(again);
        }
        return new Winter(new Groundstaff(people, contracts, staff.requests()), retired, renewed);
    }
}
