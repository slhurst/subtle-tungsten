//! A whole fixture between two computer sides: `league.cricket.FixtureSetup`, `FixtureSide`, `Influences` and
//! `FixtureSimulator`'s `Game`, with `engine.Form` and the parts of `Injuries` a match draws.
//!
//! Summing a match up in a result, and settling a cup tie nobody won, are still the Java's, as neither takes any time.

use crate::java_random::{JavaRandom, L32X64MixRandom, SplittableRandom};
use crate::model::Sky;

use super::bowling::{Delivering, Variations};
use super::captain::{Declaring, Difficulty, RulebookCaptain};
use super::climate::{Groundkeeping, RainForecast, TimeOfYear, WeatherForecast, WindForecast};
use super::fielding::{Fielding, Fumbling, Knocks, RareLaws, Umpiring};
use super::innings::{InningsCalculator, OverSetting};
use super::matches::{Match, MatchFitness};
use super::over::OverCalculator;
use super::scorebook::{Innings, InningsStatus, PlayerSet};
use super::strokes::{Improvising, Strokeplay};
use super::surface::{round, Groundsperson, PitchInPlay, PitchPreparation, PitchWearTracker};
use super::types::*;
use super::workload::{self, BowlerChooser, MatchStage, Tiredness, Workload};

/// `Influences`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Influences {
    pub toss: bool,
    pub weather: bool,
    pub pitch: bool,
    pub follow_on: bool,
}

/// `FixtureSide`, as `FixtureSide.team` makes a team of it, with its reserves.
#[derive(Clone, Debug)]
pub struct FixtureSide {
    pub team: Team,
    pub reserves: Vec<PlayerId>,
    pub captaincy: Difficulty,
}

/// `FixtureSetup`. What the Java keeps by player id is by player here, and 0 for anyone it doesn't list.
#[derive(Clone, Debug)]
pub struct FixtureSetup {
    pub id: i64,
    pub match_type: MatchType,
    pub category: Category,
    pub seed: i64,
    pub influences: Influences,
    /// Everybody, with the form they carry from the matches before.
    pub cast: Cast,
    pub home: FixtureSide,
    pub away: FixtureSide,
    pub pitch_leaning: PitchType,
    pub pitch_request: Option<PitchType>,
    pub groundsperson: Option<Groundsperson>,
    pub groundkeeping: Groundkeeping,
    pub ground: MatchGround,
    pub time: TimeOfYear,
    pub day_night: bool,
    /// `Injuries.enabled`. The risks are in `fitness`.
    pub injuries: bool,
    /// The players' tiredness, risks, nerves, confidence and history.
    pub fitness: MatchFitness,
}

/// `Toss`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Toss {
    pub heads: bool,
    pub home_won: bool,
    pub home_bats: bool,
}

/// A fixture's match as it was played, with the toss, which nothing but its scorecard asks for.
#[derive(Clone, Debug)]
pub struct Played {
    pub game: Match,
    pub toss: Option<Toss>,
}

/// `Form`.
pub struct Form;

impl Form {
    const SPREAD: f64 = 6.0;
    const LIMIT: i64 = 15;

    pub fn draw<R: JavaRandom>(random: &mut R) -> i32 {
        round(random.next_gaussian() * Self::SPREAD).clamp(-Self::LIMIT, Self::LIMIT) as i32
    }

    /// `drawOnto`: the match's form, on top of what the side's players carry.
    pub fn draw_onto<R: JavaRandom>(cast: &mut Cast, team: &Team, random: &mut R) {
        let limit = Self::LIMIT as i32;
        for &player in &team.players {
            let player = &mut cast.players[player.0 as usize];
            player.form = (player.form + Self::draw(random)).clamp(-limit, limit);
        }
        // Those a short side is without are drawn for too, so that what's drawn next doesn't depend on its size
        for _ in team.players.len()..Team::FULL {
            Self::draw(random);
        }
    }
}

