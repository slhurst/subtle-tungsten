package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.CareerHooks;
import org.merrihurst.subtletungsten.league.career.NewsItem;
import org.merrihurst.subtletungsten.league.cricket.groundspeople.Groundstaff;
import org.merrihurst.subtletungsten.model.league.Groundsperson;

import java.util.List;
import java.util.stream.Stream;

/**
 * Cricket's head groundspeople at the points of a career's year: the first staff are taken on as the career is
 * founded and the market for them is run over the winter ({@link Groundspeople}), each club pays its groundsperson's
 * wage week by week, and their names are kept from new players and staff.
 */
final class Groundskeepers implements CareerHooks {

    static final Groundskeepers INSTANCE = new Groundskeepers();

    private Groundskeepers() {
    }

    @Override
    public Career founded(Career career) {
        return Groundspeople.found(career);
    }

    @Override
    public Career winter(Career career, List<NewsItem> news) {
        return Groundspeople.winter(career, news);
    }

    @Override
    public long annualWage(Career career, int clubId) {
        return career.extension(Groundstaff.EXTENSION).annualWage(clubId);
    }

    @Override
    public Stream<String> names(Career career) {
        return career.extension(Groundstaff.EXTENSION).people().stream().map(Groundsperson::name);
    }
}
