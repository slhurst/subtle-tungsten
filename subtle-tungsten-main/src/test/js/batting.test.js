const { describe, test } = require("node:test");
const assert = require("node:assert/strict");
const path = require("node:path");
const { pathToFileURL } = require("node:url");

// Where a batter's arms are on the 3D stage, measured through the whole of each stroke, as no single frame shows an
// elbow that goes through the chest or swings round on its way
const part = (name) => import(pathToFileURL(path.join(__dirname, "../../main/resources/static/moments3d", name)));
const loaded = Promise.all([part("poses.js"), part("skeleton.js"), part("sums.js")]);

const RELEASED = 0;
const MET = 450;
const SHOULDERS = .2;
const STEP_MS = 10;

// Where the scripts have the ball met for each kind of stroke, as the batter sees it: how far in front of them towards
// the bowler, and how high. It's from their legs to wide of off stump
const FORWARD = { ahead: [.65], heights: [.2, .4, .62, .85] };
const EDGED = { ahead: [.3, .65], heights: [.2, .4, .62, .85] };
const STROKES = {
    FORWARD: EDGED, DRIVE: FORWARD, LOFT: FORWARD, SWEEP: FORWARD, RAMP: FORWARD, REVERSE_SWEEP: FORWARD,
    SWITCH_HIT: FORWARD, BACK: { ahead: [-.25, .3], heights: [.5, .8, 1.1, 1.3] },
    CUT: { ahead: [-.25], heights: [.5, .8, 1.1, 1.3] }, PULL: { ahead: [-.25], heights: [.5, .8, 1.1, 1.3] },
    MISS: { ahead: [.7, 1.1], heights: [.2, .4, .62, .85] }, LEAVE: FORWARD,
    PADDED: { ahead: [-.1], heights: [.3, .45] }
};
const ACROSS = [0, .25, .48, .8];

// Every frame of a stroke at each ball it's played to, from the stance until the batter stands easy: the top hand's arm
// in the body's own frame, with its own side to +x whichever arm it is, and the last frame's if the same hand was at
// the top of the handle
async function framesOf(kind) {
    const [poses, skeleton] = await loaded;
    const frames = [];
    STROKES[kind].ahead.forEach((ahead) => STROKES[kind].heights.forEach((height) => ACROSS.forEach((across) => {
        const played = { t: MET, kind, ball: [ahead, height, across], inside: false, blow: null };
        let last = null;
        for (let t = RELEASED - 400; t <= MET + 1700; t += STEP_MS) {
            const pose = poses.batting(RELEASED, played, t).pose;
            const arms = skeleton.armsOf(pose, SHOULDERS);
            const side = pose.bat.changed > .5 ? -1 : 1;
            const own = (place) => {
                const at = skeleton.inBody(pose, place);
                return [at[0] * side, at[1], at[2]];
            };
            const top = side > 0 ? arms.left : arms.right;
            const now = { side, when: `${kind} at ${played.ball}, ${t - MET} ms`, shoulder: own(top.joint),
                elbow: own(top.middle), hand: own(top.end) };
            frames.push(Object.assign({ last: last && last.side === side ? last : null }, now));
            last = now;
        }
    })));
    return frames;
}

const between = (sums, a, b) => sums.length3(sums.add3(a, b, -1));

for (const kind of Object.keys(STROKES)) {
    describe(`a batter's front elbow in a ${kind}`, () => {
        const frames = framesOf(kind);
        const through = async (check) => {
            const sums = (await loaded)[2];
            (await frames).forEach((now) => check(now, now.last, now.when, sums));
        };

        test("stays bent, as an elbow bends", () => through((now, last, when, sums) => {
            const reach = between(sums, now.shoulder, now.hand);
            // .56 is a straight arm, and .17 one folded as far as an elbow goes
            assert.ok(reach < .55, `straight, ${when}`);
            assert.ok(reach > .17, `folded up, ${when}`);
        }));

        test("points out in front of the chest, and never in or behind it", () => through((now, last, when, sums) => {
            // Which way the elbow is from the line of the shoulder and the hand
            const along = sums.unit3(sums.add3(now.hand, now.shoulder, -1));
            const points = sums.square3(sums.add3(now.elbow, now.shoulder, -1), along);
            assert.ok(points[0] * .7 + points[1] * .4 + points[2] * .55 > 0, `points inwards, ${when}`);
            assert.ok(now.elbow[2] > -.05, `behind the chest, ${when}`);
            assert.ok(now.elbow[0] > 0, `across the chest, ${when}`);
        }));

        test("goes nowhere through the body", () => through((now, last, when, sums) => {
            // The chest is a capsule .165 to each side of the spine and .13 in front of it, and the head a ball of .105
            for (let part = 0; part <= 1; part += .125) {
                const at = sums.lerp3(now.elbow, now.hand, part);
                if (at[1] > 0 && at[1] < .5) {
                    assert.ok(Math.hypot(at[0] / .165, at[2] / .13) > 1, `forearm in the chest, ${when}`);
                }
                assert.ok(between(sums, at, [0, .72, 0]) > .15, `forearm in the face, ${when}`);
            }
            if (now.elbow[1] < .5) {
                assert.ok(Math.hypot(now.elbow[0] / .165, now.elbow[2] / .13) > 1, `elbow in the chest, ${when}`);
            }
        }));

        test("never jumps from one frame to the next", () => through((now, last, when, sums) => {
            if (last) {
                const pace = between(sums, now.elbow, last.elbow) * 1000 / STEP_MS;
                assert.ok(pace < 8, `${pace.toFixed(1)} m/s, ${when}`);
            }
        }));
    });
}

