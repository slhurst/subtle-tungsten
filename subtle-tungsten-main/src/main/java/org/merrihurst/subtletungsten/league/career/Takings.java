package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.commerce.Commerce;
import org.merrihurst.subtletungsten.league.finance.Cash;
import org.merrihurst.subtletungsten.league.finance.HostedDay;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What a club, or a women's side, took from a week's events, as an {@link IncomeSource} adds it up before the week's
 * accounts are settled. It's added to as the week's fixtures are gone through, so it's mutable, and it's never kept
 * beyond the week.
 */
public final class Takings {
    private final List<HostedDay> hostedDays = new ArrayList<>();
    private final List<Cash> other = new ArrayList<>();
    private int travelDays;
    private final Map<Long, Commerce.Crowd> crowds = new HashMap<>();
    private final Map<Long, Integer> evenings = new HashMap<>();

    /**
     * @return the days the club was at home, whose gates and what the crowd spent are posted when the week is settled
     */
    public List<HostedDay> hostedDays() {
        return hostedDays;
    }

    /**
     * @return money already worked out, such as a share of a cup gate or prize money
     */
    public List<Cash> other() {
        return other;
    }

    /**
     * @return the days the club was away, which its travel is paid for
     */
    public int travelDays() {
        return travelDays;
    }

    public void addTravel(int days) {
        travelDays += days;
    }

    /**
     * @return the crowds of the user's own fixtures, by fixture id, which are the only ones read again
     */
    public Map<Long, Commerce.Crowd> crowds() {
        return crowds;
    }

    /**
     * @return where in the home days each of the club's evening matches is, by fixture id, so that one half of a
     * double-header can be found again; the home days are only added to until the double-headers are shared, so the
     * places hold
     */
    public Map<Long, Integer> evenings() {
        return evenings;
    }
}
