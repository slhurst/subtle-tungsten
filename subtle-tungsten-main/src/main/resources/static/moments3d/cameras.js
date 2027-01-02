// Where the 3D stage (moments3d.js) films each kind of shot from, and what it needs to know of a script to work that
// out.

import { STUMPS_Z, CREASE_Z, clamp, smooth, lerp, lerp3, unit3, turn } from "./sums.js";
import { along } from "./script.js";

// ---- Cameras ----

// Where each kind of shot is filmed from, what it looks at and its lens. Each is worked out from the script, so
// that it frames what happens wherever the director put it
export const CAMERAS = {
    // From high behind the bowler's arm, over the sightscreen, as close in as takes in everybody with a part in the ball
    BEHIND_ARM: function (view) {
        return view.behindArm();
    },
    // Square of the wicket on the side the striker faces. When the ball goes on behind the wicket it moves round in
    // front of square and looks back, so that the catchers there are side by side and not in each other's way
    SIDE_ON: function (view, ball) {
        if (view.end > 0 && view.furthest > STUMPS_Z + 3) {
            if (view.caught) {
                return besideTheCatch(view, ball);
            }
            const far = Math.min(view.furthest, STUMPS_Z + 14);
            return {
                from: [view.off * 7.5, 2.4, CREASE_Z - 11], at: [view.off * .5, 1, (CREASE_Z + far) / 2 - .5],
                fov: 24
            };
        }
        // Side on to the crease at the end where the wicket was broken, which for a run out may be the bowler's
        return {
            from: [view.off * 11, 2.2, view.end * (CREASE_Z + .3)], at: [0, .95, view.end * (CREASE_Z + .3)], fov: 22
        };
    },
    // Low and close to the striker's stumps, from the side the striker faces
    STUMP: function (view) {
        const at = [0, .7, STUMPS_Z + .2];
        return { from: closingIn(view, [view.off * 6.6, 1.1, STUMPS_Z - 3.5], at), at: at, fov: 30 };
    },
    // Close on whoever is celebrating, from the side the striker faces: one batter, the two who have won the match and
    // are running to each other, or the bowler and those who have run in
    CELEBRATION: function (view) {
        if (view.season) {
            const season = view.season;
            const who = season.who;
            if (season.trophy) {
                // In front of the side and closing in on the captain, with the crowd behind them
                const back = 11.5 - 3 * season.through;
                return {
                    from: [who.x - season.out[0] * back + season.out[1] * 1.6, 1.9,
                        who.z - season.out[1] * back - season.out[0] * 1.6],
                    at: [who.x + season.out[0] * .6, 1.5, who.z + season.out[1] * .6], fov: 27
                };
            }
            // Behind the side and to one hand, looking past them to the crowd they are saluting
            const back = 14 - 2 * season.through;
            return {
                from: [who.x - season.out[0] * back + season.out[1] * 5, 3,
                    who.z - season.out[1] * back - season.out[0] * 5],
                at: [who.x + season.out[0] * 5, 2.4, who.z + season.out[1] * 5], fov: 33
            };
        }
        const who = view.party;
        const back = view.fielding ? 13 : view.pair ? 11 : 8.5;
        const at = [who.x, view.fielding ? 1 : 1.15, who.z];
        // Batters who have just run the winning runs are filmed from the side they were filmed running from, or they
        // would be going the other way across the picture all at once
        const side = view.pair && view.running ? view.running.side : view.off;
        return {
            from: closingIn(view, [who.x + side * back, 2.3, who.z - back * .55], at), at: at,
            fov: view.pair ? pairFov(view.pair, back) : 26
        };
    },
    // Close on the striker where they are as the shot ends, from in front of them on the side they face, with room for
    // those who come over to one who is hurt
    STRIKER: function (view) {
        const who = view.batter;
        const at = [who.x, .9, who.z];
        const towardsMiddle = who.z < 0 ? 1 : -1;
        return { from: closingIn(view, [who.x + view.off * 7.5, 2, who.z + towardsMiddle * 4.5], at), at: at, fov: 27 };
    },
    // Close on a catch in the field, or one put down, from the striker's side of it, so that the ball drops into the
    // picture and the catcher fills a third of it, with room on either side for a dive
    CATCH: function (view, ball) {
        if (!view.caught) {
            return CAMERAS.FOLLOW_BALL(view, ball);
        }
        const at = [view.caught.x, 1.35, view.caught.z];
        return { from: lerp3(view.caught.from, at, lerp(-STARTS_BACK, CATCH_ENDS_IN, view.through)), at: at, fov: 30 };
    },
    // Close on the umpire giving a decision or a signal, from in front, with the raised finger in the picture
    UMPIRE: function (view, ball) {
        if (!view.umpire) {
            return CAMERAS.WIDE(view, ball);
        }
        const at = [view.umpire.at.x, 1.45, view.umpire.at.z];
        return { from: closingIn(view, view.umpire.from, at), at: at, fov: 24 };
    },
    // From behind the striker, away from where the ball ends up, looking under the ball so that the ground it is
    // flying over stays in the picture
    FOLLOW_BALL: function (view, ball) {
        const from = [view.striker.x - view.away[0] * 22 + view.away[1] * 5, 4.5,
            view.striker.z - view.away[1] * 22 - view.away[0] * 5];
        const far = Math.hypot(ball.x - from[0], ball.z - from[2]);
        // The lens closes in as the ball goes away, but never so far that the ball is out of the top of the picture
        const fov = Math.max(clamp(1200 / far, 12, 40), 2 * Math.atan(.6 * ball.y / far) * 180 / Math.PI);
        return { from: from, at: [ball.x, ball.y * .55, ball.z], fov: fov };
    },
    // The camera that follows the play: from a gantry behind the striker, away from where the ball ends up, so that
    // the ball goes away from it towards the rope and the crowd. It starts on the whole pitch, goes out with the ball,
    // a little ahead of it, closing in on whoever is there to field it, and comes back to the pitch with a throw, so
    // that the batters it is racing are in the picture as it gets there
    WIDE: function (view, ball) {
        if (view.season) {
            // From over the middle of the ground, taking in the side and the stand they are in front of
            const season = view.season;
            const to = season.ends;
            return {
                from: [to.x - season.out[0] * 46 + season.out[1] * 13, 13,
                    to.z - season.out[1] * 46 - season.out[0] * 13],
                at: [to.x + season.out[0] * 8, 6, to.z + season.out[1] * 8], fov: 33
            };
        }
        const lead = view.lead || ball;
        if (view.running) {
            return overTheRunning(view, lead);
        }
        // A ball that has been fielded and is only held is of no more interest, and the batters still running are
        const out = smooth(PLAY_NEAR_M, PLAY_FAR_M, fromThePitch(lead)) * (view.settles ? 1 : 1 - view.rest);
        const from = [view.striker.x - view.away[0] * GANTRY_BACK_M - view.away[1] * GANTRY_ASIDE_M, GANTRY_HEIGHT_M,
            view.striker.z - view.away[1] * GANTRY_BACK_M + view.away[0] * GANTRY_ASIDE_M];
        // A ball in the air is looked at from under it, so that whoever is waiting for it stays in the picture
        const at = lerp3([0, 1, 0], [lead.x, 1 + lead.y * .45, lead.z], out);
        const far = Math.hypot(at[0] - from[0], at[1] - from[1], at[2] - from[2]);
        // Both ends of the pitch while the ball is near it, then only the ball and those about it, and never so close
        // that the ball is out of the top of the picture or the grass under it out of the bottom
        const pitch = lensFor(from, at, PITCH_ENDS);
        const across = lerp(PLAY_ACROSS_M, REST_ACROSS_M, view.settles ? view.rest : 0);
        const play = Math.max(across / 1.6, (ball.y - at[1]) / IN_THE_AIR + .8, at[1] / IN_THE_AIR) / far;
        return { from: from, at: at, fov: 2 * Math.atan(lerp(pitch, play, out)) * 180 / Math.PI };
    },
    // The ball-tracking picture: from high behind the bowler's stumps as the ball sets off, coming down to just
    // above the height of the stumps (0.71m), and nearly in line with them, as it gets to the striker. From that
    // height a ball that is higher than the stumps where it reaches them looks higher, whereas from higher
    // up a ball passing over the top, with the pad struck in front of them, looked as if it would hit them; and from
    // nearly in line, a ball outside the line of the stumps looks outside it
    TRACKING: function (view, ball) {
        const gone = smooth(-6, STUMPS_Z - 1.5, ball.z);
        return {
            from: lerp3([view.off * .8, 7, -21], [view.off * .5, .82, STUMPS_Z - 7.5], gone),
            at: lerp3([0, 0, 3.5], [0, .45, STUMPS_Z], gone), fov: lerp(21, 17, gone)
        };
    }
};

