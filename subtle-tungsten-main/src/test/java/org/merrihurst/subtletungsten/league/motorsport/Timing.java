package org.merrihurst.subtletungsten.league.motorsport;

import java.util.List;
import java.util.OptionalInt;

import org.merrihurst.subtletungsten.league.sport.StatBook;
import org.merrihurst.subtletungsten.league.squad.CareerLine;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

/**
 * The motorsport's figures for the pages: a driver's pace and racecraft. A career's line of figures is cricket's shape
 * (innings, runs, wickets), so a driver's brief and full figures are empty until it's a sport's payload.
 */
final class Timing implements StatBook {

    static final Timing INSTANCE = new Timing();

    static final Rating PACE = new Rating("PACE", "Pace", "Pace over a lap", "pace");
    static final Rating RACECRAFT = new Rating("RACECRAFT", "Craft", "Racecraft in traffic", "racecraft");

    @Override
    public List<Rating> ratings() {
        return List.of(PACE, RACECRAFT);
    }

    @Override
    public List<Rated> rate(LeaguePlayer player) {
        Driver driver = (Driver) player.athlete();
        return List.of(new Rated(PACE, driver.pace()), new Rated(RACECRAFT, driver.racecraft()));
    }

    @Override
    public String speciality(LeaguePlayer player) {
        return "driver";
    }

    @Override
    public List<String> summary(LeaguePlayer player) {
        Driver driver = (Driver) player.athlete();
        return List.of("pace " + driver.pace(), "racecraft " + driver.racecraft());
    }

    @Override
    public List<Rating> searched() {
        return ratings();
    }

    @Override
    public List<Rating> finer() {
        return List.of();
    }

    @Override
    public OptionalInt scout(LeaguePlayer player, Rating rating) {
        Driver driver = (Driver) player.athlete();
        return rating.equals(PACE) ? OptionalInt.of(driver.pace())
                : rating.equals(RACECRAFT) ? OptionalInt.of(driver.racecraft()) : OptionalInt.empty();
    }

    @Override
    public List<Column> scoutColumns() {
        return List.of(new Column("Pace", PACE.key(), null, true), new Column("Craft", RACECRAFT.key(), null, true));
    }

    @Override
    public List<Cell> scoutCells(LeaguePlayer player) {
        Driver driver = (Driver) player.athlete();
        return List.of(new Cell(String.valueOf(driver.pace()), true),
                new Cell(String.valueOf(driver.racecraft()), true));
    }

    @Override
    public List<Column> briefColumns() {
        return List.of();
    }

    @Override
    public List<Cell> brief(CareerLine line) {
        return List.of();
    }

    @Override
    public List<Column> figureColumns() {
        return List.of();
    }

    @Override
    public List<Cell> figures(CareerLine line) {
        return List.of();
    }
}
