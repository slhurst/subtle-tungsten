package org.merrihurst.career.commerce;

import org.merrihurst.career.Career;
import org.merrihurst.career.UserEdit;
import org.merrihurst.career.coaches.CoachRoles;
import org.merrihurst.career.finance.StaffBudget;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.sport.Glossary;
import org.merrihurst.career.sport.Sport;
import org.merrihurst.career.squad.Medical;
import org.merrihurst.career.squad.YouthIntake;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * What the user's club spends on its staff: coaching, medical, youth and groundstaff. The computer's clubs spend their
 * division's standard; the user may set each line, within the board's budget, and the lines keep their share of the
 * standard when the club changes division.
 *
 * <p>These are the rules; the app's {@code StaffService} makes them under the career's lock.
 */
public final class StaffDesk {

    private StaffDesk() {
    }

    /** The most a line can be set to, against its standard. */
    static final int MOST = 2;

    /**
     * @param effects what the spending does, against the standard, a sentence each
     */
    public record Line(Kind kind, long spending, long standard, long most, List<String> effects) {
    }

    /**
     * @param ceiling what the board lets the club spend on staff in all: the standard, and whatever is left of its
     *                wage budget
     * @param headroom what's left of the wage budget, if the board has set one
     */
    public record Report(List<Line> lines, long total, long standardTotal, long ceiling, Optional<Long> headroom) {
    }

    public static Report report(Career career) {
        int club = UserEdit.club(career);
        Division division = career.competition().divisions().get(club);
        StaffBudget budget = career.money().staff().getOrDefault(club, StaffBudget.standard(division));
        StaffBudget standard = StaffBudget.standard(division);
        List<Line> lines = new ArrayList<>();
        for (Kind kind : Kind.values()) {
            long spending = kind.of(budget);
            long usual = kind.of(standard);
            // Coaches can cost more than any line may be set to, as what they're paid isn't set here
            long most = kind == Kind.COACHING ? Math.max(usual * MOST, spending) : usual * MOST;
            lines.add(new Line(kind, spending, usual, most, effects(kind, spending, usual, division,
                    career.sport())));
        }
        Optional<Long> headroom = headroom(career, club);
        return new Report(List.copyOf(lines), budget.total(), standard.total(), ceiling(standard, headroom), headroom);
    }

    /**
     * @return what spending this on a line does, against its standard
     */
    public static List<String> effects(Kind kind, long spending, long standard, Division division, Sport sport) {
        Glossary glossary = sport.glossary();
        return switch (kind) {
            case COACHING -> List.of("Pays the " + coaches(sport.coachRoles()) + ", so it follows whom the club hires."
                    + " Better coaches bring players on faster and keep them in better form.");
            case MEDICAL -> List.of("An injury keeps a player out " + percent(Medical.layOffSaving(spending))
                    + "% less long than it would with no medical staff ("
                    + percent(Medical.layOffSaving(standard)) + "% at the standard).",
                    tiredness(glossary.tired(), Medical.loadKept((double) spending / standard)));
            case YOUTH -> {
                int places = YouthIntake.places(spending) - YouthIntake.places(standard);
                long gain = Math.round(YouthIntake.potentialGain(standard, spending));
                String intake = "The academy's winter intake";
                yield List.of(places == 0 ? intake + " is as large as usual."
                                : intake + " has " + Math.abs(places) + (places > 0 ? " more" : " fewer")
                                + (Math.abs(places) == 1 ? " youngster" : " youngsters") + " than usual.",
                        gain == 0 ? "Its youngsters' potential is as usual."
                                : "Its youngsters' potential is " + Math.abs(gain) + (gain > 0 ? " higher" : " lower")
                                + " than usual.",
                        "With the coaching, it decides how fast the academy's youngsters grow.");
            }
            case GROUND_STAFF -> glossary.groundStaff().apply((double) spending / standard);
        };
    }

    /**
     * @return the coaches, as "head coach, batting coach and bowling coach"
     */
    private static String coaches(CoachRoles roles) {
        List<String> labels = roles.all().stream().map(r -> r.label().toLowerCase(Locale.UK)).toList();
        return labels.size() == 1 ? labels.getFirst()
                : String.join(", ", labels.subList(0, labels.size() - 1)) + " and " + labels.getLast();
    }

    private static String tiredness(String tired, double kept) {
        long change = percent(Math.abs(1 - kept));
        if (change == 0) {
            return tired + " carry a match's tiredness into the next as usual.";
        }
        return tired + " carry " + change + "% " + (kept < 1 ? "less" : "more")
                + " of a match's tiredness into the next than usual.";
    }

    private static long percent(double share) {
        return Math.round(share * 100);
    }

    /**
     * @return what the board lets the club spend on staff in all
     */
    public static long ceiling(Career career, int club) {
        return ceiling(StaffBudget.standard(career.competition().divisions().get(club)), headroom(career, club));
    }

    private static long ceiling(StaffBudget standard, Optional<Long> headroom) {
        return standard.total() + headroom.map(h -> Math.max(0, h)).orElse(0L);
    }

    /**
     * @return what's left of the board's wage budget after the wage bill, if the board has set one
     */
    private static Optional<Long> headroom(Career career, int club) {
        long wages = CashForecast.wageBill(career, club);
        return career.management().targetsFor(club).map(t -> t.wageBudget() - wages);
    }

    /**
     * One of the staff lines.
     */
    public enum Kind {
        COACHING("Coaching"),
        MEDICAL("Medical"),
        YOUTH("Youth"),
        GROUND_STAFF("Groundstaff");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }

        public long of(StaffBudget budget) {
            return switch (this) {
                case COACHING -> budget.coaching();
                case MEDICAL -> budget.medical();
                case YOUTH -> budget.youth();
                case GROUND_STAFF -> budget.groundStaff();
            };
        }
    }

    public static Career set(Career career, StaffBudget asked) {
        int club = UserEdit.club(career);
        Division division = career.competition().divisions().get(club);
        StaffBudget standard = StaffBudget.standard(division);
        // The coaching line is what the coaches are paid, which only hiring changes
        StaffBudget budget = career.coaches().employs(club)
                ? asked.withCoaching(career.coaches().annualWages(club)) : asked;
        for (Kind kind : Kind.values()) {
            if (kind == Kind.COACHING && career.coaches().employs(club)) {
                continue;
            }
            if (kind.of(budget) > kind.of(standard) * MOST) {
                throw new IllegalArgumentException(kind.label() + " can't be more than £" + kind.of(standard) * MOST
                        + " a year here");
            }
        }
        long ceiling = ceiling(standard, headroom(career, club));
        if (budget.total() > ceiling && budget.total() > career.money().staff().getOrDefault(club, standard).total()) {
            throw new IllegalArgumentException("The board allows no more than £" + ceiling + " a year on staff");
        }
        var all = new HashMap<>(career.money().staff());
        all.put(club, budget);
        return career.withMoney(career.money().withStaff(all));
    }
}
