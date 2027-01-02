// How the 3D stage (moments3d.js) reads a MomentScript: a track's place at a time, the ground and kits the script and
// its setting describe, where a ball lodges in a stand, and the script made ready to play.

import { clamp, lerp, smooth, turn, seeded } from "./sums.js";

// What a ground and its sides look like when nothing says otherwise: a match outside a career, or a script that
// carries no more than its rope and comes with no setting. A league fixture's are in the reply's setting, which the
// page hands on with the script (docs/3d-moments.md, "The contract")
export const PLAIN = {
    boundaryM: 68,
    standsFrom: 6,
    stands: [
        { fromDeg: 0, toDeg: 58, rows: 31 }, { fromDeg: 62, toDeg: 118, rows: 15 },
        { fromDeg: 122, toDeg: 178, rows: 24 }, { fromDeg: 182, toDeg: 238, rows: 35 },
        { fromDeg: 242, toDeg: 298, rows: 13 }, { fromDeg: 302, toDeg: 358, rows: 22 }
    ].map(function (stand) {
        return Object.assign(stand, { state: "OPEN", fill: .45 });
    }),
    crowd: { home: "#7b1e3a", away: "#1f4e8c", homeShare: .75 },
    batting: 0x7b1e3a,
    fielding: 0x1f4e8c,
    whites: 0xf3efe2
};

// How a stand is built from its rows: each a step back and a step up, with two seats to the metre along it, which is
// how the server sizes a stand for its capacity (Stands.java)
export const ROW_DEPTH = .8;
const ROW_RISE = .45;
export const SEAT_WIDTH = .5;

// ---- The script ----

// Where a track is at a time, how far along the ground it has come and in how many strides. Before its first keyframe it
// is at it, and after its last it stays there
export function along(track, t) {
    const keys = track.keys;
    if (t <= keys[0].t) {
        return { x: keys[0].x, y: keys[0].y, z: keys[0].z, gone: 0, strides: 0 };
    }
    const last = keys.length - 1;
    if (t >= keys[last].t) {
        return { x: keys[last].x, y: keys[last].y, z: keys[last].z, gone: track.gone[last],
            strides: track.strides ? track.strides[last] : 0 };
    }
    let low = 0;
    let high = last;
    while (high - low > 1) {
        const middle = low + high >> 1;
        if (keys[middle].t <= t) {
            low = middle;
        } else {
            high = middle;
        }
    }
    const a = keys[low];
    const b = keys[high];
    const u = (t - a.t) / (b.t - a.t);
    return {
        x: lerp(a.x, b.x, u), y: lerp(a.y, b.y, u), z: lerp(a.z, b.z, u),
        gone: lerp(track.gone[low], track.gone[high], u),
        strides: track.strides ? lerp(track.strides[low], track.strides[high], u) : 0
    };
}

// How long either side of a time a figure's movement is taken over, in milliseconds
const EASE_MS = 170;

// How a track is moving at a time, in metres a second, taken over a third of a second so that a figure turns and
// gets into its stride rather than snapping
export function moving(track, t) {
    const before = along(track, t - EASE_MS);
    const after = along(track, t + EASE_MS);
    const x = (after.x - before.x) * 500 / EASE_MS;
    const z = (after.z - before.z) * 500 / EASE_MS;
    return { x: x, z: z, speed: Math.hypot(x, z) };
}

// How far a stride, a step with each foot, takes somebody at a speed in metres a second: a walker's is short, and a
// runner's longer the faster they go
export function strideAt(speed) {
    return lerp(1.4, 2.5, smooth(1.6, 5, speed));
}

// How far the move goes that a track is making at a time, in metres: from the keyframe it left to the one it is going
// to, taken over the same third of a second, and nothing while it stands. It tells a step or two from a run
export function moveOf(track, t) {
    const keys = track.keys;
    const from = t - EASE_MS;
    const to = t + EASE_MS;
    let sum = 0;
    for (let i = 1; i < keys.length; i++) {
        const during = Math.min(to, keys[i].t) - Math.max(from, keys[i - 1].t);
        if (during > 0) {
            sum += during * Math.hypot(keys[i].x - keys[i - 1].x, keys[i].z - keys[i - 1].z);
        }
    }
    return sum / (to - from);
}

