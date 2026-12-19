package org.merrihurst.career.model;

import java.util.List;

/**
 * A made-up pyramid for the tests of the career's rules over divisions, on every level the career's tables of money
 * and standards know: four professional tiers and two regional leagues below them, with a smaller women's pyramid
 * standing with the men's. It belongs to no sport, so a test of a rule that goes only by a division's level needs no
 * sport's divisions.
 */
public final class Tiers {

    public static final Division FIRST = new Division("FIRST", "First Division", "First", true, 1, Category.MEN,
            null, null, 0);
    public static final Division SECOND = new Division("SECOND", "Second Division", "Second", true, 2, Category.MEN,
            null, FIRST, 1);
    public static final Division THIRD = new Division("THIRD", "Third Division", "Third", true, 3, Category.MEN,
            null, SECOND, 2);
    public static final Division FOURTH = new Division("FOURTH", "Fourth Division", "Fourth", true, 4, Category.MEN,
            null, THIRD, 3);
    public static final Division NORTH = new Division("NORTH", "Northern League", "North", true, 5, Category.MEN,
            null, FOURTH, 4);
    public static final Division SOUTH = new Division("SOUTH", "Southern League", "South", true, 5, Category.MEN,
            null, FOURTH, 5);
    public static final Division WOMEN_FIRST = new Division("WOMEN_FIRST", "Women's First Division", "Women's First",
            true, 1, Category.WOMEN, FIRST, null, 6);
    public static final Division WOMEN_SECOND = new Division("WOMEN_SECOND", "Women's Second Division",
            "Women's Second", true, 2, Category.WOMEN, SECOND, WOMEN_FIRST, 7);
    public static final Division WOMEN_NORTH = new Division("WOMEN_NORTH", "Women's Northern League",
            "Women's North", true, 3, Category.WOMEN, NORTH, WOMEN_SECOND, 8);
    public static final Division WOMEN_SOUTH = new Division("WOMEN_SOUTH", "Women's Southern League",
            "Women's South", true, 3, Category.WOMEN, SOUTH, WOMEN_SECOND, 9);

    public static final Pyramid PYRAMID = new Pyramid(List.of(FIRST, SECOND, THIRD, FOURTH, NORTH, SOUTH, WOMEN_FIRST,
            WOMEN_SECOND, WOMEN_NORTH, WOMEN_SOUTH));

    private Tiers() {
    }
}
