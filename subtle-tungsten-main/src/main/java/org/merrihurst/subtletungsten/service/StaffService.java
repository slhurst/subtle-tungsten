package org.merrihurst.subtletungsten.service;


import org.merrihurst.subtletungsten.league.finance.StaffBudget;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.merrihurst.subtletungsten.league.commerce.StaffDesk;
import org.springframework.stereotype.Component;

import static org.merrihurst.subtletungsten.league.commerce.StaffDesk.*;

import java.util.UUID;

/**
 * What the user's club spends on its staff: coaching, medical, youth and groundstaff. The computer's clubs spend their
 * division's standard; the user may set each line, within the board's budget, and the lines keep their share of the
 * standard when the club changes division.
 */
@Component
public class StaffService {

    private final CareerRepository careers;

    public StaffService(CareerRepository careers) {
        this.careers = careers;
    }

    /**
     * Sets what the club spends on each line from this week on. A club with coaches spends on coaching what it pays
     * them, whatever is asked.
     *
     * @throws IllegalArgumentException if a line is below nothing or above twice its standard, or the total is beyond
     *                                  what the board allows
     */
    public void set(UUID clientId, StaffBudget budget) {
        Edits.edit(careers, clientId, career -> StaffDesk.set(career, budget));
    }

}
