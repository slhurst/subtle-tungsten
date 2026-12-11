package org.merrihurst.subtletungsten.league.board;

import java.util.List;
import java.util.Optional;

/**
 * Who manages whom, and the jobs going: all a career keeps of its managers and boards.
 */
public record ManagementState(int season, int userManagerId, List<Manager> managers, List<Appointment> appointments,
                              List<SeasonTargets> targets, List<Vacancy> vacancies, List<JobOffer> offers,
                              List<UserJob> jobs, List<UserSeason> seasons) {
    public ManagementState {
        jobs = jobs == null ? List.of() : List.copyOf(jobs);
        seasons = seasons == null ? List.of() : List.copyOf(seasons);
        managers = List.copyOf(managers);
        appointments = List.copyOf(appointments);
        targets = List.copyOf(targets);
        vacancies = List.copyOf(vacancies);
        offers = List.copyOf(offers);
    }

    public ManagementState(int season, int userManagerId, List<Manager> managers, List<Appointment> appointments,
                           List<SeasonTargets> targets, List<Vacancy> vacancies, List<JobOffer> offers) {
        this(season, userManagerId, managers, appointments, targets, vacancies, offers, List.of(), List.of());
    }

    /**
     * @return this, with the season added to the user's CV
     */
    public ManagementState withSeason(UserSeason added) {
        List<UserSeason> all = new java.util.ArrayList<>(seasons);
        all.add(added);
        return new ManagementState(season, userManagerId, managers, appointments, targets, vacancies, offers, jobs,
                all);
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
