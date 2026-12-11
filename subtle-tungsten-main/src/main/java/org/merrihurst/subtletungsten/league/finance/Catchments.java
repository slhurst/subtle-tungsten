package org.merrihurst.subtletungsten.league.finance;

import org.merrihurst.subtletungsten.model.league.Club;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Divides a county's people between the county club and the city clubs inside it. A city's people are fought over:
 * the more popular the city club is beside the county club, the more of them it takes.
 */
public final class Catchments {
    static final double LEAST_CITY_SHARE = 0.2;
    static final double MOST_CITY_SHARE = 0.8;

    /**
     * The county club always keeps this much of its people, however many cities it has.
     */
    static final double COUNTY_KEEPS = 0.25;

    private Catchments() {
    }

    /**
     * @param county     the county club
     * @param cities     the city clubs sharing its catchment
     * @param popularity the clubs' popularity by id; a missing club has an ordinary following
     * @return the people each of these clubs can draw on, by club id
     */
    public static Map<Integer, Integer> split(Club county, List<Club> cities, Map<Integer, Popularity> popularity) {
        long contested = cities.stream().mapToLong(Club::population).sum();
        // Cities that together outnumber what their county can give up each fight for proportionally fewer
        double scale = contested == 0 ? 0 : Math.min(1, county.population() * (1 - COUNTY_KEEPS) / contested);
        double countyScore = popularity.getOrDefault(county.id(), Popularity.ORDINARY).score();
        Map<Integer, Integer> people = new HashMap<>();
        int left = county.population();
        for (Club city : cities) {
            double cityScore = popularity.getOrDefault(city.id(), Popularity.ORDINARY).score();
            double total = cityScore + countyScore;
            double share = total == 0 ? 0.5
                    : Math.clamp(cityScore / total, LEAST_CITY_SHARE, MOST_CITY_SHARE);
            int taken = (int) (city.population() * scale * share);
            // The rest of the city supports the county, which is already counted in the county's people
            people.put(city.id(), taken);
            left -= taken;
        }
        people.put(county.id(), left);
        return people;
    }
}
