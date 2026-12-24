package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.Career;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.finance.AttendanceModel;
import org.merrihurst.career.finance.BuildingProject;
import org.merrihurst.career.finance.BuildingWork;
import org.merrihurst.career.finance.SlotType;
import org.merrihurst.career.finance.SponsorProfile;
import org.merrihurst.career.finance.Stadium;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.Club;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.Ground;
import org.merrihurst.career.model.Stand;
import org.merrihurst.career.store.CareerStore;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.career.world.ClubDirectory;
import org.merrihurst.career.world.ClubIds;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Brand;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Crowd;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Floodlights;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.MomentGround;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.StandState;
import org.merrihurst.subtletungsten.engine.moment.Occasion;
import org.merrihurst.subtletungsten.engine.moment.RecordBars;
import org.merrihurst.subtletungsten.engine.moment.RecordReach;
import org.merrihurst.subtletungsten.engine.moment.Stakes;
import org.merrihurst.subtletungsten.engine.moment.Stands;
import org.merrihurst.subtletungsten.league.cricket.records.Bests;
import org.merrihurst.subtletungsten.league.cricket.records.RecordBook;
import org.merrihurst.subtletungsten.match.Occasions;
import org.merrihurst.subtletungsten.match.StandaloneGrounds;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.ground.CricketGround;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Dresses a match that is one of the user's fixtures as the league has it ({@code docs/3d-moments.md}): the home
 * club's ground with its stands as they are this week, the crowd the fixture draws in the two clubs' colours, and what
 * rides on the result. Nothing of it is saved: it's worked out from the career each time it's asked for.
 * <p>
 * That's once for every request about the match, which is cheap enough not to keep: the career's lock is held only to
 * read the career, and the rest is a look through this week's fixtures, some arithmetic for the crowd and the stands,
 * and, in a club's last few fixtures only, its division's table.
 */
@Component
public class CareerOccasions implements Occasions {

    private static final Logger logger = LoggerFactory.getLogger(CareerOccasions.class);

    /** How much of a crowd is the visitors' when the clubs aren't rivals, and how much more for each point of rivalry. */
    private static final double AWAY_SHARE = 0.1;
    private static final double AWAY_SHARE_PER_RIVALRY = 0.03;

    /** The slots whose sponsors a club puts on its boards, the one that pays for the boards first. */
    private static final List<SlotType> ON_BOARDS = List.of(CricketSponsors.BOUNDARY_BOARDS, SlotType.SHIRT,
            SlotType.GROUND_NAME, CricketSponsors.T20_SHIRT, SlotType.KIT);

    private final CareerRepository careers;
    private final ClubDirectory clubs;
    private final StandaloneGrounds standalone;

    public CareerOccasions(CareerRepository careers, ClubDirectory clubs) {
        this.careers = careers;
        this.clubs = clubs;
        this.standalone = new StandaloneGrounds(clubs);
    }

    /**
     * Takes the career's lock to read the career, and lets it go before anything is worked out, so it holds no lock
     * when it returns.
     */
    @Override
    public Occasion of(UUID clientId, Match match) {
        if (match.isSuperOver()) {
            return dressed(clientId, match).ofSuperOver();
        }
        return dressed(clientId, match);
    }

    private Occasion dressed(UUID clientId, Match match) {
        Optional<Career> career;
        try {
            career = careers.get(clientId);
        } catch (CareerStore.CareerStoreException e) {
            // The match can be played without its ground, and whatever next needs the career will say it can't be read
            logger.warn("Couldn't read the career of {} to dress match {}", clientId, match.id(), e);
            return outsideCareer(match);
        }
        // Once the fixture's week has been played the career no longer knows the match, but the match keeps its ground
        return career.flatMap(c -> of(c, match).or(() -> played(c, match))).orElseGet(() -> outsideCareer(match));
    }

    /**
     * @return a match the career doesn't know: at one of the clubs' grounds, if it was played at one as a match of its
     * own, otherwise with nothing known but its rope
     */
    private Occasion outsideCareer(Match match) {
        return standalone.occasion(match).orElseGet(() -> Occasion.plain(match));
    }

    /**
     * @return the occasion of the match if it's one of the career's fixtures being played, or a super over of one's,
     * otherwise empty
     */
    public Optional<Occasion> of(Career career, Match match) {
        long matchId = match.isSuperOver() ? match.superOver().matchId() : match.id();
        return career.own().stream()
                .filter(own -> !own.isSimulated() && own.matchId() == matchId)
                .findFirst()
                .flatMap(own -> career.competition().fixtures().stream()
                        .filter(fixture -> fixture.id() == own.fixtureId()).findFirst())
                .map(fixture -> of(career, fixture, match));
    }