// The batters running and the ball being fielded, from the same gantry, which for these is behind the striker from where
// the ball is fielded: so the pitch is in front of the camera and the fielder beyond it, and both fit in one picture.
// The whole pitch is in it all the time, as the running is what there is to see, and the picture only opens out to take
// in the ball as it goes, and closes again with the throw. It never chases the ball, which would be out and back again
// in a second or two
function overTheRunning(view, lead) {
    const running = view.running;
    const pitch = framing(running.from, PITCH_ENDS);
    const all = framing(running.from, PITCH_ENDS.concat(running.field));
    const out = smooth(0, 1, fromThePitch(lead) / Math.max(PLAY_NEAR_M, fromThePitch(running.spot)));
    return { from: running.from, at: lerp3(pitch.at, all.at, out),
        fov: 2 * Math.atan(lerp(pitch.half, all.half, out)) * 180 / Math.PI };
}

// Where a camera at a place looks, and the tangent of half its lens, to take in some others
function framing(from, places) {
    let left = Infinity;
    let right = -Infinity;
    let low = Infinity;
    let high = -Infinity;
    const first = Math.atan2(places[0][0] - from[0], places[0][2] - from[2]);
    places.forEach(function (place) {
        const along = Math.hypot(place[0] - from[0], place[2] - from[2]);
        const way = turn(first, Math.atan2(place[0] - from[0], place[2] - from[2]));
        const up = Math.atan2(place[1] - from[1], along);
        left = Math.min(left, way);
        right = Math.max(right, way);
        low = Math.min(low, up);
        high = Math.max(high, up);
    });
    const way = first + (left + right) / 2;
    const up = (low + high) / 2;
    // As far off as the pitch is, so that going from one to another is a turn of the head
    const far = GANTRY_BACK_M;
    const at = [from[0] + Math.sin(way) * far, from[1] + Math.tan(up) * far, from[2] + Math.cos(way) * far];
    return { at: at, half: lensFor(from, at, places) };
}

