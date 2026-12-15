package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.league.career.WomensSeason;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.commerce.FinanceService;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.TierEconomics;

import org.merrihurst.subtletungsten.league.world.ClubIds;
import java.util.ArrayList;
import java.util.List;

/**
 * What the hub should point out at its top: offers waiting, a club close to trouble and, late in the season, players
 * about to leave.
 */
final class MoneyAlerts {

    /**
     * A line on the hub that links to a page.
     *
     * @param dismissKey   where the browser remembers that the user has dismissed it, or {@code null} if it can't be
     *                     dismissed
     * @param dismissItems what it's about, separated by spaces. Once dismissed it stays hidden until it's about
     *                     something it wasn't when it was dismissed.
     */
    record Alert(String text, String href, boolean serious, String dismissKey, String dismissItems) {

        Alert(String text, String href, boolean serious) {
            this(text, href, serious, null, null);
        }

        public boolean dismissible() {
            return dismissKey != null;
        }
    }

    private MoneyAlerts() {
    }

    /**
     * The hub's alerts.
     */
    record Section(List<Alert> moneyAlerts, boolean anyMoneyAlerts) implements PageModel.Part {
    }

    /**
     * @return why the club is in administration, in full sentences
     */
    static String explain(FinanceService.Insolvency insolvency) {
        boolean winter = insolvency.winter();
        return "The club is in administration: it was " + CareerMoney.pounds(-insolvency.balance())
                + " overdrawn " + (winter ? "in the winter after the " + insolvency.season() + " season"
                : "in week " + insolvency.week() + " of " + insolvency.season())
                + ", past the limit of " + CareerMoney.pounds(insolvency.overdraft()) + ". Over "
                + (winter ? "that winter " : "the season to then ") + CareerMoney.pounds(insolvency.income())
                + " came in and " + CareerMoney.pounds(insolvency.costs()) + " went out, "
                + CareerMoney.pounds(insolvency.wages()) + " of it players' wages"
                + (winter ? ", which are paid all year while gates only come in during the season" : "")
                + ". It lasts until the balance is back to " + CareerMoney.pounds(0) + ".";
    }

    static Section section(Career career) {
        List<Alert> alerts = alerts(career);
        return new Section(alerts, !alerts.isEmpty());
    }

    static List<Alert> alerts(Career career) {
        List<Alert> alerts = new ArrayList<>();
        if (career.userBusiness().isEmpty()) {
            return alerts;
        }
        int club = career.userBusiness().getAsInt();
        long offers = career.money().commerce().offersFor(club).stream().map(o -> o.slot()).distinct().count();
        if (offers > 0) {
            alerts.add(new Alert(offers + (offers == 1 ? " sponsor slot has" : " sponsor slots have")
                    + " offers waiting. Carrying on settles them as the club's commercial staff see fit.",
                    "/career/sponsors", false));
        }
        ClubFinances finances = career.money().finances().get(ClubIds.clubOf(club));
        TierEconomics tier = TierEconomics.of(career.competition().divisions().get(club));
        FinanceService.Standing standing = FinanceService.standing(finances, tier);
        if (standing == FinanceService.Standing.ADMINISTRATION) {
            alerts.add(new Alert(FinanceService.insolvency(finances, tier).map(i -> explain(i))
                    .orElseThrow(), "/career/finances", true));
        } else if (standing == FinanceService.Standing.DANGER) {
            alerts.add(new Alert("The club is close to its overdraft limit.", "/career/finances", true));
        }
        if (standing != FinanceService.Standing.ADMINISTRATION
                && FinanceService.report(career).lowPoint().filter(w -> w.balance() < -tier.overdraft())
                .isPresent()) {
            alerts.add(new Alert("On current forecasts the club will pass its overdraft limit and go into "
                    + "administration before next season.",
                    "/career/finances", true));
        }
        ClubPages.contractAlert(WomensSeason.forUser(career)).ifPresent(alerts::add);
        return alerts;
    }
}