/// `Injuries.injuredBowling`, of a bowler whose risk is known. It always draws once.
fn injured_bowling<R: JavaRandom>(over_risk: f64, tiredness: Tiredness, random: &mut R) -> bool {
    const SAFE_TIREDNESS: f64 = 1.5;
    const PER_TIREDNESS: f64 = 0.5;
    let tired = 1.0 + (tiredness.total() - SAFE_TIREDNESS).max(0.0) * PER_TIREDNESS;
    random.next_double() < over_risk * tired
}

/// `Injuries.canSpareABowler`.
fn can_spare_a_bowler(bowling: &Team, unfit: &PlayerSet) -> bool {
    const FEWEST_FIT_BOWLERS: usize = 6;
    let fit = bowling.players.iter().filter(|&&p| Some(p) != bowling.keeper && !unfit.contains(p)).count();
    fit > FEWEST_FIT_BOWLERS
}

/// `FixtureSimulator.Game`: a fixture's generators and its players' state, which carry on into a cup tie's reserve day.
pub struct Game {
    setup: FixtureSetup,
    calculator: InningsCalculator,
    surface: PitchSurface,
    /// The pitch without what can't be seen of it, which the captains go by.
    visible: PitchSurface,
    toss_random: SplittableRandom,
    weather_random: SplittableRandom,
    injury_random: SplittableRandom,
    captain: RulebookCaptain,
    /// Chooses when someone is unfit, which the captain doesn't allow for.
    bowler_chooser: BowlerChooser,
    /// Follows how tired the bowlers are for their injuries, once an over is bowled.
    tiredness: workload::Following,
    unfit: PlayerSet,
    /// How many times the fixture has been started: a cup tie washed out is played again.
    attempt: i32,
}

impl Game {
    pub fn new(mut setup: FixtureSetup) -> Game {
        let mut random = SplittableRandom::new(setup.seed);
        // The side that bats first without a toss has its form drawn second, as in the simulator
        Form::draw_onto(&mut setup.cast, &setup.away.team, &mut random);
        Form::draw_onto(&mut setup.cast, &setup.home.team, &mut random);
        // The order of these splits is what keeps each draw where it was
        let fielding = Fielding::seeded(random.split());
        let umpiring = Umpiring::seeded(random.split());
        let delivering = Delivering::seeded(random.split());
        let mut pitch_random = random.split();
        let strokeplay = Strokeplay::seeded(random.split());
        let toss_random = random.split();
        let weather_random = random.split();
        let mut ground_random = random.split();
        let injury_random = random.split();
        // The tie-break's, which the Java splits for itself, as it settles the ties
        random.split();
        let knocks = Knocks::seeded(random.split());
        let surface = if setup.influences.pitch {
            PitchPreparation::draw_asked(
                setup.pitch_leaning,
                setup.pitch_request,
                setup.groundsperson,
                setup.groundkeeping,
                setup.time,
                &mut ground_random,
            )
        } else {
            PitchPreparation::draw_anywhere(&mut pitch_random)
        };
        let over = OverCalculator {
            ball_calculator: L32X64MixRandom::new(setup.seed),
            fielding,
            umpiring,
            delivering,
            strokeplay,
            knocks,
            fumbling: Fumbling::for_match(setup.seed),
            variations: Variations::for_match(setup.seed),
            improvising: Improvising::for_match(setup.seed),
            rare_laws: RareLaws::for_match(setup.seed),
        };
        Game {
            calculator: InningsCalculator::new(over),
            visible: surface.visible(),
            surface,
            toss_random,
            weather_random,
            injury_random,
            captain: RulebookCaptain::judging(setup.home.team.id, setup.home.captaincy, setup.away.captaincy),
            bowler_chooser: BowlerChooser::default(),
            tiredness: workload::Following::default(),
            unfit: PlayerSet::EMPTY,
            attempt: 0,
            setup,
        }
    }

    /// Everybody, with the form the match drew.
    pub fn cast(&self) -> &Cast {
        &self.setup.cast
    }

    /// Everyone hurt so far, over every attempt.
    pub fn unfit(&self) -> &PlayerSet {
        &self.unfit
    }

