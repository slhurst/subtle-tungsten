// The development page for key moments (docs/3d-moments.md): it plays a made-up script of each kind on the stage, so
// that the drawing can be looked at without playing a match until one of each turns up. The scripts are in the shape
// the server sends (the plan's contract), and everything that decides where anything goes is here, not in the stage.
//
// ?moment=six&hand=left&bowler=spin&arm=left&category=women chooses what is played. Adding w=3.5 shows the one
// frame that many seconds into watching it, and t=2600 the frame at that time in the script, as a picture, which is how
// a headless browser's screenshot gets something to show. camera=SIDE_ON films it all with one camera, and
// from=1,2,3&at=0,1,9&fov=20 with one put anywhere. stroke=PULL has the striker play that stroke at the ball, and
// reach=1.6 has the slip catch taken that far from where the catcher stands, which is a dive. played=1 plays the
// moment through and then shows its last frame and how it ended, salute=1 has the striker raise the bat after a six,
// and script=/some.json plays a script fetched from there instead of a made-up one.
//
// The kinds in DIRECTED aren't written out here: run outs, stumpings, drops, milestones and results take the batters'
// running, a throw and a celebration, which the server's director works out. The page asks it for its script of a
// made-up ball (/dev/moments/script/runOut), so what is shown is what a match would send. A season's moments (the
// title, the cup and promotion) are the director's too (/dev/moments/season/cup), at a ground it makes up for them,
// since where the side celebrates depends on where the stands are; seed=7 asks for another of the same kind.

const STUMPS_Z = 10.06;
const CREASE_Z = STUMPS_Z - 1.22;
// Where the rope is, which is the chosen ground's when one is chosen
let ROPE = 64;
const GRAVITY = 9.8;

const MOMENTS = {
    bowled: "Bowled", lbw: "LBW", caughtSlip: "Caught at slip", caughtDeep: "Caught in the deep",
    caughtBehind: "Caught behind", four: "Four", six: "Six", reviewOut: "Review: out",
    reviewOverturned: "Review: out after all", reviewLeg: "Review: pitched outside leg",
    reviewOff: "Review: struck outside off", reviewMissing: "Review: missing", reviewCall: "Review: umpire\u2019s call",
    reviewCatch: "Review: catch behind"
};

// The reviews: what the umpire gave, what the review came to, and for an LBW what ball-tracking makes of the ball
// the script bowls, which has to be true of where that ball pitches, strikes the pad and would have gone
const REVIEWS = {
    reviewOut: { given: true, out: true, judged: ["OUTSIDE_OFF", "IN_LINE", "HITTING"] },
    reviewOverturned: { given: false, out: true, judged: ["IN_LINE", "IN_LINE", "HITTING"] },
    reviewLeg: { given: true, out: false, judged: ["OUTSIDE_LEG", "IN_LINE", "HITTING"] },
    reviewOff: { given: true, out: false, judged: ["OUTSIDE_OFF", "OUTSIDE_OFF", "HITTING"] },
    reviewMissing: { given: true, out: false, judged: ["IN_LINE", "IN_LINE", "MISSING"] },
    reviewCall: { given: false, out: false, call: true, judged: ["IN_LINE", "IN_LINE", "UMPIRES_CALL"] },
    reviewCatch: { given: false, out: true }
};

const DIRECTED = {
    stumped: "Stumped", missedStumping: "Missed stumping", runOut: "Run out", runOutDirect: "Run out, direct hit",
    runOutSecond: "Run out going for two", dropped: "Dropped", droppedSlip: "Dropped at slip",
    hitWicket: "Hit wicket", fifty: "Fifty", hundred: "Hundred with a four", fiveFor: "Five wickets",
    winningRuns: "Winning runs", finalWicket: "Final wicket", ramp: "Ramp for four",
    reverseSweep: "Reverse sweep for four", switchHit: "Switch hit for six", seasonLeague: "Season: the title",
    seasonCup: "Season: the cup", seasonPromotion: "Season: promotion"
};
// The director's scripts of a season's moments, by what the server calls each. They come with a ground of their own,
// which the chosen ground doesn't replace
const SEASON = { seasonLeague: "league", seasonCup: "cup", seasonPromotion: "promotion" };
const TITLES = Object.assign({}, MOMENTS, DIRECTED);