// How fast somebody has to go to be running between the wickets rather than stepping to a ball or walking off, in metres
// a second, and how far
const RUNS_M_S = 2.2;
const RUNS_M = .9;
// How long a batter who has finished running takes to face as they would have stood, in milliseconds
const FACES_AGAIN_MS = 600;

// The ways a track runs, in order: when each sets off and ends, and the heading it has
function runsOf(track) {
    if (!track.runs) {
        track.runs = [];
        for (let i = 1; i < track.keys.length; i++) {
            const a = track.keys[i - 1];
            const b = track.keys[i];
            const metres = Math.hypot(b.x - a.x, b.z - a.z);
            if (metres >= RUNS_M && metres * 1000 >= RUNS_M_S * (b.t - a.t)) {
                track.runs.push({ from: a.t, to: b.t, heading: Math.atan2(b.x - a.x, b.z - a.z) });
            }
        }
    }
    return track.runs;
}

// Which way a batter faces at a time as they run between the wickets, who faced the given way before they ran: the way
// they are going, and round from one way to the next as they turn, on the side they can see the ball from. And how much
// they are in the middle of a turn, when the feet are what they are thinking of
export function betweenTheWickets(playing, track, t, rest) {
    const runs = runsOf(track);
    if (!runs.length || t <= runs[0].from - EASE_MS) {
        return { facing: rest, turning: 0 };
    }
    let now = 0;
    while (now + 1 < runs.length && runs[now + 1].from + EASE_MS <= t) {
        now++;
    }
    const run = runs[now];
    const next = runs[now + 1];
    // Before the first of them they turn from how they stood
    const set = now ? run.heading
            : rest + turn(rest, run.heading) * smooth(run.from - EASE_MS, run.from + 2 * EASE_MS, t);
    if (!next) {
        return { facing: set + turn(set, rest) * smooth(run.to, run.to + FACES_AGAIN_MS, t), turning: 0 };
    }
    const gone = smooth(run.to - EASE_MS, next.from + EASE_MS, t);
    let round = turn(run.heading, next.heading);
    if (Math.abs(round) > Math.PI / 2 && playing.ball) {
        // There are two ways round, and the one that faces the ball half way is the one they take
        const ball = along(playing.ball, run.to);
        const here = along(track, run.to);
        const other = round - Math.sign(round) * 2 * Math.PI;
        const off = function (by) {
            return Math.abs(turn(run.heading + by / 2, Math.atan2(ball.x - here.x, ball.z - here.z)));
        };
        round = off(other) < off(round) ? other : round;
    }
    return { facing: set + round * gone, turning: Math.abs(round) > Math.PI / 2 ? 4 * gone * (1 - gone) : 0 };
}

// Where a figure on a track is at a time: the track's place averaged over the third of a second about it. A script's
// track changes speed all at once at a keyframe, which nobody can: so a figure sets off and pulls up over that long,
// and rounds a corner. It is the place that moving() is the speed of, so the legs keep up with the ground, and at a
// steady pace it is where the track is. It is worked out from the track alone, so a frame is the same whenever it's
// drawn
export function eased(track, t) {
    const from = summed(track, t - EASE_MS);
    const to = summed(track, t + EASE_MS);
    const over = 2 * EASE_MS;
    return { x: (to.x - from.x) / over, y: (to.y - from.y) / over, z: (to.z - from.z) / over,
        gone: (to.gone - from.gone) / over, strides: (to.strides - from.strides) / over };
}

