package org.merrihurst.subtletungsten.league.career;

/**
 * Something that happened in the world, for the club's hub. Week 0 is the off-season.
 */
public record NewsItem(int season, int week, String text) {
}