// Made-up grounds, as the server would send them for a league fixture (MomentScript.MomentGround), and the kits of
// the sides playing there. A stand's rows and length give its capacity, at two seats to the metre
const GROUNDS = {
    tiny: {
        boundaryM: 58, floodlights: "NONE", sky: "CLEAR", light: "DAY",
        crowd: { home: "#2e7d4f", away: "#c9a227", homeShare: .85 },
        stands: [{ name: "The Bank", fromDeg: -9, toDeg: 9, rows: 6, state: "OPEN", fill: .7 }],
        batting: { shirt: "#f3efe2", trousers: "#f3efe2", cap: "#2e7d4f" },
        fielding: { shirt: "#f3efe2", trousers: "#f3efe2", cap: "#c9a227" }
    },
    big: {
        boundaryM: 74, floodlights: "OFF", sky: "CLEAR", light: "DAY",
        crowd: { home: "#1b4d8f", away: "#b3202a", homeShare: .8 },
        stands: [
            { name: "Pavilion Stand", fromDeg: -38, toDeg: 38, rows: 36, state: "OPEN", fill: 1 },
            { name: "East Stand", fromDeg: 44, toDeg: 112, rows: 32, state: "OPEN", fill: 1 },
            { name: "Nursery End", fromDeg: 118, toDeg: 186, rows: 34, state: "OPEN", fill: 1 },
            { name: "Grand Stand", fromDeg: 192, toDeg: 262, rows: 36, state: "OPEN", fill: 1 },
            { name: "West Terrace", fromDeg: 268, toDeg: 316, rows: 24, state: "OPEN", fill: 1 }
        ],
        boards: [
            { name: "Quillgate Brewery", colour: "#1d1d1b", trim: "#e5b13a" },
            { name: "Heronfold Insurance", colour: "#0b3d91", trim: "#ffffff" },
            { name: "Wrenmere Motors", colour: "#c8102e", trim: "#ffffff" }
        ],
        batting: { shirt: "#1b4d8f", trousers: "#1b4d8f", cap: "#f2c200",
            sponsor: { name: "Heronfold Insurance", colour: "#0b3d91", trim: "#ffffff" } },
        fielding: { shirt: "#b3202a", trousers: "#b3202a", cap: "#f4f4f4",
            sponsor: { name: "Amberholt Cider", colour: "#f2c400", trim: "#1d1d1b" } }
    },
    night: {
        boundaryM: 68, floodlights: "ON", sky: "CLEAR", light: "NIGHT",
        crowd: { home: "#d4581a", away: "#5b2a86", homeShare: .7 },
        stands: [
            { name: "Members Stand", fromDeg: -30, toDeg: 30, rows: 28, state: "OPEN", fill: .95 },
            { name: "River End", fromDeg: 60, toDeg: 115, rows: 22, state: "OPEN", fill: .95 },
            { name: "Town End", fromDeg: 150, toDeg: 210, rows: 26, state: "OPEN", fill: .95 },
            { name: "Popular Side", fromDeg: 245, toDeg: 300, rows: 18, state: "OPEN", fill: .95 }
        ],
        boards: [{ name: "Plovershaw Energy", colour: "#00857c", trim: "#ffffff" }],
        batting: { shirt: "#d4581a", trousers: "#d4581a", cap: "#1a1a1a",
            sponsor: { name: "Plovershaw Energy", colour: "#00857c", trim: "#ffffff" } },
        fielding: { shirt: "#5b2a86", trousers: "#5b2a86", cap: "#f2c200" }
    },
    building: {
        boundaryM: 66, floodlights: "NONE", sky: "CLOUDY", light: "DAY",
        crowd: { home: "#7b1e3a", away: "#1f6f6b", homeShare: .85 },
        stands: [
            { name: "Members Stand", fromDeg: -25, toDeg: 25, rows: 16, state: "OPEN", fill: .6 },
            { name: "Church End", fromDeg: 150, toDeg: 195, rows: 22, state: "CLOSED", fill: 0 },
            { name: "New Stand", fromDeg: 205, toDeg: 255, rows: 20, state: "BUILDING", fill: 0 },
            { name: "Poplar Terrace", fromDeg: 285, toDeg: 320, rows: 9, state: "OPEN", fill: .6 }
        ],
        batting: { shirt: "#f3efe2", trousers: "#f3efe2", cap: "#7b1e3a" },
        fielding: { shirt: "#f3efe2", trousers: "#f3efe2", cap: "#1f6f6b" }
    },
    overcast: {
        boundaryM: 70, floodlights: "OFF", sky: "OVERCAST", light: "DAY",
        crowd: { home: "#1b4d8f", away: "#7b1e3a", homeShare: .9 },
        stands: [
            { name: "Long Room Stand", fromDeg: -22, toDeg: 22, rows: 17, state: "OPEN", fill: .3 },
            { name: "Market End", fromDeg: 160, toDeg: 200, rows: 15, state: "OPEN", fill: .3 },
            { name: "Poplar Terrace", fromDeg: 250, toDeg: 290, rows: 14, state: "OPEN", fill: .3 }
        ],
        batting: { shirt: "#f3efe2", trousers: "#f3efe2", cap: "#7b1e3a",
            sponsor: { name: "Larchbank Dairies", colour: "#7a1f2b", trim: "#f3e5c0" } },
        fielding: { shirt: "#f3efe2", trousers: "#f3efe2", cap: "#1b4d8f" }
    }
};

function lerp(a, b, t) {
    return a + (b - a) * t;
}

