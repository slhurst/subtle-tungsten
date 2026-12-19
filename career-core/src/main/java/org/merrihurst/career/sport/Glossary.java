package org.merrihurst.career.sport;

import java.util.List;
import java.util.Objects;
import java.util.function.DoubleFunction;

/**
 * The words a sport lends the career's pages, where a page that isn't the sport's own would otherwise have to name the
 * sport's things. Each entry is what the sport says, written to sit where the page puts it, so a page reads as it did
 * when it named them itself. An entry is added when a page needs it, not ahead of one, and each says what motorsport,
 * the second sport the framework is shaped against, would put there, to keep the entries real.
 *
 * @param coaching what the coaches each bring on, after the page has said that each is judged against the usual. A
 *                 sentence. Motorsport: "The driver coach brings on the drivers' racecraft, and the team manager the
 *                 side's form at every race."
 * @param tired    who carries a match's tiredness into the next, whom the medical staff look after, as the subject of
 *                 the staff page's sentence about it, with a capital: "Bowlers". Motorsport: "Drivers"
 * @param groundStaff what spending on the ground staff does, given the spending as a share of the standard (1 being
 *                    the standard): sentences for the staff page. Motorsport, whose circuits aren't its teams': the
 *                    plain line, that they keep the team's base in order.
 * @param sponsorLines the sport's lines among those that say who a sponsor is on the sponsors page
 * @param facilities what a club's own building is called ({@link org.merrihurst.career.model.Ground#facilities()}), in
 *                   the middle of a sentence, as in "work on a better pavilion": cricket's "pavilion". Motorsport:
 *                   "factory"
 */
public record Glossary(String coaching, String tired, DoubleFunction<List<String>> groundStaff,
                       SponsorLines sponsorLines, String facilities) {

    /** What a sport whose ground staff change nothing says of them. */
    public static final DoubleFunction<List<String>> PLAIN_GROUND_STAFF =
            _ -> List.of("They keep the club's ground in order.");

    /**
     * The lines about a sponsor that are about the sport, which follow its kind of business and town on the sponsors
     * page, as in "a Leeds brewery, keen to be seen at the cricket".
     *
     * @param fan     about a sponsor keen on the sport. Motorsport: "keen to be seen at the races"
     * @param founder about a sponsor whose founder took part in the sport, with {@code %d} for the year. Motorsport:
     *                "its founder raced in %d"
     */
    public record SponsorLines(String fan, String founder) {
        public SponsorLines {
            Objects.requireNonNull(fan, "fan");
            Objects.requireNonNull(founder, "founder");
            if (!founder.contains("%d")) {
                throw new IllegalArgumentException("founder names a year, as %d: " + founder);
            }
        }
    }

    /**
     * A sport whose ground staff change nothing on the day.
     */
    public Glossary(String coaching, String tired, SponsorLines sponsorLines, String facilities) {
        this(coaching, tired, PLAIN_GROUND_STAFF, sponsorLines, facilities);
    }

    public Glossary {
        Objects.requireNonNull(coaching, "coaching");
        Objects.requireNonNull(tired, "tired");
        Objects.requireNonNull(groundStaff, "groundStaff");
        Objects.requireNonNull(sponsorLines, "sponsorLines");
        Objects.requireNonNull(facilities, "facilities");
        if (!coaching.strip().endsWith(".")) {
            throw new IllegalArgumentException("coaching is a sentence, which the page follows with the next: " + coaching);
        }
    }
}