// Where the batters' running is filmed from, and what there is of the ball to take in: where it gets furthest to, with
// whoever fields it there, and as high as it goes. Nothing unless they get to the other end, or for a ball that is
// caught or gets to the rope, which is what the picture is of then
function runningOf(playing, striker) {
    const cues = playing.cues;
    const track = playing.tracks.striker;
    if (!track || !playing.ball || cues.CATCH || cues.DROP || cues.ROPE || !track.keys.some(function (key) {
        return key.z < -STUMPS_Z / 2;
    })) {
        return null;
    }
    const hit = playing.ball.keys.filter(function (key) {
        return !cues.BAT || key.t >= cues.BAT.t;
    });
    const most = function (much) {
        return hit.reduce(function (best, key) {
            return much(key) > much(best) ? key : best;
        }, hit[0]);
    };
    const spot = most(function (key) {
        return Math.hypot(key.x - striker.x, key.z - striker.z);
    });
    const top = most(function (key) {
        return key.y;
    });
    const away = unit3([spot.x - striker.x, 0, spot.z - striker.z], [0, 0, -1]);
    const from = [striker.x - away[0] * GANTRY_BACK_M - away[2] * GANTRY_ASIDE_M, GANTRY_HEIGHT_M,
        striker.z - away[2] * GANTRY_BACK_M + away[0] * GANTRY_ASIDE_M];
    return { from: from, side: from[0] < 0 ? -1 : 1, spot: spot,
        field: [[spot.x, 0, spot.z], [spot.x, REACH_M, spot.z], [top.x, top.y, top.z]] };
}

// Where the camera that follows the play is: how far behind the striker, how far to one side and how high, in metres
const GANTRY_BACK_M = 34;
const GANTRY_ASIDE_M = 12;
const GANTRY_HEIGHT_M = 8;
// How far that camera takes in to each side of the ball once it is well away from the pitch, in metres, and how far
// from the pitch that is: nearer than the first it takes in the whole pitch, and between the two some of each
const PLAY_ACROSS_M = 8;
// And once a ball that settles things where it stops has come to rest, in a catcher's hands or at the rope, which it
// closes in on
const REST_ACROSS_M = 5;
const PLAY_NEAR_M = 4;
const PLAY_FAR_M = 26;
// How far up or down the picture from its middle a ball in the air, or the grass under it, may be, as a part of the way
const IN_THE_AIR = .8;
// The ends of the pitch with a batter's ground beyond each, at the grass and at the height of a head, which is what a
// picture of the pitch has to take in, and the margin it leaves round them as a part of the picture
const PITCH_ENDS = [-1, 1].flatMap(function (end) {
    return [[0, 0, end * (STUMPS_Z + 1.5)], [0, 1.9, end * (STUMPS_Z + 1.5)]];
});
const PITCH_MARGIN = 1.18;

