package org.merrihurst.subtletungsten.api.dto.toclient;

import org.merrihurst.subtletungsten.api.dto.Position;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

import java.util.List;

/**
 * The reply to every message about the innings in progress. It is one of four kinds: a refusal, with only
 * {@code error} set (and {@code matchId}, if the match was found); news that the innings is over, with only
 * {@code inningsComplete}, {@code matchId} and {@code balls} set; news that the match has been played on elsewhere, with
 * only {@code movedOn} and {@code matchId} set; or where the innings has got to, with everything
 * else.
 *
 * @param error                why the request was refused, or {@code null}
 * @param inningsComplete      whether the innings is over, in which case the page moves on to the end of the innings
 * @param movedOn              whether the innings the page is showing was finished elsewhere, e.g. in another tab
 * @param position             how far the match has been played, for the page to send back with its next request
 * @param overs                the overs finished, not counting one stopped part way through
 * @param requiredRunRate      while a side is chasing, the runs it needs per remaining over, e.g. {@code "7.10"}, or
 *                             {@code null} otherwise
 * @param thisOver             the balls of the over just bowled, or bowled so far, e.g. {@code [".", "4", "1", "W"]}
 * @param balls                the same balls in detail, for the page to replay one at a time. It's the whole over from
 *                             its first delivery, so the page can tell which of them it has already shown. When the
 *                             innings is over, it's the last over if the request being answered ended the innings by
 *                             bowling, and otherwise empty, as after a declaration
 * @param striker              who faces the next ball, or {@code null} if a new batter is needed
 * @param strikerHand          e.g. "Left-handed"
 * @param strikerAggression    how the striker has been told to play, or {@code null} if a new batter is needed
 * @param nonStrikerHand       e.g. "Left-handed"
 * @param needsBatter          whether a wicket, or a batter retiring hurt, has stopped the over until the next batter
 *                             is sent in. The striker, or after some run outs the non-striker, is then empty
 * @param batterChoices        who could go in next, in batting order; empty unless {@code needsBatter}
 * @param wicket               the batter just out and how, e.g. {@code "AN Cook b Rabada 23"} or
 *                             {@code "AN Cook retired hurt 23"}, or {@code null} if no batter is needed
 * @param nextBowler           who will bowl the next over at the user's side, or who is bowling the over in progress;
 *                             {@code null} when the user's side is bowling and chooses for itself
 * @param nextBowlerType       e.g. "Right-arm fast-medium"
 * @param nextBowlerAbility    their general bowling ability, or {@code null} if there's no {@code nextBowler}
 * @param defaultBowler        when the user's side is bowling, who bowled the last over from this end, to offer first;
 *                             otherwise {@code null}
 * @param canDeclare           whether the batting side may declare now
 * @param declareWarning       what declaring now would cost the batting side, if it's behind, or {@code null}
 * @param day                  the day on which the next over will be bowled, or 0 if the match isn't split into days
 * @param nextBreak            the next break and how many overs away it is, e.g. {@code "Lunch in 12 overs"}, or an
 *                             empty string if the match isn't split into days
 * @param intervalTitle        the break the over just bowled has brought about, e.g. {@code "Lunch on day 1"} or
 *                             {@code "Rain stopped play"}, or {@code null} if play goes straight on
 * @param resumeLabel          what to call restarting play after the break, or {@code null} if there isn't one
 * @param breakDetail          what the weather cost during that break, e.g. {@code "12 overs lost to rain."}, or
 *                             {@code null} if it cost nothing
 * @param insight              the partnership, recent overs, charts and conditions
 * @param controls             what helps the user choose a bowler, or play several overs in a row
 * @param saveWarning          what to tell the user if the match isn't being saved, otherwise {@code null}
 * @param reviews              the reviews left, any decision waiting for the user, and the latest verdict
 * @param pitch                what can be seen on the pitch
 * @param fieldControls        what the user can set the field to, or {@code null} while their side is batting
 * @param field                where the fielders stand for the next ball
 * @param setting              where the match's moments are played and what the sides wear, which the scripts
 *                             on its balls leave out because it's the same for all of them
 * @param replacement          the user's batter just concussed and who could replace them, or {@code null} unless
 *                             play is waiting for the user to choose. The batter's end is empty too, so
 *                             {@code needsBatter} is set, but the replacement is chosen first
 */
