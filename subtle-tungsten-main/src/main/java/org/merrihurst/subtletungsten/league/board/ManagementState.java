package org.merrihurst.subtletungsten.league.board;

import java.util.List;
import java.util.Optional;

/**
 * Who manages whom, and the jobs going: all a career keeps of its managers and boards.
 */
public record ManagementState(int season, int userManagerId, List<Manager> managers, List<Appointment> appointments,
                              List<SeasonTargets> targets, List<Vacancy> vacancies, List<JobOffer> offers) {
    public ManagementState {
        managers = List.copyOf(managers);
        appointments = List.copyOf(appointments);
        targets = List.copyOf(targets);
        vacancies = List.copyOf(vacancies);
        offers = List.copyOf(offers);
    }

    public Manager user() {
        return manager(userManagerId);
    }

    public Manager manager(int managerId) {
        return managers.stream().filter(m -> m.id() == managerId).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No manager " + managerId));
    }

    /**
     * @return the user's job, if they have one
     */
    public Optional<Appointment> userAppointment() {
        return appointments.stream().filter(a -> a.managerId() == userManagerId).findFirst();
    }

    public Optional<Appointment> appointment(int clubId) {
        return appointments.stream().filter(a -> a.clubId() == clubId).findFirst();
    }

    public Optional<SeasonTargets> targetsFor(int clubId) {
        return targets.stream().filter(t -> t.clubId() == clubId).findFirst();
    }
}