// The lens that takes in some places from a camera looking at another: the tangent of half the angle it sees from top
// to bottom. The stage keeps at least the width a 16:10 picture has, so what it must see from side to side counts for
// that much less
function lensFor(from, at, places) {
    const ahead = unit3([at[0] - from[0], at[1] - from[1], at[2] - from[2]], [0, 0, 1]);
    const right = unit3([-ahead[2], 0, ahead[0]], [1, 0, 0]);
    const up = [right[1] * ahead[2] - right[2] * ahead[1], right[2] * ahead[0] - right[0] * ahead[2],
        right[0] * ahead[1] - right[1] * ahead[0]];
    return places.reduce(function (most, place) {
        const to = [place[0] - from[0], place[1] - from[1], place[2] - from[2]];
        const depth = Math.max(1, to[0] * ahead[0] + to[1] * ahead[1] + to[2] * ahead[2]);
        const across = Math.abs(to[0] * right[0] + to[1] * right[1] + to[2] * right[2]) / depth / 1.6;
        const above = Math.abs(to[0] * up[0] + to[1] * up[1] + to[2] * up[2]) / depth;
        return Math.max(most, across * PITCH_MARGIN, above * PITCH_MARGIN);
    }, 0);
}

// How far a place is from the pitch, in metres along the ground: nothing for one between the wickets
function fromThePitch(place) {
    return Math.hypot(place.x, Math.max(0, Math.abs(place.z) - STUMPS_Z));
}

// How long the camera that follows the play looks ahead of the ball, and how long behind it, in milliseconds, and in
// how many steps
const LEADS_MS = 560;
const TRAILS_MS = 160;
const LEAD_STEPS = 9;

// Where a camera that follows a ball looks at a time: where the ball is on average over a little while, most of it
// still to come. So it leads the ball, as somebody following it with a camera does, it turns a corner with a bounce,
// a catch or a throw rather than at it, and it starts and stops gently, since a ball is at its first place before its
// track starts and at its last once that ends
export function leading(ball, t) {
    const sum = { x: 0, y: 0, z: 0 };
    for (let i = 0; i < LEAD_STEPS; i++) {
        const at = along(ball, t - TRAILS_MS + (LEADS_MS + TRAILS_MS) * i / (LEAD_STEPS - 1));
        sum.x += at.x / LEAD_STEPS;
        sum.y += at.y / LEAD_STEPS;
        sum.z += at.z / LEAD_STEPS;
    }
    return sum;
}

// How long a ball has to have been still for its camera to take it to be at rest, in milliseconds, how much of that
// while it has to have been still for the camera to begin to, and how slowly it may be moving along the ground and
// still be still, in metres a second
const RESTS_MS = 1300;
const RESTS_FROM = .3;
const STILL_M_S = .5;

// How nearly a ball has come to rest at a time, from not at all to wholly: by how much of the while before it the ball
// was still. So a ball that stops is at rest a little later and by degrees, as whoever is following it comes to see
// that it has, and one that is picked up and thrown at once never is
export function resting(ball, t) {
    const keys = ball.keys;
    const from = t - RESTS_MS;
    // Once its track has ended it is wherever it was left
    let still = Math.max(0, t - Math.max(from, keys[keys.length - 1].t));
    for (let i = 1; i < keys.length; i++) {
        const a = keys[i - 1];
        const b = keys[i];
        if (b.t > from && a.t < t && Math.hypot(b.x - a.x, b.z - a.z) * 1000 < STILL_M_S * (b.t - a.t)) {
            still += Math.min(t, b.t) - Math.max(from, a.t);
        }
    }
    return smooth(RESTS_FROM, 1, still / RESTS_MS);
}

// How long after the bat the players in the middle still have to be in the picture from behind the arm. By later they
// may be running off to celebrate
const PLAYED_OUT_MS = 400;
// The room for a player's raised arms, and around everybody, as a part of the picture
const REACH_M = 2.3;
const ARM_MARGIN = 1.12;

