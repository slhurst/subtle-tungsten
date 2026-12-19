package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.service.CareerService;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.cricket.records.Achievement;
import org.merrihurst.subtletungsten.league.cricket.records.Achievements;
import org.merrihurst.subtletungsten.league.cricket.records.Feat;
import org.merrihurst.subtletungsten.league.cricket.records.Feats;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.ModelAndView;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The manager's achievements: those earned, and what there is still to try.
 */
@Controller
public class CareerAchievementsController {

    private final ClientSession clientSession;
    private final CareerService careers;
    private final ClubRepository clubs;

    public CareerAchievementsController(ClientSession clientSession, CareerService careers, ClubRepository clubs) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.clubs = clubs;
    }

    /**
     * @param when with whom and when it was first earned, empty if it hasn't been
     */
    public record Row(String title, String description, boolean earned, String when) {
    }

    record AchievementsPage(CareerPages.Menu menu, int earned, int total, List<Row> seasons, List<Row> matches) {
    }

    @GetMapping("/career/achievements")
    public ModelAndView achievements(HttpServletRequest request, HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        if (visit.career().isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        return PageModel.view("careerAchievements", page(visit.career().get(), clubs));
    }

    static AchievementsPage page(Career career, ClubRepository repository) {
        Clubs names = new Clubs(repository, career);
        Map<Achievement, Feat> earned = new EnumMap<>(Achievement.class);
        Achievements.adding(career.extension(Feats.EXTENSION).earned(),
                Achievements.fromSeasons(career.management().seasons()))
                .forEach(feat -> earned.put(feat.achievement(), feat));
        return new AchievementsPage(CareerPages.menu(CareerPages.Page.ACHIEVEMENTS, career), earned.size(),
                Achievement.values().length, rows(Achievement.Kind.SEASON, earned, names),
                rows(Achievement.Kind.MATCH, earned, names));
    }

    private static List<Row> rows(Achievement.Kind kind, Map<Achievement, Feat> earned, Clubs names) {
        return Arrays.stream(Achievement.values()).filter(a -> a.kind() == kind).map(a -> {
            Feat feat = earned.get(a);
            return new Row(a.title(), a.description(), feat != null, feat == null ? "" : when(feat, names));
        }).toList();
    }

    private static String when(Feat feat, Clubs names) {
        return names.club(feat.clubId()).name()
                + (feat.opponentId() == 0 ? "" : " v " + names.club(feat.opponentId()).name())
                + (feat.week() == 0 ? ", " : ", week " + feat.week() + " of ") + feat.season();
    }
}
