package org.merrihurst.career.motorsport;

import java.util.List;
import java.util.OptionalInt;

import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.model.PlayerPerformance;
import org.merrihurst.career.sport.StatBook;
import org.merrihurst.career.squad.CareerLine;

/**
 * The motorsport's figures for the pages: a driver's pace and racecraft, and their starts, wins, podiums and points.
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

    /** A motorsport's one part: everyone drives. */
    private static final Part DRIVER = new Part("DRIVER", "Driver");

    @Override
    public List<Part> parts() {
        return List.of(DRIVER);
    }

    @Override
    public Part part(LeaguePlayer player) {
        return DRIVER;
    }

    @Override
    public String speciality(LeaguePlayer player) {
        return "driver";
    }

    /**
     * @return nothing, as a driver here is told apart by their ratings alone
     */
    @Override
    public Style style(LeaguePlayer player) {
        return null;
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
    public RaceLine line(PlayerPerformance performance) {
        return RaceLine.of(performance);
    }

    @Override
    public List<Column> briefColumns() {
        return List.of(new Column("Wins", "wins", null, true), new Column("Pts", "points", null, true));
    }

    @Override
    public List<Cell> brief(CareerLine line) {
        RaceLine race = race(line);
        return List.of(cell(race.wins()), cell(race.points()));
    }

    @Override
    public List<Column> figureColumns() {
        return List.of(new Column("Starts", "starts", null, true), new Column("Wins", "wins", null, true),
                new Column("Podiums", "podiums", null, true), new Column("Pts", "points", null, true));
    }

    @Override
    public List<Cell> figures(CareerLine line) {
        RaceLine race = race(line);
        return List.of(cell(race.matches()), cell(race.wins()), cell(race.podiums()), cell(race.points()));
    }

    private static RaceLine race(CareerLine line) {
        return line.matches() == 0 ? new RaceLine(0, 0, 0, 0) : (RaceLine) line;
    }

    private static Cell cell(int value) {
        return new Cell(String.valueOf(value), true);
    }
}