    fn draw_weather(&mut self) -> MatchWeather {
        let setup = &self.setup;
        if !setup.influences.weather {
            // `MatchWeather.NEUTRAL`
            return MatchWeather {
                skies: vec![Sky::Cloudy],
                dew: false,
                stoppages: Vec::new(),
                bad_light: 1.0,
                winds: Vec::new(),
            };
        }
        let (match_type, time) = (&setup.match_type, setup.time);
        let random = &mut self.weather_random;
        let drawn = WeatherForecast::draw(match_type, time, random);
        let delayed = RainForecast::add_to(drawn, match_type, time, random);
        let weather = setup.groundkeeping.weather(RainForecast::add_in_play(delayed, match_type, random));
        // The wind comes from the seed alone, so that it moves nothing drawn from the generators
        let winds = WindForecast::for_attempt(match_type, setup.seed, self.attempt);
        self.attempt += 1;
        weather.with_winds(winds)
    }

    /// Plays the match, to its end. A second time, it's the cup tie played again on its reserve day.
    pub fn play(&mut self) -> Played {
        let weather = self.draw_weather();
        let setup = &self.setup;
        let mut game = Match {
            inningses: Vec::new(),
            home: setup.home.team.clone(),
            away: setup.away.team.clone(),
            match_type: setup.match_type,
            weather,
            pitch: self.surface.clone(),
            ground: setup.ground,
            reserves: [setup.home.reserves.clone(), setup.away.reserves.clone()],
            fitness: setup.fitness.clone(),
            category: setup.category,
            day_night: false,
        }
        .with_day_night(setup.day_night);
        let mut home_bats = true;
        let mut toss = None;
        if setup.influences.toss {
            let heads = self.toss_random.next_boolean();
            // The away side calls heads
            let home_won = !heads;
            let winner = if home_won { &game.home } else { &game.away };
            home_bats = self.captain.bat_first(&setup.cast, &game, winner, setup.id) == home_won;
            toss = Some(Toss { heads, home_won, home_bats });
        }
        let mut wear = PitchWearTracker::new(&self.surface);
        while !game.is_complete() {
            let (innings, mut declaring) = self.next_innings(&game, home_bats);
            game.add_innings(innings);
            self.captain.start_innings();
            self.bowler_chooser.start_innings();
            self.calculator.start_innings();
            self.tiredness.start_innings();
            // It only depends on the inningses before the latest, so it's the same for every over of an innings
            let workload = Workload::of(&self.setup.cast, &game);
            while latest(&game).status != InningsStatus::Complete {
                self.bowl_over(&mut game, &mut wear, &workload, &mut declaring);
            }
        }
        Played { game, toss }
    }

    /// The next innings, and what decides whether its side declares.
    fn next_innings(&self, game: &Match, home_bats: bool) -> (Innings, Declaring) {
        let cast = &self.setup.cast;
        let batting = match game.get_latest_innings() {
            None if home_bats => &game.home,
            None => &game.away,
            Some(latest) if self.setup.influences.follow_on && self.enforces_follow_on(game) => &latest.batting_team,
            Some(latest) => &latest.bowling_team,
        };
        // As the sides now stand, with anyone concussed earlier in the match replaced
        let bowling = game.as_it_stands(game.opponent_of(batting), cast).into_owned();
        let batting = game.as_it_stands(batting, cast).into_owned();
        let declaring = self.captain.declare(game, &batting);
        let forfeits = self.captain.forfeits(cast, game, &batting);
        let runs_to_win = game.is_final_innings_next().then(|| {
            if game.match_type.is_multi_day() {
                game.runs_for(&bowling) - game.runs_for(&batting) + 1
            } else {
                game.target()
            }
        });
        let substitutes = game.reserves_left(&bowling, cast);
        let mut innings = Innings::new(bowling, batting, game.match_type)
            .with_substitutes(substitutes)
            .offer_rollers()
            .coming_after(game);
        for hurt in game.injured().iter() {
            if innings.bowling_team.contains(hurt) {
                innings.injure(hurt);
            }
        }
        innings.set_runs_to_win(runs_to_win);
        innings.set_max_overs(game.max_overs_for_next_innings());
        if forfeits {
            innings.forfeit();
        }
        (innings, declaring)
    }