public record MatchState(long matchId, String error, boolean inningsComplete,
                         int runs, int wickets, int overs, Scorecard scorecard, String summary,
                         String requiredRunRate, List<String> thisOver, List<Ball> balls,
                         String striker, String strikerHand, int strikerScore, BattingAggression strikerAggression,
                         String nonStriker, String nonStrikerHand, int nonStrikerScore, BattingAggression nonStrikerAggression,
                         boolean needsBatter, List<Candidate> batterChoices, String wicket,
                         String nextBowler, String nextBowlerType, Integer nextBowlerAbility,
                         String defaultBowler,
                         boolean canDeclare, String declareWarning,
                         int day, String nextBreak, String intervalTitle, String resumeLabel,
                         String breakDetail,
                         MatchInsight insight, PlayControls controls,
                         boolean movedOn, Position position, String saveWarning, ReviewState reviews,
                         PitchMap pitch, FieldControls fieldControls, FieldView field,
                         MomentScript.MomentSetting setting, Replacement replacement) {

    /**
     * @param concussed who has to be replaced
     * @param choices   the reserves who could come on, in the order the selectors would turn to them
     */
    public record Replacement(String concussed, List<Candidate> choices) {
    }

    /**
     * One delivery, and how things stood straight after it.
     *
     * @param over       which over of the innings it was bowled in, counting from 1
     * @param ball       which of the over's six balls it was, counting from 1. A wide or no-ball has the same number as
     *                   the ball that is bowled again in its place
     * @param bowler     who bowled it
     * @param batter     who faced it
     * @param symbol     as in {@code thisOver}, e.g. {@code "4"}, {@code "1wd"} or {@code "W"}
     * @param wicket     whether a batter was out
     * @param dismissed  who was out, which after a run out may be the non-striker, or {@code null} if nobody was
     * @param dismissal  how they were out, e.g. {@code "c Smith b Jones"}, or {@code null} if nobody was
     * @param fielder    the fielder involved in the dismissal, or {@code null} if there wasn't one
     * @param runs       the innings total after the ball
     * @param wickets    the wickets down after the ball
     * @param overs      the overs bowled after the ball, e.g. {@code "13.4"}
     * @param striker    who was on strike after the ball, before any change of ends for the end of the over, or
     *                   {@code null} if that end was waiting for a new batter
     * @param nonStriker who was at the other end, or {@code null} likewise
     * @param shot       where the ball went, for the page to draw, or {@code null} if it went nowhere, e.g. left alone
     *                   or bowled
     * @param commentary what was said about it, or {@code null} until it has been commentated on
     * @param landing    where it pitched, or {@code null} if that wasn't modelled
     * @param field      the field it was bowled to, or {@code null} if that isn't known
     * @param moment     what makes it worth more than a line of commentary, or {@code null} if nothing does
     * @param records    the records of a career that it broke, each in a sentence, e.g. {@code "J Smith goes past
     *                   Kent's highest T20 score"}, or {@code null} if it broke none
     */
    public record Ball(int over, int ball, String bowler, String batter, String symbol, boolean wicket,
                       String dismissed, String dismissal, String fielder, int runs, int wickets, String overs,
                       AtCrease striker, AtCrease nonStriker, Shot shot, CommentaryLine commentary,
                       Landing landing, FieldView field, Moment moment, List<String> records) {

        public Ball {
            records = records == null || records.isEmpty() ? null : List.copyOf(records);
        }

        /**
         * A delivery that broke no record.
         */
        public Ball(int over, int ball, String bowler, String batter, String symbol, boolean wicket,
                    String dismissed, String dismissal, String fielder, int runs, int wickets, String overs,
                    AtCrease striker, AtCrease nonStriker, Shot shot, CommentaryLine commentary,
                    Landing landing, FieldView field, Moment moment) {
            this(over, ball, bowler, batter, symbol, wicket, dismissed, dismissal, fielder, runs, wickets, overs,
                    striker, nonStriker, shot, commentary, landing, field, moment, null);
        }

        /**
         * A delivery that isn't a moment.
         */
        public Ball(int over, int ball, String bowler, String batter, String symbol, boolean wicket,
                    String dismissed, String dismissal, String fielder, int runs, int wickets, String overs,
                    AtCrease striker, AtCrease nonStriker, Shot shot, CommentaryLine commentary,
                    Landing landing, FieldView field) {
            this(over, ball, bowler, batter, symbol, wicket, dismissed, dismissal, fielder, runs, wickets, overs,
                    striker, nonStriker, shot, commentary, landing, field, null);
        }

        /**
         * A delivery that hasn't been commentated on.
         */
        public Ball(int over, int ball, String bowler, String batter, String symbol, boolean wicket,
                    String dismissed, String dismissal, String fielder, int runs, int wickets, String overs,
                    AtCrease striker, AtCrease nonStriker, Shot shot) {
            this(over, ball, bowler, batter, symbol, wicket, dismissed, dismissal, fielder, runs, wickets, overs,
                    striker, nonStriker, shot, null, null, null);
        }

        public Ball withCommentary(CommentaryLine line) {
            return new Ball(over, ball, bowler, batter, symbol, wicket, dismissed, dismissal, fielder, runs, wickets,
                    overs, striker, nonStriker, shot, line, landing, field, moment, records);
        }

        public Ball withLanding(Landing landing) {
            return new Ball(over, ball, bowler, batter, symbol, wicket, dismissed, dismissal, fielder, runs, wickets,
                    overs, striker, nonStriker, shot, commentary, landing, field, moment, records);
        }

        public Ball withField(FieldView field) {
            return new Ball(over, ball, bowler, batter, symbol, wicket, dismissed, dismissal, fielder, runs, wickets,
                    overs, striker, nonStriker, shot, commentary, landing, field, moment, records);
        }

        public Ball withMoment(Moment moment) {
            return new Ball(over, ball, bowler, batter, symbol, wicket, dismissed, dismissal, fielder, runs, wickets,
                    overs, striker, nonStriker, shot, commentary, landing, field, moment, records);
        }

        public Ball withRecords(List<String> records) {
            return new Ball(over, ball, bowler, batter, symbol, wicket, dismissed, dismissal, fielder, runs, wickets,
                    overs, striker, nonStriker, shot, commentary, landing, field, moment, records);
        }
    }

    /**
     * What makes a ball worth stopping for.
     *
     * @param kind   {@code "RESULT"}, {@code "MILESTONE"}, {@code "REVIEW"}, {@code "WICKET"}, {@code "SIX"},
     *               {@code "FOUR"}, {@code "DROPPED"} or {@code "SWING"}. A ball that is several of them has the first
     * @param weight from 0 to 100, how much it matters
     * @param script    how to play it in 3D, or {@code null} if it has none and keeps the flourish: because it can't
     *                  be scripted, or because the page wouldn't play it
     * @param scoreline how the batting side stood before the ball and after it, which the picture shows while it plays,
     *                  as a scoreboard would be out of sight. {@code null} for a moment told without one
     * @param chance    how the ball moved the chances of the result, e.g. {@code "Surrey's win chance 32% to 61%"},
     *                  or {@code null} if it wasn't worked out
     */
    public record Moment(String kind, int weight, MomentScript script, Scoreline scoreline, String chance) {

        /**
         * A moment with no script.
         */
        public Moment(String kind, int weight) {
            this(kind, weight, null, null, null);
        }

        /**
         * A moment told without its scoreline.
         */
        public Moment(String kind, int weight, MomentScript script) {
            this(kind, weight, script, null, null);
        }

        public Moment withScript(MomentScript script) {
            return new Moment(kind, weight, script, scoreline, chance);
        }

        public Moment withChance(String chance) {
            return new Moment(kind, weight, script, scoreline, chance);
        }

        public Moment withScoreline(Scoreline scoreline) {
            return new Moment(kind, weight, script, scoreline, chance);
        }
    }

    /**
     * The batting side's score in a line, as it stood either side of a moment, worded by the server so the page has no
     * sums of its own, e.g. {@code "Kent 145/3 (17.2 ov), need 32 from 16 balls"}.
     *
     * @param before as it stood when the ball was bowled, which gives nothing away while the picture plays
     * @param after  once the ball was done with, for when the picture has shown what came of it
     */
    public record Scoreline(String before, String after) {
    }

    /**
     * Where a ball pitched, measured as in {@link PitchMap}.
     *
     * @param end         the end it was bowled towards
     * @param fromStumpsM how far from that end's stumps, which is negative for a full toss
     * @param lineCm      how far across, positive towards the bowler's right
     * @param bounce      how it bounced
     * @param length      the length it pitched on, in words, which depends on the bowler's pace, for the pitch map to
     *                    say what its picture shows
     * @param variation   what kind of ball it was, e.g. {@code "googly"}, or {@code null} for the bowler's stock ball
     */
    public record Landing(End end, double fromStumpsM, double lineCm, Bounce bounce, String length,
                          String variation) {
    }

    /**
     * Where the ball went on the ground: where the engine placed it, or for a ball saved before it did, one made up to
     * suit what happened.
     *
     * @param bearing the direction it went from the striker, in degrees clockwise from straight past the bowler, as
     *                seen from behind the striker
     * @param reach   how far it went, as a percentage of the way to the boundary in that direction; over 100 has
     *                cleared the rope
     * @param aerial  whether it went through the air
     * @param region  the part of the field it went to, e.g. {@code "cover"}, which allows for the striker's hand
     * @param position the name of the field {@code Position} whose fielder it went to, e.g. {@code "SECOND_SLIP"}, or
     *                {@code null} if it went to none of them
     * @param played  the unorthodox shot it was played with, e.g. {@code "reverse sweep"}, or {@code null} for any other
     */
    public record Shot(int bearing, int reach, boolean aerial, String region, String position, String played) {

        /**
         * An orthodox shot.
         */
        public Shot(int bearing, int reach, boolean aerial, String region, String position) {
            this(bearing, reach, aerial, region, position, null);
        }

        /**
         * A shot that went to nobody in the field.
         */
        public Shot(int bearing, int reach, boolean aerial, String region) {
            this(bearing, reach, aerial, region, null);
        }
    }

    /**
     * Where the nine fielders other than the bowler and keeper stand, as seen by the batter facing.
     *
     * @param preset  the name of the {@code FieldPreset} it is, or was adjusted from, or {@code null} if none
     * @param label   what to call it, e.g. {@code "Attacking"} or {@code "Custom (from Attacking)"}
     * @param reading what the batter facing makes of it, e.g. {@code "JE Root is working the singles against the
     *                spread field"}, or {@code null} if nothing, or if it's the field a ball was bowled to
     * @param wind    the wind over it, or {@code null} in a calm
     */
    public record FieldView(String preset, String label, List<Fielder> fielders, String reading, WindArrow wind) {

        public FieldView withWind(WindArrow wind) {
            return new FieldView(preset, label, fielders, reading, wind);
        }
    }

    /**
     * The wind for an over, for an arrow on the picture of the ground.
     *
     * @param bearing the way it blows, as a {@link Shot}'s bearing is
     * @param mph     how strong it is, in whole miles an hour
     */
    public record WindArrow(int bearing, int mph) {
    }

    /**
     * One fielder, placed as a {@link Shot} is.
     *
     * @param position the name of the field {@code Position}
     * @param label    the position as people call it, e.g. {@code "second slip"}
     * @param name     who is there, or {@code null} if nobody is
     */
    public record Fielder(String position, String label, String name, int bearing, int reach) {
    }

    /**
     * A batter at one end after a delivery.
     *
     * @param name       the batter's name
     * @param hand       e.g. "Left-handed"
     * @param score      the runs they had scored
     * @param ballsFaced the balls they had faced
     * @param aggression how they've been told to play
     */
    public record AtCrease(String name, String hand, int score, int ballsFaced, BattingAggression aggression) {
    }

    /**
     * A batter who could go in next.
     *
     * @param hand e.g. "Left-handed"
     */
    public record Candidate(String name, String hand) {
    }

    /**
     * @return a refusal that isn't about any match the session has, e.g. because it has none
     */
    public static MatchState error(String error) {
        return builder().error(error).build();
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * Collects a {@link MatchState} a field at a time. Anything not set is left empty: {@code null}, 0, {@code false},
     * an empty list, or for {@code nextBreak} an empty string.
     */
    public static final class Builder {
        private long matchId;
        private String error;
        private boolean inningsComplete;
        private int runs;
        private int wickets;
        private int overs;
        private Scorecard scorecard;
        private String summary;
        private String requiredRunRate;
        private List<String> thisOver = List.of();
        private List<Ball> balls = List.of();
        private String striker;
        private String strikerHand;
        private int strikerScore;
        private BattingAggression strikerAggression;
        private String nonStriker;
        private String nonStrikerHand;
        private int nonStrikerScore;
        private BattingAggression nonStrikerAggression;
        private boolean needsBatter;
        private List<Candidate> batterChoices = List.of();
        private String wicket;
        private String nextBowler;
        private String nextBowlerType;
        private Integer nextBowlerAbility;
        private String defaultBowler;
        private boolean canDeclare;
        private String declareWarning;
        private int day;
        private String nextBreak = "";
        private String intervalTitle;
        private String resumeLabel;
        private String breakDetail;
        private MatchInsight insight;
        private PlayControls controls;
        private boolean movedOn;
        private Position position;
        private String saveWarning;
        private ReviewState reviews;
        private PitchMap pitch;
        private FieldControls fieldControls;
        private FieldView field;
        private MomentScript.MomentSetting setting;
        private Replacement replacement;

        private Builder() {
        }

        public Builder matchId(long matchId) {
            this.matchId = matchId;
            return this;
        }

        public Builder error(String error) {
            this.error = error;
            return this;
        }

        public Builder inningsComplete(boolean inningsComplete) {
            this.inningsComplete = inningsComplete;
            return this;
        }

        public Builder runs(int runs) {
            this.runs = runs;
            return this;
        }

        public Builder wickets(int wickets) {
            this.wickets = wickets;
            return this;
        }

        public Builder overs(int overs) {
            this.overs = overs;
            return this;
        }

        public Builder scorecard(Scorecard scorecard) {
            this.scorecard = scorecard;
            return this;
        }

        public Builder summary(String summary) {
            this.summary = summary;
            return this;
        }

        public Builder requiredRunRate(String requiredRunRate) {
            this.requiredRunRate = requiredRunRate;
            return this;
        }

        public Builder thisOver(List<String> thisOver) {
            this.thisOver = thisOver;
            return this;
        }

        public Builder balls(List<Ball> balls) {
            this.balls = balls;
            return this;
        }

        public Builder striker(String striker) {
            this.striker = striker;
            return this;
        }

        public Builder strikerHand(String strikerHand) {
            this.strikerHand = strikerHand;
            return this;
        }

        public Builder strikerScore(int strikerScore) {
            this.strikerScore = strikerScore;
            return this;
        }

        public Builder strikerAggression(BattingAggression strikerAggression) {
            this.strikerAggression = strikerAggression;
            return this;
        }

        public Builder nonStriker(String nonStriker) {
            this.nonStriker = nonStriker;
            return this;
        }

        public Builder nonStrikerHand(String nonStrikerHand) {
            this.nonStrikerHand = nonStrikerHand;
            return this;
        }

        public Builder nonStrikerScore(int nonStrikerScore) {
            this.nonStrikerScore = nonStrikerScore;
            return this;
        }

        public Builder nonStrikerAggression(BattingAggression nonStrikerAggression) {
            this.nonStrikerAggression = nonStrikerAggression;
            return this;
        }

        public Builder needsBatter(boolean needsBatter) {
            this.needsBatter = needsBatter;
            return this;
        }

        public Builder batterChoices(List<Candidate> batterChoices) {
            this.batterChoices = batterChoices;
            return this;
        }

        public Builder wicket(String wicket) {
            this.wicket = wicket;
            return this;
        }

        public Builder nextBowler(String nextBowler) {
            this.nextBowler = nextBowler;
            return this;
        }

        public Builder nextBowlerAbility(Integer nextBowlerAbility) {
            this.nextBowlerAbility = nextBowlerAbility;
            return this;
        }

        public Builder nextBowlerType(String nextBowlerType) {
            this.nextBowlerType = nextBowlerType;
            return this;
        }

        public Builder defaultBowler(String defaultBowler) {
            this.defaultBowler = defaultBowler;
            return this;
        }

        public Builder canDeclare(boolean canDeclare) {
            this.canDeclare = canDeclare;
            return this;
        }

        public Builder declareWarning(String declareWarning) {
            this.declareWarning = declareWarning;
            return this;
        }

        public Builder day(int day) {
            this.day = day;
            return this;
        }

        public Builder nextBreak(String nextBreak) {
            this.nextBreak = nextBreak;
            return this;
        }

        public Builder intervalTitle(String intervalTitle) {
            this.intervalTitle = intervalTitle;
            return this;
        }

        public Builder breakDetail(String breakDetail) {
            this.breakDetail = breakDetail;
            return this;
        }

        public Builder resumeLabel(String resumeLabel) {
            this.resumeLabel = resumeLabel;
            return this;
        }

        public Builder insight(MatchInsight insight) {
            this.insight = insight;
            return this;
        }

        public Builder controls(PlayControls controls) {
            this.controls = controls;
            return this;
        }

        public Builder movedOn(boolean movedOn) {
            this.movedOn = movedOn;
            return this;
        }

        public Builder position(Position position) {
            this.position = position;
            return this;
        }

        public Builder saveWarning(String saveWarning) {
            this.saveWarning = saveWarning;
            return this;
        }

        public Builder reviews(ReviewState reviews) {
            this.reviews = reviews;
            return this;
        }

        public Builder fieldControls(FieldControls fieldControls) {
            this.fieldControls = fieldControls;
            return this;
        }

        public Builder pitch(PitchMap pitch) {
            this.pitch = pitch;
            return this;
        }

        public Builder field(FieldView field) {
            this.field = field;
            return this;
        }

        public Builder setting(MomentScript.MomentSetting setting) {
            this.setting = setting;
            return this;
        }

        public Builder replacement(Replacement replacement) {
            this.replacement = replacement;
            return this;
        }

        public MatchState build() {
            return new MatchState(matchId, error, inningsComplete, runs, wickets, overs, scorecard, summary,
                    requiredRunRate, thisOver, balls, striker, strikerHand, strikerScore, strikerAggression,
                    nonStriker, nonStrikerHand, nonStrikerScore, nonStrikerAggression,
                    needsBatter, batterChoices, wicket, nextBowler, nextBowlerType, nextBowlerAbility, defaultBowler,
                    canDeclare, declareWarning, day, nextBreak, intervalTitle, resumeLabel, breakDetail,
                    insight, controls, movedOn, position, saveWarning, reviews, pitch, fieldControls, field,
                    setting, replacement);
        }
    }
}