// A track being written: places are added a leg at a time, each sampled closely enough to be a curve
function path() {
    const keyframes = [];
    return {
        keyframes: keyframes,
        at: function (t, place) {
            const last = keyframes[keyframes.length - 1];
            if (!last || last.t < t) {
                keyframes.push({ t: t, x: round(place[0]), y: round(place[1]), z: round(place[2]) });
            }
        },
        // where gives the place at a share of the way through the leg
        leg: function (from, to, where) {
            for (let t = from; t < to; t += 20) {
                this.at(t, where((t - from) / (to - from)));
            }
            this.at(to, where(1));
        }
    };
}

function round(x) {
    return Math.round(x * 1000) / 1000;
}

function still(place) {
    return [{ t: 0, x: round(place[0]), y: 0, z: round(place[1]) }];
}

// Builds the script of a kind of moment, to a right- or left-handed striker, from a right- or left-arm bowler of
// pace or spin
function scriptOf(kind, options) {
    const off = options.leftHanded ? -1 : 1;
    const arm = options.leftArm ? -1 : 1;
    const spin = options.pace === "SPIN";
    const released = spin ? 1700 : 2200;
    const flight = spin ? 900 : 520;
    const striker = [-.22 * off, CREASE_Z + .05];

    // A place by its bearing from the striker, as a field position has it: degrees from straight past the bowler,
    // positive to the off side
    const bearing = function (degrees, metres) {
        const radians = degrees * Math.PI / 180;
        return [striker[0] + metres * Math.sin(radians) * off, striker[1] - metres * Math.cos(radians)];
    };
    const keeper = spin ? [.25 * off, STUMPS_Z + 1.1] : [.6 * off, STUMPS_Z + 9];
    const field = {
        FIRST_SLIP: bearing(163, spin ? 3.3 : 10.6), SECOND_SLIP: bearing(156, spin ? 3.9 : 10.9),
        GULLY: bearing(125, spin ? 8 : 11), POINT: bearing(90, 26), COVER: bearing(60, 28), MID_OFF: bearing(20, 30),
        MID_ON: bearing(-20, 30), MIDWICKET: bearing(-55, 27), LONG_LEG: bearing(-145, 58)
    };
    if (kind === "caughtDeep") {
        delete field.LONG_LEG;
        field.DEEP_MIDWICKET = bearing(-55, 60);
    } else if (kind === "six") {
        delete field.LONG_LEG;
        field.LONG_ON = bearing(-20, 60);
    }

    // What each kind of ball does: where it lands, how far it swings in the air towards the off side, and where it
    // is when it gets to the batter
    const balls = {
        bowled: { land: [.4, spin ? 6.3 : 4.4], swing: spin ? 0 : -.3, meet: [.1143, .5, STUMPS_Z], pop: .12 },
        lbw: { land: [.3, spin ? 6.6 : 5.6], swing: spin ? 0 : -.25, meet: [.02, .3, CREASE_Z - .45], pop: .1 },
        caughtSlip: { land: [.42, spin ? 5.8 : 3.8], swing: .2, meet: [.52, .85, CREASE_Z - .6], pop: .2 },
        caughtBehind: { land: [.36, spin ? 6 : 4.4], swing: .15, meet: [.4, .9, CREASE_Z - .5], pop: .2 },
        caughtDeep: { land: [.02, 6.8], swing: 0, meet: [.02, .7, CREASE_Z - .8], pop: .1 },
        four: { land: [.55, 5.6], swing: .1, meet: [.6, .6, CREASE_Z - .3], pop: .1 },
        six: { land: [.05, 6.6], swing: .1, meet: [.05, .75, CREASE_Z - .7], pop: .1 },
        // The reviewed balls go straight on from where they pitch, so that where they were going can be seen
        reviewOut: { land: [.25, 5.6], swing: spin ? 0 : -.2, meet: [.05, .3, STUMPS_Z - .95], pop: 0 },
        reviewOverturned: { land: [.02, 5.6], swing: 0, meet: [0, .3, STUMPS_Z - .95], pop: 0 },
        reviewLeg: { land: [-.2, 5.6], swing: 0, meet: [-.05, .3, STUMPS_Z - .95], pop: 0 },
        reviewOff: { land: [.6, 5.6], swing: 0, meet: [.2, .3, STUMPS_Z - .95], pop: 0 },
        reviewMissing: { land: [.03, 3.6], swing: 0, meet: [.02, .8, STUMPS_Z - .95], pop: 0 },
        reviewCall: { land: [.05, 5.6], swing: 0, meet: [.03, .58, STUMPS_Z - .95], pop: 0 },
        reviewCatch: { land: [.36, spin ? 6 : 4.4], swing: .15, meet: [.4, .9, CREASE_Z - .5], pop: .2 }
    };
    const bowled = balls[kind];
    const hand = [.47 * arm, 2.08, -9.05];
    const land = [bowled.land[0] * off, 0, bowled.land[1]];
    const meet = [bowled.meet[0] * off, bowled.meet[1], bowled.meet[2]];
    const swing = bowled.swing * off;
    const pitched = Math.round(released + flight * (land[2] - hand[2]) / (meet[2] - hand[2]));
    const met = released + flight;
    const loop = spin ? 1.25 : .45;
    const ball = path();
    // Swing is late: the ball sets off for a spot short of where the swing takes it
    ball.leg(released, pitched, function (s) {
        return [lerp(hand[0], land[0] - swing, s) + swing * s * s, hand[1] * (1 - s) * (1 + loop * s),
            lerp(hand[2], land[2], s)];
    });
    const offThePitch = function (u) {
        return [lerp(land[0], meet[0], u), meet[1] * u + bowled.pop * u * (1 - u), lerp(land[2], meet[2], u)];
    };
    // The picture opens with the bowler a few strides from the crease, as the server's scripts do
    const opens = released - 800;
    const cues = [{ t: released, kind: "RELEASE" }, { t: pitched, kind: "PITCH" }];
    const tracks = [];
    const shots = [];
    const cue = function (t, cueKind, actor, detail) {
        cues.push({ t: t, kind: cueKind, actor: actor || null, detail: detail || null });
    };
    let end;
    let tracking = null;
    const review = REVIEWS[kind];

    // What a review adds once the ball has done what it did: the appeal, what the umpire gives, the side that
    // lost out asking for the review, the ball looked at again, and the verdict
    const reviewed = function (event, replay) {
        const back = event + 2700;
        cue(event + 150, "APPEAL");
        if (review.given) {
            cue(event + 1100, "FINGER", "umpire");
        }
        cue(event + 1800, "REVIEW", review.given ? "striker" : "bowler");
        cue(back + 350, "VERDICT", "umpire", review.out ? "OUT" : "NOT_OUT");
        cue(back + 800, "CELEBRATE");
        end = back + 2600;
        shots.push({ kind: "BEHIND_ARM", fromMs: opens, toMs: back, rate: 1, replay: false }, replay,
                { kind: "BEHIND_ARM", fromMs: back, toMs: end, rate: 1, replay: false });
    };

    // A ball that flies from one place to another in a time, under gravity, with the height it starts and ends at
    const lofted = function (from, to, seconds) {
        const up = (to[1] - from[1] + GRAVITY / 2 * seconds * seconds) / seconds;
        return function (u) {
            const s = u * seconds;
            return [lerp(from[0], to[0], u), from[1] + up * s - GRAVITY / 2 * s * s, lerp(from[2], to[2], u)];
        };
    };

    if (kind === "bowled") {
        // The bat is played as the ball passes it, a little in front of the crease
        const passed = (CREASE_Z - .5 - land[2]) / (meet[2] - land[2]);
        const played = Math.round(lerp(pitched, met, passed));
        ball.leg(pitched, played, function (u) {
            return offThePitch(u * passed);
        });
        ball.leg(played, met, function (u) {
            return offThePitch(lerp(passed, 1, u));
        });
        // Off the stump, it runs on towards the keeper
        ball.leg(met, met + 1500, function (u) {
            const s = u * 1.5;
            return [meet[0] + .25 * off * s, Math.max(0, meet[1] + .6 * s - GRAVITY / 2 * s * s),
                meet[2] + (spin ? .8 : 5) * (1 - Math.exp(-1.3 * s))];
        });
        cue(played, "BAT", null, "MISS");
        cue(met, "STUMPS");
        cue(met + 250, "CELEBRATE");
        end = met + 1700;
        shots.push({ kind: "BEHIND_ARM", fromMs: opens, toMs: met + 1100, rate: 1, replay: false },
                { kind: "STUMP", fromMs: pitched - 100, toMs: met + 400, rate: .3, replay: true });
    } else if (review && review.judged) {
        ball.leg(pitched, met, offThePitch);
        // It drops off the pad
        ball.leg(met, met + 500, function (u) {
            return [meet[0] + .25 * off * u, meet[1] * (1 - u) * (1 - u), meet[2] - .9 * u];
        });
        cue(met, "BAT", null, "MISS");
        // Had the pad not been there it would have gone on as it was going, and one that misses is followed past
        const projected = [];
        const steps = review.judged[2] === "MISSING" ? 12 : 8;
        for (let i = 0; i <= steps; i++) {
            const on = i <= 8 ? (STUMPS_Z - meet[2]) * i / 8 : STUMPS_Z - meet[2] + .7 * (i - 8) / 4;
            const there = offThePitch(1 + on / (meet[2] - land[2]));
            projected.push({ t: Math.round(met + 240 * on / (STUMPS_Z - meet[2])), x: round(there[0]),
                y: round(there[1]), z: round(there[2]) });
        }
        tracking = {
            pitchedAt: { t: pitched, x: round(land[0]), y: 0, z: round(land[2]) }, impactAt: projected[0],
            projected: projected, pitching: review.judged[0], impact: review.judged[1], wickets: review.judged[2],
            decision: review.given ? "OUT" : "NOT_OUT", verdict: review.out ? "OUT" : "NOT_OUT",
            umpiresCall: !!review.call
        };
        reviewed(met, { kind: "TRACKING", fromMs: Math.max(released, pitched - 350),
            toMs: projected[steps].t + 500, rate: .3, replay: true });
    } else if (kind === "lbw") {
        ball.leg(pitched, met, offThePitch);
        // It drops off the pad
        ball.leg(met, met + 500, function (u) {
            return [meet[0] + .25 * off * u, meet[1] * (1 - u) * (1 - u), meet[2] - .9 * u];
        });
        cue(met, "BAT", null, "MISS");
        cue(met + 300, "APPEAL");
        cue(met + 1700, "FINGER", "umpire");
        cue(met + 2100, "CELEBRATE");
        end = met + 3600;
        shots.push({ kind: "BEHIND_ARM", fromMs: opens, toMs: met + 2900, rate: 1, replay: false },
                { kind: "SIDE_ON", fromMs: pitched - 100, toMs: met + 400, rate: .3, replay: true });
    } else if (kind === "caughtSlip" || kind === "caughtBehind" || kind === "reviewCatch") {
        ball.leg(pitched, met, offThePitch);
        const catcher = kind === "caughtSlip" ? "SECOND_SLIP" : "keeper";
        const stood = catcher === "keeper" ? keeper : field[catcher];
        // Taken a little towards the pitch from where the catcher stands
        const hands = kind === "caughtSlip" ? [stood[0] - (options.reach || .45) * off, spin ? .55 : .9, stood[1] - .15]
                : [stood[0] - .1 * off, spin ? .85 : 1, stood[1] - .35];
        const carry = Math.round(Math.hypot(hands[0] - meet[0], hands[2] - meet[2]) / (spin ? 14 : 24) * 1000);
        ball.leg(met, met + carry, lofted(meet, hands, carry / 1000));
        tracks.push({
            actor: catcher, keyframes: [
                { t: 0, x: round(stood[0]), y: 0, z: round(stood[1]) },
                { t: met, x: round(stood[0]), y: 0, z: round(stood[1]) },
                { t: met + carry, x: round(stood[0] - .12 * off), y: 0, z: round(stood[1]) }]
        });
        cue(met, "BAT", null, "FORWARD");
        cue(met + carry, "CATCH", catcher);
        const replay = { kind: "SIDE_ON", fromMs: pitched - 100, toMs: met + carry + 300, rate: .3, replay: true };
        if (review) {
            // The edge the umpire didn't hear is looked at again from side on
            reviewed(met + carry, replay);
        } else {
            cue(met + carry + 500, "CELEBRATE");
            end = met + carry + 2300;
            shots.push({ kind: "BEHIND_ARM", fromMs: opens, toMs: met + carry + 1200, rate: 1, replay: false },
                    replay);
        }
    } else if (kind === "caughtDeep") {
        ball.leg(pitched, met, offThePitch);
        const stood = field.DEEP_MIDWICKET;
        const under = bearing(-48, 55);
        const hang = 3600;
        ball.leg(met, met + hang, lofted(meet, [under[0], 1.75, under[1] - .3], hang / 1000));
        tracks.push({
            actor: "DEEP_MIDWICKET", keyframes: [
                { t: 0, x: round(stood[0]), y: 0, z: round(stood[1]) },
                { t: met + 700, x: round(stood[0]), y: 0, z: round(stood[1]) },
                { t: met + hang - 500, x: round(under[0]), y: 0, z: round(under[1]) }]
        });
        cue(met, "BAT", null, "LOFT");
        cue(met + hang, "CATCH", "DEEP_MIDWICKET");
        cue(met + hang + 500, "CELEBRATE");
        end = met + hang + 2200;
        shots.push({ kind: "BEHIND_ARM", fromMs: opens, toMs: met + 150, rate: 1, replay: false },
                { kind: "WIDE", fromMs: met + 150, toMs: met + hang + 2100, rate: 1, replay: false },
                { kind: "FOLLOW_BALL", fromMs: met + hang - 500, toMs: met + hang + 250, rate: .3, replay: true });
    } else if (kind === "four") {
        ball.leg(pitched, met, offThePitch);
        const way = bearing(76, 1);
        const along = [way[0] - striker[0], way[1] - striker[1]];
        // How far along its way the ball crosses the rope, which is a circle about the middle
        const dot = meet[0] * along[0] + meet[2] * along[1];
        const toRope = -dot + Math.sqrt(dot * dot - (meet[0] * meet[0] + meet[2] * meet[2] - ROPE * ROPE));
        const time = 3300;
        const rolled = function (u) {
            // It slows across the outfield, bouncing less each time
            const gone = toRope * (1.5 * u - .5 * u * u);
            const s = u * time / 1000;
            return [meet[0] + along[0] * gone, meet[1] * Math.max(0, 1 - s * 4)
                    + .3 * Math.abs(Math.sin(s * 9)) * Math.exp(-s * 2.2), meet[2] + along[1] * gone];
        };
        ball.leg(met, met + time, rolled);
        // Over the rope, it dies against the boards
        ball.leg(met + time, met + time + 900, function (u) {
            const gone = toRope + 4 * (1 - Math.exp(-2 * u));
            return [meet[0] + along[0] * gone, 0, meet[2] + along[1] * gone];
        });
        ["POINT", "COVER"].forEach(function (chaser) {
            const stood = field[chaser];
            // Towards where the ball passes nearest, and on after it
            const far = (stood[0] - meet[0]) * along[0] + (stood[1] - meet[2]) * along[1] + 16;
            tracks.push({
                actor: chaser, keyframes: [
                    { t: 0, x: round(stood[0]), y: 0, z: round(stood[1]) },
                    { t: met + 250, x: round(stood[0]), y: 0, z: round(stood[1]) },
                    { t: met + 3000, x: round(meet[0] + along[0] * far), y: 0, z: round(meet[2] + along[1] * far) },
                    { t: met + 4200, x: round(meet[0] + along[0] * (far + 4)), y: 0,
                        z: round(meet[2] + along[1] * (far + 4)) }]
            });
        });
        cue(met, "BAT", null, "CUT");
        cue(met + time, "ROPE");
        end = met + time + 2600;
        shots.push({ kind: "BEHIND_ARM", fromMs: opens, toMs: met + 150, rate: 1, replay: false },
                { kind: "WIDE", fromMs: met + 150, toMs: end - 100, rate: 1, replay: false });
    } else {
        ball.leg(pitched, met, offThePitch);
        const lands = bearing(-18, ROPE + 22);
        const hang = 4400;
        const flown = lofted(meet, [lands[0], 4.5, lands[1]], hang / 1000);
        // The first time it is beyond the rope
        let crossed = met + hang;
        for (let t = met; t < met + hang; t += 20) {
            const place = flown((t - met) / hang);
            if (Math.hypot(place[0], place[2]) >= ROPE) {
                crossed = t;
                break;
            }
        }
        ball.leg(met, crossed, function (u) {
            return flown(u * (crossed - met) / hang);
        });
        ball.leg(crossed, met + hang, function (u) {
            return flown(lerp((crossed - met) / hang, 1, u));
        });
        const stood = field.LONG_ON;
        const back = bearing(-19, 63);
        tracks.push({
            actor: "LONG_ON", keyframes: [
                { t: 0, x: round(stood[0]), y: 0, z: round(stood[1]) },
                { t: met + 900, x: round(stood[0]), y: 0, z: round(stood[1]) },
                { t: met + 2400, x: round(back[0]), y: 0, z: round(back[1]) }]
        });
        cue(met, "BAT", null, "LOFT");
        cue(crossed, "ROPE");
        if (options.salute) {
            // The server's sixes have nobody celebrate, but a bat held up is the easiest one to look at
            cue(met + hang + 100, "CELEBRATE");
        }
        end = met + hang + 2600;
        shots.push({ kind: "BEHIND_ARM", fromMs: opens, toMs: met + 150, rate: 1, replay: false },
                { kind: "FOLLOW_BALL", fromMs: met + 150, toMs: end - 100, rate: 1, replay: false });
    }

    // The bowler runs in, lets go a stride short of the crease, and slows off to the side of the pitch
    const speed = spin ? 2.8 : 6.4;
    const bowlerX = .75 * arm;
    tracks.push({
        actor: "bowler", keyframes: [
            { t: 0, x: bowlerX, y: 0, z: round(-9.6 - speed * released / 1000) },
            { t: released, x: bowlerX, y: 0, z: -9.6 },
            { t: released + 300, x: round(bowlerX + .1 * arm), y: 0, z: round(-9.6 + speed * .25) },
            { t: released + 800, x: round(bowlerX + .4 * arm), y: 0, z: round(-9.6 + speed * .5) },
            { t: released + 1500, x: round(bowlerX + .6 * arm), y: 0, z: round(-9.6 + speed * .6) }]
    });
    tracks.push({ actor: "ball", keyframes: ball.keyframes });
    tracks.push({ actor: "striker", keyframes: still(striker) });
    tracks.push({ actor: "nonStriker", keyframes: still([-1.3 * arm, -CREASE_Z - .3]) });
    tracks.push({ actor: "umpire", keyframes: still([0, -STUMPS_Z - 1.9]) });
    tracks.push({ actor: "squareLegUmpire", keyframes: still(bearing(-90, 20)) });
    const tracked = tracks.map(function (track) {
        return track.actor;
    });
    if (tracked.indexOf("keeper") < 0) {
        tracks.push({ actor: "keeper", keyframes: still(keeper) });
    }
    Object.keys(field).forEach(function (position) {
        if (tracked.indexOf(position) < 0) {
            tracks.push({ actor: position, keyframes: still(field[position]) });
        }
    });
    cues.forEach(function (made) {
        made.actor = made.actor || null;
        made.detail = made.detail || null;
    });
    cues.sort(function (a, b) {
        return a.t - b.t;
    });
    return {
        seed: Object.keys(MOMENTS).indexOf(kind) * 7919 + 17, durationMs: end, end: "A", ground: { boundaryM: ROPE },
        cast: { strikerLeftHanded: !!options.leftHanded, bowlerLeftArm: !!options.leftArm, bowlerPace: options.pace },
        tracks: tracks, cues: cues, shots: shots, tracking: tracking
    };
}