// A track's place and how far it has come, each added up over the time from its first keyframe to a time: what an
// average over any while is the difference of two of
function summed(track, t) {
    const keys = track.keys;
    if (!track.sums) {
        track.sums = [{ x: 0, y: 0, z: 0, gone: 0, strides: 0 }];
        for (let i = 1; i < keys.length; i++) {
            track.sums.push(added(track.sums[i - 1], along(track, keys[i - 1].t), along(track, keys[i].t),
                    keys[i].t - keys[i - 1].t));
        }
    }
    const last = keys.length - 1;
    if (t <= keys[0].t) {
        return added(track.sums[0], along(track, t), along(track, t), t - keys[0].t);
    }
    if (t >= keys[last].t) {
        return added(track.sums[last], along(track, t), along(track, t), t - keys[last].t);
    }
    let low = 0;
    while (keys[low + 1].t <= t) {
        low++;
    }
    return added(track.sums[low], along(track, keys[low].t), along(track, t), t - keys[low].t);
}

// A sum with a while added to it that a track spends going steadily from one place to another
function added(sum, a, b, ms) {
    const half = ms / 2;
    return { x: sum.x + (a.x + b.x) * half, y: sum.y + (a.y + b.y) * half, z: sum.z + (a.z + b.z) * half,
        gone: sum.gone + (a.gone + b.gone) * half, strides: sum.strides + (a.strides + b.strides) * half };
}

// What is known of where a script is played: what the script says of its ground, then what the match's setting
// says, then the plain ground. A script from the server says only where its rope is, and the rest comes with the
// reply, once for all its scripts; one that carries its own ground (the development page's) needs no setting
export function groundOf(script, setting) {
    const said = script.ground || {};
    const sent = setting && setting.ground || {};
    const pick = function (name, otherwise) {
        return said[name] != null ? said[name] : sent[name] != null ? sent[name] : otherwise;
    };
    return {
        boundaryM: pick("boundaryM", PLAIN.boundaryM), stands: pick("stands", PLAIN.stands),
        floodlights: pick("floodlights", "NONE"), crowd: pick("crowd", PLAIN.crowd), sky: pick("sky", "CLOUDY"),
        light: pick("light", "DAY"), boards: pick("boards", []),
        // The rope's distance on each of 16 bearings, or null for a round one, boundaryM away all round
        boundary: pick("boundary", null),
        // A ground isn't the same all the way round, so it matters which end the ball is bowled towards. The script
        // always bowls it towards +z, so it is the ground that turns
        turned: script.end === "B"
    };
}

// What the two sides wear: the script's cast's, or the setting's, or null for the page's own colours
export function kitsOf(script, setting) {
    const cast = script.cast || {};
    const sent = setting || {};
    return { batting: cast.batting || sent.batting || null, fielding: cast.fielding || sent.fielding || null };
}

// How a stand is drawn: how many of its rows are there to sit or land on, how deep and how high they go
export function shapeOf(stand) {
    const rows = Math.max(1, stand.rows || 1);
    // A stand going up has its lower half
    const built = stand.state === "BUILDING" ? Math.ceil(rows / 2) : rows;
    return { rows: rows, built: built, depth: built * ROW_DEPTH, rise: built * ROW_RISE, full: rows * ROW_DEPTH,
        top: STAND_WALL + rows * ROW_RISE };
}

// How high the stand is at a place, or 0 where there's none: between stands, short of them or behind them. It is the
// slope buildSurround gives each stand
export const STAND_WALL = 1.2;
const CROWD_HEIGHT = .9;

// How far the rope is on a bearing, in radians from bearing 0, interpolated between the ground's 16 as the server's
// Boundary.distanceTowards does
export function ropeAt(ground, angle) {
    const radii = ground.boundary;
    if (!radii || radii.length < 2) {
        return ground.boundaryM;
    }
    const at = ((angle / (2 * Math.PI) * radii.length) % radii.length + radii.length) % radii.length;
    const below = Math.floor(at);
    const along = at - below;
    return radii[below] * (1 - along) + radii[(below + 1) % radii.length] * along;
}

// Where a stand's front row starts: behind the furthest the rope comes along it, so that it never stands inside it
export function innerOf(ground, stand) {
    let furthest = ground.boundaryM;
    if (ground.boundary) {
        for (let deg = stand.fromDeg; deg <= stand.toDeg; deg += 2) {
            furthest = Math.max(furthest, ropeAt(ground, deg * Math.PI / 180));
        }
        furthest = Math.max(furthest, ropeAt(ground, stand.toDeg * Math.PI / 180));
    }
    return furthest + PLAIN.standsFrom;
}