// The picture from behind the arm, which closes in as the ball is let go. First it takes in the bowler running up, the
// batters and the keeper; then the same once the bowler is through the crease, and whoever catches the ball or puts it
// down if this is the camera that shows them do it. Without anybody close in it's nearer than one that would have to
// show a gully. The umpire is nearest to it, and may be cut off below
function framedBehindTheArm(playing, t) {
    const live = playing.shots.filter(function (shot) {
        return shot.kind === "BEHIND_ARM";
    });
    const starts = live.length ? live[0].fromMs : 0;
    const bat = playing.cues.BAT ? playing.cues.BAT.t : playing.released;
    const middle = ["bowler", "striker", "nonStriker", "keeper"].filter(function (actor) {
        return playing.tracks[actor];
    });
    const placesAt = function (times) {
        return middle.flatMap(function (actor) {
            return times.map(function (when) {
                return along(playing.tracks[actor], when);
            });
        });
    };
    const played = placesAt([playing.released, bat, bat + PLAYED_OUT_MS]);
    [playing.cues.CATCH, playing.cues.DROP].forEach(function (chance) {
        const shown = chance && playing.tracks[chance.actor] && live.some(function (shot) {
            return shot.fromMs <= chance.t && shot.toMs >= chance.t;
        });
        if (shown) {
            played.push(along(playing.tracks[chance.actor], starts), along(playing.tracks[chance.actor], chance.t));
        }
    });
    const from = [0, 15, -(playing.ground.boundaryM + 20)];
    const before = takingIn(from, placesAt([starts, playing.released]));
    const after = takingIn(from, played);
    const gone = smooth(playing.released, bat + 100, t);
    return { from: from, at: lerp3(before.at, after.at, gone), fov: lerp(before.fov, after.fov, gone) };
}

// Where a camera looking down the ground looks, and its lens, to take in players at these places
function takingIn(from, places) {
    let left = Infinity;
    let right = -Infinity;
    let low = Infinity;
    let high = -Infinity;
    (places.length ? places : [{ x: 0, z: -STUMPS_Z }, { x: 0, z: STUMPS_Z }]).forEach(function (place) {
        const far = place.z - from[2];
        left = Math.min(left, (place.x - .6) / far);
        right = Math.max(right, (place.x + .6) / far);
        low = Math.min(low, -from[1] / far);
        high = Math.max(high, (REACH_M - from[1]) / far);
    });
    // The stage keeps at least the width a 16:10 picture has
    const half = Math.max((high - low) / 2, (right - left) / 2 / 1.6) * ARM_MARGIN;
    return {
        at: [(left + right) / 2 * -from[2], from[1] + (low + high) / 2 * -from[2], 0],
        fov: 2 * Math.atan(half) * 180 / Math.PI
    };
}

// How much further off than its place a camera that moves in starts, and how much nearer it ends, as parts of the way
const STARTS_BACK = .07;
const ENDS_IN = .09;

// A catch's camera comes in further than the others do, so that the catcher is most of the picture by the time the ball
// gets there
const CATCH_ENDS_IN = .24;

// A camera's place as it moves slowly in on what it's looking at, by how far through the shot it is
function closingIn(view, from, at) {
    return lerp3(from, at, lerp(-STARTS_BACK, ENDS_IN, view.through));
}

// The lens that takes in two batters a distance apart from so far back, with a metre to spare on either side of them. The
// camera already looks at where they will meet, so it closes in as they come together. It is never closer than on the
// other celebrations, which it comes to by degrees, and the stage keeps at least the width a 16:10 picture has
function pairFov(apart, back) {
    const far = back * Math.hypot(1, .55);
    const wide = 2 * Math.atan((apart / 2 + 1) / (far * 1.6)) * 180 / Math.PI;
    return (26 + wide + Math.hypot(wide - 26, 4)) / 2;
}

// The widest the side-on picture of a catch behind the wicket takes in, from side to side, before the camera goes
// further back, and the margin it leaves on either side of the striker and the catcher
const WIDEST_CATCH_SPAN = .65;
const CATCH_MARGIN = .12;

