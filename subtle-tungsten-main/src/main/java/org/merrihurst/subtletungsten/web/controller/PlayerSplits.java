package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.career.Career;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.subtletungsten.league.cricket.CricketStatBook;
import org.merrihurst.subtletungsten.league.cricket.records.Records;
import org.merrihurst.subtletungsten.league.cricket.records.Splits;

import java.util.ArrayList;
import java.util.List;

/**
 * A player's figures split by where they batted, by innings of the match and by pitch, in each format they've played
 * ({@link Splits}), as their page shows them under the career figures.
 */
final class PlayerSplits {

    private PlayerSplits() {
    }

    /**
     * The player's splits, a format to each, or none until they've batted or bowled since splits were kept.
     */
    record View(List<Format> splitFormats) implements PageModel.Part {
    }

    /**
     * One format's splits.
     *
     * @param open whether it's shown unfolded, as the first is
     */
    record Format(String label, boolean open, List<Row> positions, List<Row> innings, List<Row> pitches) {
    }

    /**
     * One line of splits. A batting figure is a dash in a line without an innings, and a bowling one in a line without
     * a ball bowled or a run conceded, so that a line of only one says nothing of the other.
     */
    record Row(String label, String batted, String notOut, String runs, String highScore, String average,
               String strikeRate, String overs, String conceded, String wickets, String bowlingAverage,
               String economy) {
    }

    static View of(Career career, int playerId) {
        Splits splits = career.sport().extensions().contains(Splits.EXTENSION)
                ? career.extension(Splits.EXTENSION) : Splits.EMPTY;
        List<Format> formats = new ArrayList<>();
        for (CompetitionFormat format : splits.formats(playerId)) {
            formats.add(new Format(SquadController.format(format), formats.isEmpty(),
                    rows(splits.of(playerId, format, Splits.Kind.POSITION)),
                    rows(splits.of(playerId, format, Splits.Kind.INNINGS)),
                    rows(splits.of(playerId, format, Splits.Kind.PITCH))));
        }
        return new View(formats);
    }

    private static List<Row> rows(List<Splits.Line> lines) {
        return lines.stream().map(l -> row(label(l), l)).toList();
    }

    private static String label(Splits.Line line) {
        return switch (line.kind()) {
            case POSITION -> String.valueOf(line.index());
            case INNINGS -> Records.ordinal(line.index());
            case PITCH -> line.pitch().label();
        };
    }

    static Row row(String label, Splits.Line l) {
        boolean batted = l.innings() > 0;
        // A spell of only wides and no-balls has no legal ball but still has runs to show
        boolean bowled = l.ballsBowled() > 0 || l.runsConceded() > 0;
        return new Row(label,
                batted ? String.valueOf(l.innings()) : "-",
                batted ? String.valueOf(l.innings() - l.dismissals()) : "-",
                batted ? String.valueOf(l.runs()) : "-",
                batted ? String.valueOf(l.highScore()) : "-",
                batted ? CricketStatBook.number(l.battingAverage()) : "-",
                batted ? CricketStatBook.number(l.strikeRate()) : "-",
                // Overs of six, as the career figures count them
                bowled ? l.ballsBowled() / 6 + "." + l.ballsBowled() % 6 : "-",
                bowled ? String.valueOf(l.runsConceded()) : "-",
                bowled ? String.valueOf(l.wickets()) : "-",
                bowled ? CricketStatBook.number(l.bowlingAverage()) : "-",
                bowled ? CricketStatBook.number(l.economy()) : "-");
    }
}