function standAt(ground, x, z) {
    const r = Math.hypot(x, z);
    const turn = ground.turned ? -1 : 1;
    const bearing = Math.atan2(turn * x, turn * z) * 180 / Math.PI;
    const stand = ground.stands.find(function (one) {
        return ((bearing - one.fromDeg) % 360 + 360) % 360 <= one.toDeg - one.fromDeg;
    });
    if (!stand) {
        return 0;
    }
    const inner = innerOf(ground, stand);
    if (r < inner) {
        return 0;
    }
    const shape = shapeOf(stand);
    return r > inner + shape.depth + .5 ? 0 : STAND_WALL + clamp((r - inner) / shape.depth) * shape.rise;
}

// Where and when a script's ball comes down into a stand, or null if it never does. The script's ball flies on to
// the ground behind the rope, as the server scripts it without the stands, and would pass out of sight inside one
function lodging(ground, ball) {
    if (!ball) {
        return null;
    }
    for (let i = 0; i < ball.keys.length; i++) {
        const key = ball.keys[i];
        const height = standAt(ground, key.x, key.z);
        // It stops at the height of the crowd's heads, where it can still be seen among them
        if (height > 0 && key.y < height + CROWD_HEIGHT) {
            return { t: key.t, x: key.x, y: height + CROWD_HEIGHT, z: key.z };
        }
    }
    return null;
}

// Whether a boundary was a six, which is the one still in the air at the rope
export function clearsRope(ball, rope) {
    return along(ball, rope.t).y > .5;
}

// What a match's crowd gets up for, in the order it happens: when, how excited it is (bounceCrowd) and for how long, or for as long as the
// picture lasts. It's nothing until the cue that settles the ball, or the crowd would give the result away. The page
// isn't told whose ground it is, so everyone cheers alike
function cheersFor(cues, ball) {
    const cheers = [];
    const verdict = cues.VERDICT;
    if (verdict) {
        // Nothing on the field counts once it's reviewed, and nobody is on their feet for a not out. The script ends on
        // the verdict, so there's never a milestone or a win to cheer after it
        return verdict.detail === "OUT" ? [{ t: verdict.t, excited: 1.2, lasts: 3200 }] : cheers;
    }
    const wicket = cues.STUMPS || cues.CATCH || cues.FINGER;
    if (wicket) {
        cheers.push({ t: wicket.t, excited: 1.2, lasts: 3200 });
    } else if (cues.ROPE) {
        const six = ball && clearsRope(ball, cues.ROPE);
        cheers.push(six ? { t: cues.ROPE.t, excited: 1.6, lasts: 4000 } : { t: cues.ROPE.t, excited: .7, lasts: 2400 });
    }
    const party = cues.CELEBRATE;
    if (party && party.detail) {
        cheers.push({ t: party.t, excited: party.detail === "WIN" ? 1.8 : 1.4, lasts: Infinity });
    }
    return cheers;
}

// How the crowd is at a time in a script: how many seconds since it first got up, and how excited it is by then
export function cheering(playing, t) {
    const cheers = playing.cheers;
    if (!cheers.length || t <= cheers[0].t) {
        return { seconds: 0, excited: 0 };
    }
    return {
        seconds: (t - cheers[0].t) / 1000,
        excited: Math.max.apply(null, cheers.map(function (cheer) {
            const since = t - cheer.t;
            const over = cheer.lasts === Infinity ? 0 : smooth(cheer.lasts * .5, cheer.lasts, since);
            return cheer.excited * smooth(0, 400, since) * (1 - over);
        }))
    };
}