    /**
     * A match looked back on once its fixture's week has been played, such as for its highlights. The career no longer
     * says which fixture the match was, so it's found from what the match keeps: whose ground it was at and who
     * played. It's dressed as the fixture was, but with nothing riding on it, as what did can no longer be told, so
     * its moments weigh what they do at a plain ground.
     * <p>
     * It's a best guess, as the match doesn't keep its fixture's id: of two fixtures between the same clubs at the
     * same ground, such as a cup tie and a league fixture, the later is taken, and a match of its own between them at
     * that ground would be taken for the fixture. Either way only the dress could be wrong, and it would be that of
     * the same clubs at the same ground.
     *
     * @return the occasion of a match that was one of this season's fixtures at a club's own ground, if the fixture has
     * its result and that ground is still as the match kept it; otherwise empty, as for a match at a neutral ground or
     * of an earlier season
     */
    public Optional<Occasion> played(Career career, Match match) {
        if (match.ground().homeTeamId().isEmpty()) {
            return Optional.empty();
        }
        long home = match.ground().homeTeamId().getAsLong();
        Clubs names = new Clubs(clubs, career);
        Set<Long> finished = career.competition().results().stream().map(FixtureResult::fixtureId)
                .collect(Collectors.toSet());
        return career.competition().fixtures().stream()
                .filter(fixture -> Sides.home(fixture) == home && !fixture.neutralVenue()
                        && finished.contains(fixture.id()) && between(career, names, fixture, match)
                        // The rope the scripts are made for is the match's, so the ground must still have it
                        && Venues.venue(names, fixture).equals(match.ground()))
                .max(Comparator.comparingInt(Fixture::week))
                .map(fixture -> of(career, names, fixture, match, Stakes.NONE));
    }

    /**
     * @return whether the match's sides are the fixture's clubs. A match has only names, and the user's side's needn't
     * be its club's, so one side may be the user's club under another name
     */
    private static boolean between(Career career, Clubs names, Fixture fixture, Match match) {
        Set<String> sides = Set.of(names.club(Sides.home(fixture)).name(), names.club(Sides.away(fixture)).name());
        boolean player = sides.contains(match.playerTeam().name());
        boolean opposition = sides.contains(match.opposingTeam().name());
        boolean users = career.userClub().isPresent() && fixture.involves(career.userClub().getAsInt());
        boolean bothNamed = player && opposition;
        boolean oneNamedAndTheOtherTheUsers = (player || opposition) && users;
        boolean twoSides = !match.playerTeam().name().equals(match.opposingTeam().name());
        return twoSides && (bothNamed || oneNamedAndTheOtherTheUsers);
    }

    private Occasion of(Career career, Fixture fixture, Match match) {
        return of(career, new Clubs(clubs, career), fixture, match, FixtureStakes.of(career, fixture));
    }

    private Occasion of(Career career, Clubs names, Fixture fixture, Match match, Stakes stakes) {
        boolean neutral = fixture.neutralVenue();
        int home = Sides.home(fixture);
        int away = Sides.away(fixture);
        Ground ground = names.ground(neutral ? 0 : home);
        boolean professional = !fixture.isCup() && fixture.division().professional();
        boolean dayNight = ground.floodlights() && CricketCalendar.matchDays(fixture, professional).evening();

        // The first day's crowd, as it's expected: the gate is drawn with a little chance once the fixture is over
        int capacity = MatchDayTakings.capacity(names, fixture);
        double wanting = AttendanceModel.expectedDemand(
                MatchDayTakings.matchDay(career, names, fixture, match.weather(), 0, false));
        double fill = capacity == 0 ? 0 : Math.min(1, wanting / capacity);

        Club homeClub = names.club(home);
        Club awayClub = names.club(away);
        int rivalry = names.rivalry(home, away);
        double homeShare = neutral ? 0.5 : 1 - AWAY_SHARE - AWAY_SHARE_PER_RIVALRY * rivalry;
        MomentGround dressed = dressed(career, neutral ? 0 : home, ground, fill, dayNight,
                new Crowd(homeClub.colour(), awayClub.colour(), homeShare));

        // The match has only names. If neither club's is the user's side's, the career's own club says which it is
        String player = match.playerTeam().name();
        boolean usersClubAtHome = career.userClub().isPresent() && career.userClub().getAsInt() == home;
        boolean playerAtHome = player.equals(homeClub.name()) || (!player.equals(awayClub.name()) && usersClubAtHome);
        boolean t20 = CricketFormats.T20.equals(fixture.format());
        Occasion.Colours homeColours = new Occasion.Colours(homeClub.colour(), homeClub.trim(),
                shirtSponsor(career, home, t20));
        Occasion.Colours awayColours = new Occasion.Colours(awayClub.colour(), awayClub.trim(),
                shirtSponsor(career, away, t20));
        RecordBars game = career.extension(RecordBook.EXTENSION).bars(ClubIds.categoryOf(home), fixture.format());
        return new Occasion(dressed, playerAtHome ? homeColours : awayColours,
                playerAtHome ? awayColours : homeColours, dayNight, stakes, game,
                reaches(career, names, fixture, game, playerAtHome));
    }