describe("a batter playing a stroke", () => {
    test("has the front elbow of a drive up and towards the bowler, above the hands, as the bat meets the ball", async () => {
        const [poses, skeleton] = await loaded;
        const played = { t: MET, kind: "DRIVE", ball: [.65, .62, .48], inside: false, blow: null };
        const arm = skeleton.armsOf(poses.batting(RELEASED, played, MET).pose, SHOULDERS).left;
        // +x is towards the bowler, and +z the off side
        assert.ok(arm.middle[0] > arm.joint[0] + .15 && arm.middle[0] > arm.end[0] + .15);
        assert.ok(arm.middle[2] > arm.joint[2] + .05);
        assert.ok(arm.middle[1] > arm.end[1]);
    });

    test("has the bat where the ball is, however the arms have to hold it", async () => {
        const [poses, skeleton, sums] = await loaded;
        // By the strokes' usual heights, as a batter can't get a flat bat down to the grass
        const usual = { DRIVE: [.4, .62, .85], BACK: [.5, .8, 1.1], CUT: [.5, .8, 1.1], PULL: [.5, .8, 1.1],
            SWEEP: [.2, .4, .62], REVERSE_SWEEP: [.2, .4, .62] };
        for (const kind of Object.keys(usual)) {
            usual[kind].forEach((height) => ACROSS.forEach((across) => {
                const ball = [STROKES[kind].ahead[0], height, across];
                const played = { t: MET, kind, ball, inside: false, blow: null };
                const bat = skeleton.armsOf(poses.batting(RELEASED, played, MET).pose, SHOULDERS).bat;
                const blade = sums.add3(bat.top, bat.dir, skeleton.BAT.middle - .05);
                assert.ok(between(sums, blade, ball) < .1, `${kind} at ${ball}: ${between(sums, blade, ball)}`);
            }));
        }
    });

    test("keeps the front arm moving steadily as the bottom hand lets go to carry the bat", async () => {
        const [poses, skeleton, sums] = await loaded;
        for (const kind of ["DRIVE", "PULL", "FORWARD"]) {
            const ball = [STROKES[kind].ahead[0], .62, .48];
            const from = poses.batting(RELEASED, { t: MET, kind, ball, inside: false, blow: null }, MET + 500).pose;
            let last = null;
            for (let part = 0; part <= 1; part += .01) {
                const elbow = skeleton.armsOf(poses.mix(from, poses.CARRYING, part), SHOULDERS).left.middle;
                assert.ok(!last || between(sums, elbow, last) < .06, `${kind}, ${part}`);
                last = elbow;
            }
        }
    });

    test("is the same left-handed, as the figure is a mirror image that sees the ball mirrored", async () => {
        const skeleton = (await loaded)[1];
        // A right-hander faces +x at the crease and a left-hander -x, each with the ball to their off side
        const seen = (mirror) => skeleton.seenBy({ root: { position: { x: -.25 * mirror, y: 0, z: 9 } }, size: 1, mirror,
            heading: mirror * Math.PI / 2 }, { x: .2 * mirror, y: .6, z: 8.4 });
        seen(1).forEach((value, i) => assert.ok(Math.abs(value - seen(-1)[i]) < 1e-9));
        assert.ok(seen(1)[0] > 0 && seen(1)[2] > 0);
    });
});
