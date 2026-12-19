package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.market.MarketBook;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;

import java.util.List;
import java.util.Map;

/**
 * Something that happens to every career once a week, after the week's cricket. {@link Weekly} runs its steps in a
 * fixed order, each on the career the one before left, so a feature that acts every week is a new step in that list
 * rather than another stage written into {@code Weekly}.
 * <p>
 * A step that needs chance draws from a generator of its own ({@link Streams}), never one another step uses, so that
 * adding a step doesn't change what the others draw.
 */
public interface WeeklyStep {

    /**
     * @return the career after this step, in the same week
     */
    Career apply(Career career, Week week);

    /**
     * What a step is told about the week being played. The fixtures and results are shared by every step after it, so
     * a step reads them and never changes them.
     *
     * @param clubs    the clubs as they were when play began
     * @param book     the market as it was when play began, which a step that changes the market doesn't write to but
     *                 opens again from the career
     * @param fixtures the week's fixtures, in fixture order
     * @param results  every one of them played, by fixture id, with each player's figures
     * @param news     the week's news so far, which a step adds its own to, in order
     * @param arrivals what the user has come to so far, which a step adds to the same way
     * @param start    the career as the week began, before its business, which is what the user's own fixtures were
     *                 got ready from, as the pick page showed them
     * @param setUp    the career the week's other fixtures were set up from, after its business, so that a step can
     *                 work out again how a fixture was set up whatever the week changed afterwards. Both are only for
     *                 that: a step acts on the career it's given, never on these
     */
    record Week(int season, int week, Clubs clubs, MarketBook book, List<Fixture> fixtures,
                Map<Long, FixtureResult> results, List<NewsItem> news, List<Decision> arrivals,
                Career start, Career setUp) {
    }
}