// A catch behind the wicket from in front of square, with both the striker and where the ball is caught in the
// picture, which turns a little with the ball. Looking down the line of the slips, as for a catch at first slip,
// a catch at gully or a fourth slip would be out of the side of the picture, so the camera looks between them
// instead, and goes back until both fit without too wide a lens
function besideTheCatch(view, ball) {
    const ends = [view.striker, view.caught];
    let from = null;
    let bearings = null;
    // A catch so wide that they don't fit even from the furthest back is taken from there with a wider lens
    for (let back = 0; back <= 24; back += 2) {
        from = [view.off * (7.5 + back * .25), 2.4 + back * .08, CREASE_Z - 11 - back];
        bearings = ends.map(function (end) {
            return Math.atan2(end.x - from[0], end.z - from[2]);
        });
        if (Math.abs(bearings[0] - bearings[1]) <= WIDEST_CATCH_SPAN) {
            break;
        }
    }
    const low = Math.min(bearings[0], bearings[1]);
    const high = Math.max(bearings[0], bearings[1]);
    const middle = (low + high) / 2;
    const following = clamp(Math.atan2(ball.x - from[0], ball.z - from[2]), low, high);
    const looking = lerp(middle, following, .3);
    const half = Math.max(looking - low, high - looking) + CATCH_MARGIN;
    const far = Math.hypot((ends[0].x + ends[1].x) / 2 - from[0], (ends[0].z + ends[1].z) / 2 - from[2]);
    return {
        from: from, at: [from[0] + Math.sin(looking) * far, 1, from[2] + Math.cos(looking) * far],
        // The stage keeps at least the width a 16:10 picture has, so the lens is set by how wide it must be
        fov: Math.max(24, 2 * Math.atan(Math.tan(half) / 1.6) * 180 / Math.PI)
    };
}

// How far from a catch in the field its camera is, and how high
const CATCH_FROM_M = 10;
const CATCH_HEIGHT_M = 1.5;

// Where a catch in the field is filmed from: a little to one hand of the line back to the striker, and further round for
// one so close in that the striker would be in the way
function besideTheCatcher(playing, chance, at, striker) {
    const round = lerp(1.2, .35, smooth(8, 20, Math.hypot(striker.x - at.x, striker.z - at.z)));
    const from = clearer(playing, chance.actor, chance.t, at, Math.atan2(striker.x - at.x, striker.z - at.z), round,
            CATCH_FROM_M);
    return [from[0], CATCH_HEIGHT_M, from[1]];
}

// How far from an umpire giving a decision their camera is, how high, and how far round from straight in front of them
const UMPIRE_FROM_M = 6.5;
const UMPIRE_HEIGHT_M = 1.75;
const UMPIRE_ROUND = .3;

// Where a decision is filmed from: in front of the umpire who gives it, as they look at the striker's wicket
function beforeTheUmpire(playing, cue) {
    const actor = cue.actor || "umpire";
    if (!playing.tracks[actor]) {
        return null;
    }
    const at = along(playing.tracks[actor], cue.t);
    const from = clearer(playing, actor, cue.t, at, Math.atan2(-at.x, CREASE_Z - at.z), UMPIRE_ROUND, UMPIRE_FROM_M);
    return { from: [from[0], UMPIRE_HEIGHT_M, from[1]], at: at };
}

// How far clear of the line of sight anybody else has to be for a view to be as good as any
const CLEAR_M = 1.2;

// The place so far from an actor, and so far round to one hand or the other of a bearing from them, or twice as far
// round, that has the clearest view of them at a time, as x and z. Of several as clear as they need to be it's the first
function clearer(playing, actor, t, at, bearing, round, far) {
    const others = Object.keys(playing.tracks).filter(function (other) {
        return other !== "ball" && other !== actor;
    }).map(function (other) {
        return along(playing.tracks[other], t);
    });
    let best = null;
    [1, -1, 2, -2].forEach(function (hand) {
        const to = [Math.sin(bearing + hand * round), Math.cos(bearing + hand * round)];
        // How far the nearest of the others is from the line of sight
        const clear = others.reduce(function (nearest, other) {
            const x = other.x - at.x;
            const z = other.z - at.z;
            const on = clamp((x * to[0] + z * to[1]) / far) * far;
            return Math.min(nearest, Math.hypot(x - to[0] * on, z - to[1] * on));
        }, CLEAR_M);
        if (!best || clear > best.clear) {
            best = { clear: clear, from: [at.x + to[0] * far, at.z + to[1] * far] };
        }
    });
    return best.from;
}

// How long after two batters have got to each other the picture of them is still closing in, in milliseconds
const PAIR_SETTLES_MS = 600;

