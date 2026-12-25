package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Brand;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Floodlights;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Kit;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Light;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.MomentGround;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.MomentSetting;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Sky;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.ground.Boundary;

import java.util.List;
import java.util.Objects;

/**
 * What a match is beyond its cricket: where it's played, who is watching, what the sides wear and what rides on it. A
 * league fixture's comes from the career; any other match has {@link #PLAIN}. It's worked out afresh for each request
 * and never saved, and it holds nothing that can change, so it can be read without any lock.
 *
 * @param ground     the ground as it is all match: its rope, stands, floodlights and crowd. Its sky and light are
 *                   left out, because they change as the match goes on (see {@link #setting})
 * @param player     the colours of the user's side, or {@code null} if it has none, as outside a career
 * @param opposition the other side's, likewise
 * @param dayNight   whether it's a limited-overs match in the evening under the ground's floodlights. A day-night
 *                   multi-day match needn't be said to be one here, as the match says it is, and what time it is
 * @param stakes     what rides on it, which lifts the weight of its moments
 * @param records    the game's records that can be broken in it, which only a career has, and whose breaking is a
 *                   moment
 * @param reaches    every reach of records that can be broken in it, the widest first, which the page is told of
 *                   in words as each is broken ({@link RecordBreaks}): the game's, the competition's and each club's
 */