// Three numbers from a parameter such as 1,2,3, or the ones given when it isn't that
function numbers(text, otherwise) {
    const read = (text || "").split(",").map(parseFloat);
    return read.length === 3 && read.every(isFinite) ? read : otherwise;
}

function number(text, otherwise) {
    const read = parseFloat(text);
    return isFinite(read) ? read : otherwise;
}

function start(stage, fetched) {
    const query = new URLSearchParams(location.search);
    const status = document.getElementById("status");
    const hand = document.getElementById("hand");
    const bowler = document.getElementById("bowler");
    const arm = document.getElementById("arm");
    const category = document.getElementById("category");
    const cameraChoice = document.getElementById("camera");
    hand.value = query.get("hand") === "left" ? "left" : "right";
    bowler.value = query.get("bowler") === "spin" ? "SPIN" : query.get("bowler") === "wrist" ? "WRIST"
            : query.get("bowler") === "medium" ? "MEDIUM" : "FAST";
    arm.value = query.get("arm") === "left" ? "left" : "right";
    category.value = query.get("category") === "women" ? "WOMEN" : "MEN";
    cameraChoice.value = query.get("camera") || "";
    const groundChoice = document.getElementById("ground");
    const endChoice = document.getElementById("end");
    groundChoice.value = GROUNDS.hasOwnProperty(query.get("ground")) ? query.get("ground") : "";
    endChoice.value = query.get("end") === "B" ? "B" : "A";
    // The chosen ground and its kits, as a match's setting has them, or null for the plain ground
    const setting = function () {
        const chosenGround = GROUNDS[groundChoice.value];
        if (!chosenGround) {
            return null;
        }
        const ground = Object.assign({}, chosenGround);
        delete ground.batting;
        delete ground.fielding;
        return { ground: ground, batting: chosenGround.batting, fielding: chosenGround.fielding };
    };
    let chosen = query.has("moment") ? query.get("moment") : "bowled";
    // The director's scripts, by what was asked for, so that each is fetched once
    const directed = {};

    const title = function () {
        return fetched ? "A fetched script" : TITLES[chosen] || chosen;
    };
    const asked = function () {
        if (SEASON[chosen]) {
            return "/dev/moments/season/" + SEASON[chosen] + "?seed=" + number(query.get("seed"), 1987);
        }
        return "/dev/moments/script/" + chosen + "?hand=" + hand.value + "&arm=" + arm.value + "&bowler="
                + bowler.value + "&category=" + category.value
                + (query.has("name") ? "&name=" + encodeURIComponent(query.get("name")) : "");
    };
    // Fetches the director's script of the chosen kind, if it is one of those and hasn't been fetched yet
    const ready = function () {
        if (!fetched && !TITLES.hasOwnProperty(chosen)) {
            // Playing another kind instead would look like a fault in the drawing, when it's the query or an old jar
            return Promise.reject(new Error("there's no kind of moment called " + chosen));
        }
        const from = asked();
        if (fetched || !DIRECTED[chosen] || directed[from]) {
            return Promise.resolve();
        }
        return fetch(from).then(function (response) {
            if (!response.ok) {
                throw new Error("the server has no script of " + chosen);
            }
            return response.json();
        }).then(function (script) {
            directed[from] = script;
        });
    };
    const script = function () {
        const dressed = setting();
        // A made-up script is made for the chosen ground's rope; the director's has its own
        ROPE = dressed ? dressed.ground.boundaryM : 64;
        const made = fetched || (DIRECTED[chosen] ? JSON.parse(JSON.stringify(directed[asked()]))
                : scriptOf(chosen, { leftHanded: hand.value === "left", leftArm: arm.value === "left",
                    pace: bowler.value === "WRIST" ? "SPIN" : bowler.value, reach: number(query.get("reach"), 0), salute: query.has("salute") }));
        if (!fetched && !DIRECTED[chosen] && category.value === "WOMEN") {
            // The director's are made for the category; a written-out one is a men's until it's told otherwise
            made.cast.category = "WOMEN";
            // As MomentScript.MomentCast.WOMENS_BALL_RADIUS_M
            made.cast.ballRadiusM = .035;
        }
        if (query.has("stroke")) {
            // Any stroke can be looked at, whether or not it suits the ball
            made.cues.forEach(function (cue) {
                cue.detail = cue.kind === "BAT" ? query.get("stroke") : cue.detail;
            });
        }
        if (!fetched && !SEASON[chosen]) {
            made.end = endChoice.value;
            // The ground goes in the script itself, unless it's to come as a match's does, beside the script
            if (dressed && !query.has("setting")) {
                // The rope stays where the script has it, as everything in the script is placed by it
                made.ground = DIRECTED[chosen] ? Object.assign({}, dressed.ground, { boundaryM: made.ground.boundaryM })
                        : dressed.ground;
                made.cast.batting = dressed.batting;
                made.cast.fielding = dressed.fielding;
            }
        }
        return made;
    };
    const options = function () {
        // A fetched script is dressed by the chosen ground too, as a match's script is by its setting
        const dressing = fetched || query.has("setting") ? { setting: setting() } : {};
        if (query.get("ball") === "pink") {
            // As a day-night match's setting has it (Occasion.PINK)
            dressing.setting = Object.assign({}, dressing.setting, { ball: "#ff4f93" });
        }
        if (query.has("from")) {
            return Object.assign(dressing, { camera: { from: numbers(query.get("from"), [6, 2, 0]),
                at: numbers(query.get("at"), [0, 1, 9]), fov: number(query.get("fov"), 30) } });
        }
        return cameraChoice.value ? Object.assign(dressing, { camera: cameraChoice.value }) : dressing;
    };
    const play = function () {
        document.querySelectorAll("#moments button").forEach(function (button) {
            button.classList.toggle("active", button.dataset.moment === chosen);
        });
        status.textContent = title();
        let began;
        return ready().then(function () {
            began = performance.now();
            return stage.play(script(), options());
        }).then(function (outcome) {
            if (!outcome.skipped) {
                status.textContent = title() + ": finished after "
                        + ((performance.now() - began) / 1000).toFixed(1) + " seconds";
            }
        }, function (error) {
            status.textContent = "It can't be played, so the match page would keep its flourish: " + error.message;
        });
    };

    Object.keys(TITLES).forEach(function (kind) {
        const button = document.createElement("button");
        button.type = "button";
        button.dataset.moment = kind;
        button.textContent = TITLES[kind];
        button.addEventListener("click", function () {
            chosen = kind;
            play();
        });
        document.getElementById("moments").appendChild(button);
    });
    [hand, bowler, arm, category, cameraChoice, groundChoice, endChoice].forEach(function (choice) {
        choice.addEventListener("change", play);
    });
    document.getElementById("skip").addEventListener("click", function () {
        stage.skip();
        status.textContent = title() + ": skipped";
    });

    if (query.has("w") || query.has("t")) {
        // One frame, as a picture in the stage's place, because a headless browser's screenshot leaves a WebGL
        // canvas blank. It is copied in the same task as it's drawn, while the canvas still holds it
        const one = options();
        if (query.has("t")) {
            one.atMs = number(query.get("t"), 0);
        } else {
            one.watchedMs = number(query.get("w"), 0) * 1000;
        }
        // The page isn't finished, and so isn't photographed, until a script that has to be fetched has been drawn
        const loaded = holdLoading();
        ready().then(function () {
            const picture = new Image();
            const drawn = stage.frame(script(), one);
            picture.src = drawn.toDataURL();
            picture.alt = "";
            picture.style.cssText = "display:block;width:100%;height:100%";
            // The picture takes the canvas's place, under whatever the stage has put over it
            drawn.replaceWith(picture);
            // Nothing of the page's over the picture, which is what is being looked at
            document.getElementById("controls").remove();
            status.remove();
        }).catch(function (error) {
            failed(error.message);
        }).finally(loaded);
    } else if (query.has("played")) {
        // Played through before the page has finished loading, so that a headless browser's screenshot shows
        // whether playing a moment works: its last frame, and how it ended
        const loaded = holdLoading();
        play().then(function () {
            if (!fetched && (!TITLES.hasOwnProperty(chosen) || DIRECTED[chosen] && !directed[asked()])) {
                // There's no such kind, or its script couldn't be fetched, which play has said
                loaded();
                return;
            }
            const picture = new Image();
            picture.src = stage.frame(script(), Object.assign(options(), { watchedMs: 1e9 })).toDataURL();
            picture.alt = "";
            picture.style.cssText = "display:block;width:100%;height:100%";
            document.getElementById("stage").replaceChildren(picture);
            loaded();
        });
    } else {
        play();
    }
}

// Keeps the page from finishing loading, which is when a headless browser takes its screenshot, until the function
// this gives back is called. A frame whose document is never finished does it
function holdLoading() {
    const hold = document.createElement("iframe");
    hold.hidden = true;
    document.body.appendChild(hold);
    hold.contentDocument.open();
    return function () {
        hold.contentDocument.close();
    };
}

function failed(message) {
    document.getElementById("status").textContent = "It can't be played, so the match page would keep its flourish: "
            + message;
}

window.addEventListener("error", function (event) {
    failed(event.message);
});
// The stage is loaded the way the match page will load it: only when there's a moment to play
import("/moments3d.js").then(function (moments) {
    const stage = moments.createStage(document.getElementById("stage"));
    if (!stage.supported) {
        failed("this browser has no WebGL");
        return null;
    }
    const from = new URLSearchParams(location.search).get("script");
    if (!from) {
        return start(stage, null);
    }
    const loaded = holdLoading();
    return fetch(from).then(function (response) {
        return response.json();
    }).then(function (script) {
        start(stage, script);
    }).finally(loaded);
}).catch(function (error) {
    failed(error.message);
});
