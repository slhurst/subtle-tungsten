package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.Set;

/**
 * The Challenge Cup's rounds. With 60 amateur clubs and the 70 of the pyramid, only the first needs byes: its 18 ties
 * and 24 byes leave 42, and every round after it is full, down to the 32 of the third round proper.
 */
public enum CupRound {
    FIRST_QUALIFYING("First qualifying round", 42, 1_000, Set.of()),
    SECOND_QUALIFYING("Second qualifying round", 32, 2_000,
            Set.of(CountyPyramid.NATIONAL_NORTH, CountyPyramid.NATIONAL_SOUTH)),
    FIRST("First round", 28, 5_000, Set.of(CountyPyramid.THREE, CountyPyramid.FOUR)),
    SECOND("Second round", 20, 10_000, Set.of(CountyPyramid.TWO)),
    THIRD("Third round", 16, 20_000, Set.of(CountyPyramid.ONE)),
    FOURTH("Fourth round", 8, 40_000, Set.of()),
    QUARTER_FINAL("Quarter-finals", 4, 80_000, Set.of()),
    SEMI_FINAL("Semi-finals", 2, 150_000, Set.of()),
    FINAL("Final", 1, 400_000, Set.of());

    private final String label;
    private final int survivors;
    private final int winnerPrize;
    private final Set<Division> joining;

    CupRound(String label, int survivors, int winnerPrize, Set<Division> joining) {
        this.label = label;
        this.survivors = survivors;
        this.winnerPrize = winnerPrize;
        this.joining = joining;
    }

    /**
     * @param number as {@code Fixture.cupRound} has it, from 1
     */
    public static CupRound of(int number) {
        if (number < 1 || number > values().length) {
            throw new IllegalArgumentException("There is no cup round " + number);
        }
        return values()[number - 1];
    }

    /**
     * @return the round as {@code Fixture.cupRound} has it, from 1
     */
    public int number() {
        return ordinal() + 1;
    }

    public String label() {
        return label;
    }

    /**
     * @return how many clubs are left once it's been played
     */
    public int survivors() {
        return survivors;
    }

    /**
     * @return the prize in pounds for winning a tie in this round
     */
    public int winnerPrize() {
        return winnerPrize;
    }

    /**
     * @return the prize in pounds for losing a tie in this round, which only the beaten finalist gets
     */
    public int loserPrize() {
        return this == FINAL ? 200_000 : 0;
    }

    /**
     * @return the divisions whose clubs enter in this round; the amateurs enter in the first, which is in no division
     */
    public Set<Division> joining() {
        return joining;
    }

    /**
     * @return what each club takes from a tie's gate, which is split evenly, the odd pound going to the home side (or at
     *         the neutral final, the first drawn)
     */
    public static GateShares splitGate(long gate) {
        return new GateShares(gate - gate / 2, gate / 2);
    }

    public record GateShares(long home, long away) {
    }
}