// What the cameras need to know of a script and a shot of it
export function viewOf(playing, shot, t) {
    const striker = playing.tracks.striker ? along(playing.tracks.striker, 0) : { x: 0, z: CREASE_Z };
    const keys = playing.ball ? playing.ball.keys : [];
    const last = keys.length ? keys[keys.length - 1] : { x: 0, z: -1 };
    const away = unit3([last.x - striker.x, 0, last.z - striker.z], [0, 0, -1]);
    let furthest = STUMPS_Z;
    keys.forEach(function (key) {
        if (key.t >= shot.fromMs && key.t <= shot.toMs) {
            furthest = Math.max(furthest, key.z);
        }
    });
    // The end the wicket was broken at, and where whoever is celebrating is as the shot ends
    const stumps = playing.cues.STUMPS && playing.ball ? along(playing.ball, playing.cues.STUMPS.t) : null;
    // Where a catch is taken or put down
    const chance = playing.cues.CATCH || playing.cues.DROP;
    const caught = chance && playing.ball ? along(playing.ball, chance.t) : null;
    if (caught) {
        caught.from = besideTheCatcher(playing, chance, caught, striker);
    }
    const celebrant = playing.tracks[playing.wicket ? "bowler" : "striker"];
    let who = celebrant ? along(celebrant, shot.toMs) : striker;
    // Two batters who have won the match meet half way, so the picture is of the place between them, and has to be wide
    // enough for how far apart they still are
    let pair = 0;
    if (!playing.wicket && playing.party === "WIN" && celebrant && playing.tracks.nonStriker) {
        const partner = playing.tracks.nonStriker;
        const met = along(partner, shot.toMs);
        who = { x: (who.x + met.x) / 2, z: (who.z + met.z) / 2 };
        const apart = function (when) {
            const one = along(celebrant, when);
            const other = along(partner, when);
            return Math.hypot(one.x - other.x, one.z - other.z);
        };
        // The lens closes in on them a little behind their coming together, and gently, rather than keeping step with
        // them and stopping dead when they do
        const there = Math.max(celebrant.keys[celebrant.keys.length - 1].t, partner.keys[partner.keys.length - 1].t);
        pair = lerp(apart(shot.fromMs), apart(shot.toMs),
                smooth(shot.fromMs, Math.min(shot.toMs, there + PAIR_SETTLES_MS), t));
    }
    // The decision or the signal this shot is of, which is a review's verdict once the ball has been looked at again
    const answer = playing.cues.FINGER || playing.cues.SIGNAL;
    const verdict = playing.cues.VERDICT;
    const decision = verdict && (!answer || shot.toMs > verdict.t) ? verdict : answer;
    const through = clamp((t - shot.fromMs) / Math.max(1, shot.toMs - shot.fromMs));
    let season = null;
    if (playing.squad.length) {
        // A season's moment is filmed about its side: the captain with the trophy, and otherwise the middle of them
        const trophy = !!playing.cues.TROPHY;
        const middle = function (when) {
            const some = trophy ? [playing.squad[0]] : playing.squad;
            const sum = some.reduce(function (total, actor) {
                const at = along(playing.tracks[actor], when);
                return { x: total.x + at.x / some.length, z: total.z + at.z / some.length };
            }, { x: 0, z: 0 });
            return sum;
        };
        const ends = middle(shot.toMs);
        const out = unit3([ends.x, 0, ends.z], [1, 0, 0]);
        season = {
            trophy: trophy, who: middle(t), ends: ends, out: [out[0], out[2]], through: through
        };
    }
    return {
        season: season, through: through, running: runningOf(playing, striker), lead: playing.ball ? leading(playing.ball, t) : null,
        rest: playing.ball ? resting(playing.ball, t) : 0, settles: !!(playing.cues.CATCH || playing.cues.ROPE),
        behindArm: function () {
            return framedBehindTheArm(playing, t);
        },
        rope: playing.ground.boundaryM, off: playing.cast.strikerLeftHanded ? -1 : 1, striker: striker,
        away: [away[0], away[2]], furthest: furthest, caught: caught,
        umpire: decision ? beforeTheUmpire(playing, decision) : null, end: stumps && stumps.z < 0 ? -1 : 1,
        fielding: playing.wicket, pair: pair, party: who,
        batter: playing.tracks.striker ? along(playing.tracks.striker, shot.toMs) : striker
    };
}
