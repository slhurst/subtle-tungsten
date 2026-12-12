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

    /**
     * The seasons of the user's CV that belong to one of their jobs: those at its club that it was held for. A season
     * is the CV's entry for the job the user held when it ended, so if they left a club and came back within one
     * season, it belongs to the later stint only.
     */
    public List<UserSeason> seasonsIn(UserJob job) {
        int index = jobs.indexOf(job);
        return seasons.stream().filter(s -> s.clubId() == job.clubId() && job.covers(s.season()))
                .filter(s -> jobs.subList(index + 1, jobs.size()).stream()
                        .noneMatch(later -> later.clubId() == job.clubId() && later.covers(s.season())))
                .toList();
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