public record Occasion(MomentGround ground, Colours player, Colours opposition, boolean dayNight, Stakes stakes,
                       RecordBars records, List<RecordReach> reaches) {

    /**
     * An occasion whose records are only the game's, and aren't told of in words.
     */
    public Occasion(MomentGround ground, Colours player, Colours opposition, boolean dayNight, Stakes stakes,
                    RecordBars records) {
        this(ground, player, opposition, dayNight, stakes, records, List.of());
    }

    /**
     * An occasion with no records to break.
     */
    public Occasion(MomentGround ground, Colours player, Colours opposition, boolean dayNight, Stakes stakes) {
        this(ground, player, opposition, dayNight, stakes, RecordBars.NONE);
    }

    /** A match outside a career: a ground with nothing said about it but its rope, and nothing riding on it. */
    public static final Occasion PLAIN = new Occasion(new MomentGround(MomentBall.DEFAULT_BOUNDARY_M), null, null,
            false, Stakes.NONE);

    /** What cricketers wear in a multi-day match, whoever they play for. */
    static final String WHITES = "#f3efe2";

    /** The colour of a day-night match's ball. */
    static final String PINK = "#ff4f93";

    /** How far apart two colours' red, green and blue must be, in all, before two shirts can be told apart. */
    private static final int CLASH = 120;

    /**
     * A club's colours, each a CSS hex colour such as {@code #1b4d8f}.
     *
     * @param colour  its main colour
     * @param trim    its second colour
     * @param sponsor whose name is on its shirts, or {@code null} for none
     */
    public record Colours(String colour, String trim, Brand sponsor) {
        public Colours {
            Objects.requireNonNull(colour, "colour");
            Objects.requireNonNull(trim, "trim");
        }

        /**
         * A club's colours with no sponsor on its shirts.
         */
        public Colours(String colour, String trim) {
            this(colour, trim, null);
        }
    }

    public Occasion {
        Objects.requireNonNull(ground, "ground");
        Objects.requireNonNull(stakes, "stakes");
        Objects.requireNonNull(records, "records");
        reaches = reaches == null ? List.of() : List.copyOf(reaches);
    }

    /**
     * A match with nobody to say more about it, such as one outside a career, or a career's fixture once its week has
     * been played: only its rope is known, which the match keeps.
     *
     * @return {@link #PLAIN}, but with the match's own rope
     */
    public static Occasion plain(Match match) {
        Boundary boundary = match.ground().boundary();
        int rope = (int) Math.round(boundary.meanM());
        return rope == PLAIN.ground().boundaryM() && boundary.circular() ? PLAIN
                : new Occasion(new MomentGround(rope).shaped(MomentGround.shapeOf(boundary)), null, null, false,
                Stakes.NONE);
    }

    /**
     * @return the occasion of a super over that settles this match. It counts towards no records
     */
    public Occasion ofSuperOver() {
        return new Occasion(ground, player, opposition, dayNight, stakes);
    }

    /**
     * @return how far the rope is from the middle of the pitch, in metres, which is never less than a script can be
     * made for
     */
    public int boundaryM() {
        return Math.max(MomentBall.MIN_BOUNDARY_M, ground.boundaryM());
    }

    /**
     * @return where the rope is all round, as the ground says, or {@link #boundaryM} away all round if it doesn't
     */
    public Boundary boundary() {
        // As MomentBall checks it: no part of the rope may be nearer than a script can be made for
        return ground.boundary() != null && ground.boundary().stream().allMatch(r -> r >= MomentBall.MIN_BOUNDARY_M)
                ? new Boundary(ground.boundary()) : Boundary.round(boundaryM());
    }

    /**
     * What the page is told once for all the moments of a reply. Call it while holding the latest innings' lock, as it
     * reads how far the match has got.
     *
     * @return the ground under the sky and in the light of the next ball, and what the two sides wear
     */
    public MomentSetting setting(Match match) {
        boolean playerBatting = match.getLatestInnings() == null
                || match.getLatestInnings().getBattingTeam().equals(match.playerTeam());
        Kit mine = kit(player, opposition, match.type(), false);
        // The side that isn't the user's changes when the two would look alike. In a career that's not always the
        // visitors, but which of them it is doesn't matter so long as it's always the same one
        Kit theirs = kit(opposition, player, match.type(), true);
        MomentGround now = new MomentGround(boundaryM(), ground.stands(), floodlights(match), ground.crowd(),
                sky(match), light(match), ground.boards(), ground.boundary());
        return new MomentSetting(now, playerBatting ? mine : theirs, playerBatting ? theirs : mine,
                match.dayNight() ? PINK : null);
    }

    private Floodlights floodlights(Match match) {
        if (!match.dayNight()) {
            return ground.floodlights();
        }
        // A ground with none of its own has some brought in
        return match.weatherNow().light().underLights() ? Floodlights.ON : Floodlights.OFF;
    }

    private Light light(Match match) {
        if (match.dayNight()) {
            return switch (match.weatherNow().light()) {
                case TWILIGHT -> Light.EVENING;
                case FLOODLIT -> Light.NIGHT;
                case AFTERNOON, ORDINARY -> Light.DAY;
            };
        }
        if (!dayNight) {
            return Light.DAY;
        }
        // The side batting second bats in the dark, as it's the one that bowls with a wet ball (Match.weatherNow)
        return match.isSuperOver() || match.inningses().size() > 1 ? Light.NIGHT : Light.EVENING;
    }

    private static Sky sky(Match match) {
        MatchType type = match.type();
        int day = match.day();
        // A limited-overs match is only held up before it starts, so any rain it has is about all day
        int from = type.isMultiDay() ? (day - 1) * type.getOversPerDay() : 0;
        int to = type.isMultiDay() ? from + type.getOversPerDay() : Integer.MAX_VALUE;
        boolean rain = match.weather().stoppages().stream().anyMatch(stoppage ->
                stoppage.cause() == Stoppage.Cause.RAIN && stoppage.from() >= from && stoppage.from() < to);
        if (rain) {
            return Sky.RAIN;
        }
        Weather.Sky sky = match.weatherNow().sky();
        return switch (sky) {
            case CLEAR -> Sky.CLEAR;
            case CLOUDY -> Sky.CLOUDY;
            case OVERCAST -> Sky.OVERCAST;
        };
    }

    /**
     * @param changes whether this is the side that changes its shirt when the two clubs' colours are too alike
     * @return what a side in those colours wears, or {@code null} if it has none
     */
    private static Kit kit(Colours own, Colours other, MatchType type, boolean changes) {
        if (own == null) {
            return null;
        }
        if (type.isMultiDay()) {
            return new Kit(WHITES, WHITES, own.colour(), own.sponsor());
        }
        boolean clash = changes && other != null && apart(own.colour(), other.colour()) < CLASH;
        return clash ? new Kit(own.trim(), own.trim(), own.colour(), own.sponsor())
                : new Kit(own.colour(), own.colour(), own.trim(), own.sponsor());
    }

    /**
     * @return how different two colours are, as the sum of the differences of their red, green and blue, or the most
     * that can be if either isn't a hex colour
     */
    static int apart(String a, String b) {
        try {
            int one = Integer.parseInt(a.substring(1), 16);
            int two = Integer.parseInt(b.substring(1), 16);
            return Math.abs((one >> 16 & 0xff) - (two >> 16 & 0xff)) + Math.abs((one >> 8 & 0xff) - (two >> 8 & 0xff))
                    + Math.abs((one & 0xff) - (two & 0xff));
        } catch (NumberFormatException | IndexOutOfBoundsException e) {
            return 3 * 0xff;
        }
    }
}