    /**
     * @return the records the fixture can break, the widest first: the game's, its competition's and each club's
     */
    static List<RecordReach> reaches(Career career, Clubs names, Fixture fixture, RecordBars game,
                                     boolean playerAtHome) {
        int home = Sides.home(fixture);
        int away = Sides.away(fixture);
        Category category = ClubIds.categoryOf(home);
        String words = (category == Category.WOMEN ? "women's " : "")
                + CricketFormats.pick(fixture.format(), "four-day", "one-day", "T20");
        Bests bests = career.extension(Bests.EXTENSION);
        String competition = fixture.division() == null ? Bests.CUP : fixture.division().name();
        String competitionName = fixture.division() == null
                ? "the " + career.sport().structure().cupName(category) : fixture.division().inSentence();
        return List.of(new RecordReach("the game's", words, RecordReach.Side.EITHER, true, game),
                new RecordReach(competitionName + "'s", words, RecordReach.Side.EITHER, false,
                        bests.bars(Bests.Reach.COMPETITION, 0, competition, category, fixture.format())),
                new RecordReach(names.club(home).name() + "'s", words,
                        playerAtHome ? RecordReach.Side.PLAYER : RecordReach.Side.OPPOSITION, false,
                        bests.bars(Bests.Reach.CLUB, home, "", category, fixture.format())),
                new RecordReach(names.club(away).name() + "'s", words,
                        playerAtHome ? RecordReach.Side.OPPOSITION : RecordReach.Side.PLAYER, false,
                        bests.bars(Bests.Reach.CLUB, away, "", category, fixture.format())));
    }

    /**
     * @param owner the club whose ground it is, or 0 for the cup's headquarters
     * @param fill  how much of each open stand is filled, from 0 to 1
     * @param lit   whether its floodlights are on, if it has any
     * @return the ground as the stage draws it this week, without a sky or a time of day
     */
    public static MomentGround dressed(Career career, int owner, Ground ground, double fill, boolean lit, Crowd crowd) {
        CricketGround playing = CricketGround.of(ground);
        return new MomentGround(playing.boundaryMetres(),
                Stands.around(playing.boundaryMetres(), stands(career, owner, ground, fill)),
                !ground.floodlights() ? Floodlights.NONE : lit ? Floodlights.ON : Floodlights.OFF, crowd, null, null,
                boards(career, owner), MomentGround.shapeOf(playing.boundary()));
    }

    /**
     * @param owner the club whose ground it is, or 0 for the cup's headquarters, which has no sponsors
     * @return the sponsors round its rope this season
     */
    static List<Brand> boards(Career career, int owner) {
        return ON_BOARDS.stream().map(type -> career.money().sponsor(owner, type, career.season()))
                .flatMap(Optional::stream).distinct().map(CareerOccasions::brand).toList();
    }

    /**
     * @param t20 whether it's a T20, which a club plays in a shirt of its own when it has sold that shirt's front
     * @return whose name is on a club's shirts this season, or {@code null} if nobody's is
     */
    public static Brand shirtSponsor(Career career, int clubId, boolean t20) {
        Optional<String> shirt = career.money().sponsor(clubId, SlotType.SHIRT, career.season());
        Optional<String> sponsor = t20
                ? career.money().sponsor(clubId, CricketSponsors.T20_SHIRT, career.season()).or(() -> shirt) : shirt;
        return sponsor.map(CareerOccasions::brand).orElse(null);
    }

    private static Brand brand(String sponsor) {
        SponsorProfile.Badge badge = SponsorProfile.of(sponsor).badge();
        return new Brand(sponsor, badge.colour(), badge.trim());
    }

    /**
     * @return the ground's stands, a stand being extended closed, followed by any new ones going up
     */
    private static List<Stands.Sized> stands(Career career, int owner, Ground ground, double fill) {
        Stadium stadium = career.money().stadiums().get(owner);
        List<BuildingProject> works = stadium == null ? List.of()
                : stadium.works().stream().map(BuildingWork::project).toList();
        List<Stands.Sized> stands = new ArrayList<>();
        for (Stand stand : ground.stands()) {
            boolean closed = works.stream().anyMatch(work -> work.kind() == BuildingProject.Kind.EXTEND_STAND
                    && work.stand().equals(stand.name()));
            stands.add(new Stands.Sized(stand.name(), stand.capacity(),
                    closed ? StandState.CLOSED : StandState.OPEN, fill));
        }
        works.stream().filter(work -> work.kind() == BuildingProject.Kind.NEW_STAND)
                .forEach(work -> stands.add(new Stands.Sized(work.stand(), work.amount(), StandState.BUILDING, 0)));
        return stands;
    }
}