    fn enforces_follow_on(&self, game: &Match) -> bool {
        game.is_follow_on_available() && self.captain.follow_on(&self.setup.cast, game)
    }

    fn bowl_over(
        &mut self,
        game: &mut Match,
        wear: &mut PitchWearTracker,
        workload: &Workload,
        declaring: &mut Declaring,
    ) {
        let cast = &self.setup.cast;
        self.captain.roll_if_due(cast, game);
        let footmarks = wear.footmarks(&game.inningses, cast);
        let patches = wear.learnt_patches(&game.inningses, cast);
        let progress = game.progress();
        // Written out rather than asked of `MatchStage::of`, so that it doesn't borrow the innings being played
        let stage = MatchStage {
            progress,
            first_session: game.is_first_session_of_day(),
            workload,
            match_type: game.match_type,
            weather: game.weather_now(),
            pitch: &self.visible,
            footmarks: &footmarks,
            patches: &patches,
            in_match: true,
            boundary: &self.setup.ground.boundary,
            category: game.category,
            history: &self.setup.fitness.history,
        };
        let days = game.pitch_days();
        let rolled = game.rolled();
        let pitch = PitchInPlay::new(&self.surface, footmarks.clone(), progress, days, patches.clone(), rolled);
        let lead = game.lead_of(&latest(game).batting_team);
        let reserves = game.reserves_left(&latest(game).batting_team, cast);
        let day_night = game.day_night;
        let innings = latest_mut(game);
        let bowler = if innings.bowling_team.players.iter().any(|&p| self.unfit.contains(p)) {
            // The rule's own call, which knows nothing of a day-night match's evenings, unless it's one
            let ball_age = day_night.then(|| self.captain.take_new_ball(cast, innings).age);
            let batters: Vec<PlayerId> = innings.batters_at_the_crease().collect();
            let unfit: Vec<PlayerId> = self.unfit.iter().collect();
            let most = innings.get_max_overs_per_bowler();
            let side = &innings.bowling_team;
            self.bowler_chooser.choose(cast, side, &innings.overs, most, &stage, &batters, &unfit, ball_age)
        } else {
            self.captain.choose_bowler(cast, innings, &stage)
        }
        .expect("somebody can bowl the over");
        self.captain.instruct_batters(cast, innings, lead);
        let before = innings.overs.len();
        let setting = OverSetting {
            cast,
            pitch: &pitch,
            stage: &stage,
            ground: &self.setup.ground,
            fitness: &self.setup.fitness,
            reserves: &reserves,
        };
        self.calculator.calculate_next_over(innings, bowler, &mut self.captain, &setting);
        // Otherwise the match would never end
        assert!(innings.overs.len() > before, "fixture {} has stopped going on", self.setup.id);
        // The Java's innings asks as the over is added to it, and nothing comes between the two
        if latest(game).can_declare() && declaring.declares(cast, game, &latest(game).overs) {
            latest_mut(game).declare();
        }
        if self.setup.influences.weather && game.match_type.is_multi_day() {
            // Takes away any time the weather has cost since the over, as the app does
            let left = game.overs_available_to_latest_innings();
            latest_mut(game).cut_short(left);
        }
        game.apply_rain();
        let innings = latest_mut(game);
        if self.setup.injuries && !self.unfit.contains(bowler) {
            // Counting the over just bowled, which is the effort that may have hurt them
            self.tiredness.catch_up(cast, workload, &innings.bowling_team.players, &innings.overs);
            let over_risk = self.setup.fitness.over_risk[bowler.0 as usize];
            if injured_bowling(over_risk, self.tiredness.tiredness(bowler), &mut self.injury_random)
                && can_spare_a_bowler(&innings.bowling_team, &self.unfit)
            {
                self.unfit.insert(bowler);
                innings.injure(bowler);
            }
        }
        // A batter hurt too badly to come back bowls no more in the match either
        self.unfit.add_all(&innings.get_hurt());
    }
}

fn latest(game: &Match) -> &Innings {
    game.inningses.last().expect("an innings is being played")
}

fn latest_mut(game: &mut Match) -> &mut Innings {
    game.inningses.last_mut().expect("an innings is being played")
}