// Reads a script into what playing it needs: its tracks and cues by name, and the variety its seed gives
export function prepare(script, ground) {
    const tracks = {};
    (script.tracks || []).forEach(function (track) {
        if (!track.keyframes || !track.keyframes.length) {
            return;
        }
        const gone = [0];
        // How many strides it has gone in, each as long as its speed has it, so that the feet keep up with the ground at
        // any pace. A figure goes steadily from one keyframe to the next, so each way between two has strides of its own
        const strides = [0];
        for (let i = 1; i < track.keyframes.length; i++) {
            const a = track.keyframes[i - 1];
            const b = track.keyframes[i];
            const metres = Math.hypot(b.x - a.x, b.z - a.z);
            gone.push(gone[i - 1] + metres);
            strides.push(strides[i - 1] + metres / strideAt(metres * 1000 / Math.max(1, b.t - a.t)));
        }
        tracks[track.actor] = { keys: track.keyframes, gone: gone, strides: strides };
    });
    const cues = {};
    (script.cues || []).forEach(function (cue) {
        if (!cues[cue.kind]) {
            cues[cue.kind] = cue;
        }
    });
    const ball = tracks.ball;
    const released = cues.RELEASE ? cues.RELEASE.t : ball ? ball.keys[0].t : 0;
    const cast = script.cast || {};
    const random = seeded(script.seed | 0);
    const variety = [];
    for (let i = 0; i < 16; i++) {
        variety.push(random());
    }
    const shots = (script.shots || []).filter(function (shot) {
        return shot.toMs > shot.fromMs && shot.rate > 0;
    });
    const lasts = shots.reduce(function (sum, shot) {
        return sum + (shot.toMs - shot.fromMs) / shot.rate;
    }, 0);
    // The ball is in a hand once it's caught, once a fielder has broken the wicket with it, or once a throw that
    // breaks no wicket is taken
    const taken = cues.CATCH || (cues.STUMPS && cues.STUMPS.actor && cues.STUMPS.actor !== "striker" ? cues.STUMPS
            : cues.TAKE || null);
    // And in a fielder's from when they gather it until they throw it, or for good if they don't
    const held = cues.GATHER ? { actor: cues.GATHER.actor, from: cues.GATHER.t,
        to: cues.THROW && cues.THROW.actor === cues.GATHER.actor ? cues.THROW.t : Infinity } : null;
    const party = cues.CELEBRATE || null;
    // A season's moment has the club's side and nobody else (squad1 to squad11, the captain first)
    const squad = Object.keys(tracks).filter(function (actor) {
        return /^squad\d+$/.test(actor);
    }).sort(function (a, b) {
        return a.slice(5) - b.slice(5);
    });
    return {
        script: script, tracks: tracks, cues: cues, ball: ball, released: released, cast: cast, variety: variety,
        shots: shots, lasts: lasts, ground: ground, lodged: lodging(ground, ball),
        // Whose moment it is: a review's is whoever its verdict is for, whatever was given on the field. Otherwise
        // it's the side the script says is celebrating, or when it doesn't say, a wicket is the fielding side's
        // and anything else the batters'
        wicket: cues.VERDICT ? cues.VERDICT.detail === "OUT"
                : party && party.actor ? party.actor !== "striker" && party.actor !== "nonStriker"
                : !!(cues.STUMPS || cues.CATCH || cues.FINGER),
        // What there is to celebrate beyond the ball: a MILESTONE or a WIN, or nothing
        party: party ? party.detail : null,
        cheers: cheersFor(cues, ball),
        taken: taken,
        held: held,
        squad: squad,
        fielders: Object.keys(tracks).filter(function (actor) {
            return ["ball", "bowler", "striker", "nonStriker", "keeper", "umpire", "squareLegUmpire"]
                    .indexOf(actor) < 0 && squad.indexOf(actor) < 0;
        })
    };
}

// Where the script's ball is at a time, or null before it's let go or when the script has none
export function ballAt(playing, t) {
    if (!playing.ball || t < playing.ball.keys[0].t) {
        return null;
    }
    // A six that comes down in a stand stays where it landed, among the crowd
    if (playing.lodged && t >= playing.lodged.t) {
        return playing.lodged;
    }
    return along(playing.ball, t);
}
