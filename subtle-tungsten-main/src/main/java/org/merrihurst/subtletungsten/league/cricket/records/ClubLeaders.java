package org.merrihurst.subtletungsten.league.cricket.records;

import org.merrihurst.subtletungsten.league.cricket.CricketLine;
import org.merrihurst.subtletungsten.league.squad.CareerRecord;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

/**
 * A side's all-time run scorers and wicket takers, added up from the players' career records.
 */
public final class ClubLeaders {

    private ClubLeaders() {
    }

    /**
     * @param line what they did for the side
     */
    public record Leader(int playerId, CricketLine line) {
    }

    /**
     * @param format the format counted, or {@code null} for all of them
     * @param figure what they're ranked by, which those with none of it aren't
     * @return the first {@code size} of those who have played for the side, best first
     */
    public static List<Leader> of(Map<Integer, CareerRecord> records, int clubId, CompetitionFormat format,
                                  ToIntFunction<CricketLine> figure, int size) {
        return records.entrySet().stream()
                .map(e -> new Leader(e.getKey(), e.getValue().entries().stream()
                        .filter(x -> x.clubId() == clubId && (format == null || x.format() == format))
                        .map(x -> CricketLine.of(x.line())).reduce(CricketLine.NONE, CricketLine::plus)))
                .filter(l -> figure.applyAsInt(l.line()) > 0)
                .sorted(Comparator.comparingInt((Leader l) -> figure.applyAsInt(l.line())).reversed()
                        .thenComparingInt(Leader::playerId))
                .limit(size).toList();
    }
}
