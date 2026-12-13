package org.merrihurst.subtletungsten.league.finance;

import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.model.league.Stand;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A club's ground and what's being built on it. A stand being extended is closed until the work is done.
 */
public record Stadium(Ground ground, List<BuildingWork> works) {
    public Stadium {
        Objects.requireNonNull(ground, "ground");
        works = List.copyOf(works);
    }

    public static Stadium of(Ground ground) {
        return new Stadium(ground, List.of());
    }

    /**
     * @return the seats that can be sold while the work goes on
     */
    public int openCapacity() {
        return ground.stands().stream()
                .filter(s -> works.stream().noneMatch(w -> w.project().kind() == BuildingProject.Kind.EXTEND_STAND
                        && w.project().stand().equals(s.name())))
                .mapToInt(Stand::capacity)
                .sum();
    }

    /**
     * @return whether the project makes sense here and nothing under way gets in its way
     */
    public boolean canStart(BuildingProject project) {
        boolean standExists = ground.stands().stream().anyMatch(s -> s.name().equals(project.stand()));
        boolean busy = works.stream().anyMatch(w -> {
            BuildingProject other = w.project();
            return project.stand() == null ? other.kind() == project.kind() : project.stand().equals(other.stand());
        });
        return !busy && switch (project.kind()) {
            case NEW_STAND -> !standExists;
            case EXTEND_STAND -> standExists;
            case FLOODLIGHTS -> !ground.floodlights();
            case HOSPITALITY -> true;
            case PAVILION -> ground.pavilion() < BuildingProject.BEST_PAVILION;
        };
    }

    /**
     * Starts work, which must be paid for separately (see {@link FinanceEngine#borrow} and
     * {@link LedgerCategory#BUILDING}).
     */
    public Stadium start(BuildingProject project) {
        if (!canStart(project)) {
            throw new IllegalArgumentException(ground.name() + " can't take " + project);
        }
        List<BuildingWork> all = new ArrayList<>(works);
        all.add(new BuildingWork(project, project.weeks(ground.pavilion())));
        return new Stadium(ground, all);
    }

    /**
     * @return the stadium a week on, with whatever was finished now part of the ground
     */
    public Stadium weekPasses() {
        Ground built = ground;
        List<BuildingWork> left = new ArrayList<>();
        for (BuildingWork work : works) {
            if (work.weeksLeft() > 1) {
                left.add(new BuildingWork(work.project(), work.weeksLeft() - 1));
            } else {
                built = finish(built, work.project());
            }
        }
        return new Stadium(built, left);
    }

    /**
     * @return the stadium so many weeks on, such as the off-season's, which has no fixtures but goes on building
     */
    public Stadium weeksPass(int weeks) {
        Stadium stadium = this;
        for (int week = 0; week < weeks && !stadium.works.isEmpty(); week++) {
            stadium = stadium.weekPasses();
        }
        return stadium;
    }

    private static Ground finish(Ground ground, BuildingProject project) {
        List<Stand> stands = new ArrayList<>(ground.stands());
        boolean floodlights = ground.floodlights();
        int pavilion = ground.pavilion();
        int boxes = ground.hospitalityBoxes();
        switch (project.kind()) {
            case NEW_STAND -> stands.add(new Stand(project.stand(), project.amount()));
            case EXTEND_STAND -> stands.replaceAll(s -> s.name().equals(project.stand())
                    ? new Stand(s.name(), s.capacity() + project.amount()) : s);
            case FLOODLIGHTS -> floodlights = true;
            case HOSPITALITY -> boxes += project.amount();
            case PAVILION -> pavilion++;
        }
        return new Ground(ground.clubId(), ground.name(), stands, floodlights, pavilion, boxes, ground.pitchLeaning(),
                ground.boundaryMetres());
    }
}
