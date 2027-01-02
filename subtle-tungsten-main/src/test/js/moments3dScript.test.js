const { describe, test } = require("node:test");
const assert = require("node:assert/strict");
const path = require("node:path");
const { pathToFileURL } = require("node:url");

// How the 3D stage reads a script: when a match's crowd is on its feet, and where a figure is on its track. The
// stage's parts are modules, and this one needs no three.js, so it's imported as it is
const reading = import(pathToFileURL(path.join(__dirname, "../../main/resources/static/moments3d/script.js")));

// A script with these cues, whose ball is at a height at the rope
async function crowdAt(cues, t, height = 0) {
    const { prepare, cheering } = await reading;
    const ball = { actor: "ball", keyframes: [{ t: 0, x: 0, y: height, z: 0 }, { t: 9000, x: 0, y: height, z: 60 }] };
    const playing = prepare({ seed: 1, cues, tracks: [ball], shots: [] }, { boundaryM: 64, stands: [] });
    return cheering(playing, t).excited;
}

describe("a match's crowd", () => {
    test("stays seated until the ball is settled, and sits down again", async () => {
        const cues = [{ t: 1000, kind: "BAT", detail: "LOFT" }, { t: 3000, kind: "ROPE" }];
        assert.equal(await crowdAt(cues, 3000), 0);
        assert.ok(await crowdAt(cues, 4000) > 0);
        assert.equal(await crowdAt(cues, 9000), 0);
    });

    test("is more excited by a six than a four", async () => {
        const cues = [{ t: 3000, kind: "ROPE" }];
        assert.ok(await crowdAt(cues, 4000, 8) > await crowdAt(cues, 4000, 0));
    });

    test("doesn't get up for a chance put down, nor for nothing at all", async () => {
        assert.equal(await crowdAt([{ t: 3000, kind: "DROP", actor: "keeper" }], 4000), 0);
        assert.equal(await crowdAt([], 4000), 0);
    });

    test("waits for a review's verdict, and gets up only for an out", async () => {
        const reviewed = (detail) => [{ t: 2000, kind: "CATCH", actor: "keeper" }, { t: 2500, kind: "FINGER" },
            { t: 5000, kind: "VERDICT", detail }];
        assert.equal(await crowdAt(reviewed("OUT"), 4900), 0);
        assert.ok(await crowdAt(reviewed("OUT"), 6000) > 0);
        assert.equal(await crowdAt(reviewed("NOT_OUT"), 6000), 0);
    });

    test("stays up for a milestone or a win, and not for a wicket's own celebration", async () => {
        const wicket = (detail) => [{ t: 1000, kind: "STUMPS" }, { t: 1600, kind: "CELEBRATE", detail }];
        assert.equal(await crowdAt(wicket(null), 8000), 0);
        assert.ok(await crowdAt(wicket("WIN"), 8000) > await crowdAt(wicket("MILESTONE"), 8000));
        assert.ok(await crowdAt(wicket("MILESTONE"), 8000) > 0);
    });
});

// Who the script has holding the ball, given its cues
async function holding(cues) {
    const { prepare } = await reading;
    const ball = { actor: "ball", keyframes: [{ t: 0, x: 0, y: 1, z: 0 }, { t: 9000, x: 0, y: 1, z: 10 }] };
    return prepare({ seed: 1, cues, tracks: [ball], shots: [] }, { boundaryM: 64, stands: [] });
}

describe("a ball in somebody's hand", () => {
    test("is the catcher's from the catch, and whoever breaks the wicket by hand's", async () => {
        assert.equal((await holding([{ t: 4000, kind: "CATCH", actor: "COVER" }])).taken.actor, "COVER");
        assert.equal((await holding([{ t: 4000, kind: "STUMPS", actor: "keeper" }])).taken.actor, "keeper");
        assert.equal((await holding([{ t: 4000, kind: "STUMPS", actor: null }])).taken, null);
        assert.equal((await holding([{ t: 4000, kind: "STUMPS", actor: "striker" }])).taken, null);
    });

    test("is the fielder's from the gather until the throw, and then whoever takes the throw's", async () => {
        const thrown = await holding([{ t: 4000, kind: "GATHER", actor: "COVER" },
            { t: 5000, kind: "THROW", actor: "COVER" }, { t: 6000, kind: "TAKE", actor: "keeper" }]);
        assert.deepEqual(thrown.held, { actor: "COVER", from: 4000, to: 5000 });
        assert.deepEqual([thrown.taken.actor, thrown.taken.t], ["keeper", 6000]);
    });

    test("stays the fielder's when they don't throw it", async () => {
        const kept = await holding([{ t: 4000, kind: "GATHER", actor: "COVER" }]);
        assert.deepEqual(kept.held, { actor: "COVER", from: 4000, to: Infinity });
        assert.equal(kept.taken, null);
    });

    test("is nobody's when it's only hit", async () => {
        const hit = await holding([{ t: 1000, kind: "BAT", detail: "DRIVE" }]);
        assert.equal(hit.held, null);
        assert.equal(hit.taken, null);
    });
});

// A fielder who stands until one second, runs ten metres down the ground in two and stands again
async function runner() {
    const { prepare } = await reading;
    const track = { actor: "COVER", keyframes: [{ t: 1000, x: 3, y: 0, z: 0 }, { t: 3000, x: 3, y: 0, z: 10 },
        { t: 5000, x: 3, y: 0, z: 10 }] };
    return prepare({ seed: 1, cues: [], tracks: [track], shots: [] }, { boundaryM: 64, stands: [] }).tracks.COVER;
}

describe("a figure on its track", () => {
    test("is where the track is while it keeps a steady pace, and before and after", async () => {
        const { eased, along } = await reading;
        const track = await runner();
        [0, 500, 1500, 2000, 2700, 3500, 6000].forEach((t) => {
            const at = eased(track, t);
            const told = along(track, t);
            assert.ok(Math.hypot(at.x - told.x, at.z - told.z) < 1e-9, "at " + t);
            assert.ok(Math.abs(at.gone - told.gone) < 1e-9, "how far at " + t);
        });
    });

    test("sets off before the track does and pulls up after it, without a jump in its pace", async () => {
        const { eased } = await reading;
        const track = await runner();
        assert.ok(eased(track, 950).z > 0);
        assert.ok(eased(track, 3050).z < 10);
        assert.ok(eased(track, 1000).z < .3, "hardly gone as the track sets off");
        assert.ok(eased(track, 3000).z > 9.7, "nearly there as the track stops");
        let pace = 0;
        for (let t = 500; t < 5000; t += 10) {
            const now = (eased(track, t + 10).z - eased(track, t).z) * 100;
            assert.ok(now >= -1e-9 && now <= 5 + 1e-9, "never backwards, nor faster than the track, at " + t);
            assert.ok(Math.abs(now - pace) < .2, "no jump at " + t);
            pace = now;
        }
    });

    test("moves as fast as it's said to be moving", async () => {
        const { eased, moving } = await reading;
        const track = await runner();
        [900, 1000, 1100, 2000, 2950, 3100].forEach((t) => {
            const pace = (eased(track, t + 1).z - eased(track, t - 1).z) * 500;
            assert.ok(Math.abs(pace - moving(track, t).speed) < .02, "at " + t);
        });
    });
});

describe("how far a figure's move goes", () => {
    async function moveAt(keyframes, t) {
        const { prepare, moveOf } = await reading;
        const track = { actor: "COVER", keyframes };
        const playing = prepare({ seed: 1, cues: [], tracks: [track], shots: [] }, { boundaryM: 64, stands: [] });
        return moveOf(playing.tracks.COVER, t);
    }

    const STEP = [{ t: 0, x: 0, y: 0, z: 0 }, { t: 1000, x: 0, y: 0, z: 0 }, { t: 1400, x: .8, y: 0, z: 0 },
        { t: 3000, x: .8, y: 0, z: 0 }];
    const RUN = [{ t: 0, x: 0, y: 0, z: 0 }, { t: 1000, x: 0, y: 0, z: 0 }, { t: 3000, x: 0, y: 0, z: 12 },
        { t: 5000, x: 0, y: 0, z: 12 }];

    test("is the length of the stretch of the track it's on", async () => {
        assert.ok(Math.abs(await moveAt(STEP, 1200) - .8) < 1e-9);
        assert.ok(Math.abs(await moveAt(RUN, 2000) - 12) < 1e-9);
    });

    test("is nothing while the figure stands", async () => {
        assert.equal(await moveAt(STEP, 500), 0);
        assert.equal(await moveAt(RUN, 4000), 0);
    });

    test("comes and goes by degrees as the figure sets off and pulls up", async () => {
        let last = await moveAt(RUN, 800);
        for (let t = 810; t <= 1200; t += 10) {
            const now = await moveAt(RUN, t);
            assert.ok(now >= last && now - last < .5, `${last} to ${now} at ${t}`);
            last = now;
        }
        assert.ok(Math.abs(last - 12) < 1e-9);
    });
});

// A batter's track through these places, [t, z] each, and the ball out on the leg side
async function batting(places) {
    const { prepare } = await reading;
    const ball = { actor: "ball", keyframes: [{ t: 0, x: 0, y: 1, z: 0 }, { t: 1, x: -40, y: 0, z: 0 }] };
    const striker = { actor: "striker", keyframes: places.map(([t, z]) => ({ t, x: 0, y: 0, z })) };
    return prepare({ seed: 1, cues: [], tracks: [ball, striker], shots: [] }, { boundaryM: 64, stands: [] });
}

describe("batters running between the wickets", () => {
    const TWO = [[1000, 8.5], [4000, -8.5], [4200, -8.5], [7200, 8.5]];

    test("turn round at the crease by degrees, facing the ball as they do", async () => {
        const { betweenTheWickets } = await reading;
        const { turn } = await import(pathToFileURL(path.join(__dirname,
                "../../main/resources/static/moments3d/sums.js")));
        const play = await batting(TWO);
        const facing = (t) => betweenTheWickets(play, play.tracks.striker, t, Math.PI / 2).facing;
        assert.ok(Math.abs(Math.cos(facing(2500)) + 1) < 1e-9, "towards the bowler");
        assert.ok(Math.abs(Math.cos(facing(6000)) - 1) < 1e-9, "and back");
        assert.ok(Math.sin(facing(4100)) < -.9, "the ball is on the -x side");
        for (let t = 500; t < 9000; t += 16) {
            const by = turn(facing(t), facing(t + 16));
            assert.ok(Math.abs(by) < .2, `turns ${by} at ${t}`);
        }
    });

    test("face as they stood before they ran, and again once they have run", async () => {
        const { betweenTheWickets } = await reading;
        const play = await batting(TWO);
        for (const t of [0, 8500]) {
            const { facing, turning } = betweenTheWickets(play, play.tracks.striker, t, 1);
            assert.ok(Math.abs(Math.cos(facing - 1) - 1) < 1e-9);
            assert.equal(turning, 0);
        }
    });

    test("take strides as long as their pace has them, and none while they stand", async () => {
        const { along, eased, strideAt } = await reading;
        const play = await batting([[0, 0], [1000, 5.5], [2000, 5.5], [3000, 6.9]]);
        const strides = (t) => along(play.tracks.striker, t).strides;
        assert.ok(Math.abs(strides(1000) - 5.5 / 2.5) < 1e-9);
        assert.equal(strides(2000), strides(1000));
        assert.ok(Math.abs(strides(3000) - strides(2000) - 1) < 1e-9, "a walker's stride");
        assert.ok(strideAt(3.5) > 1.4 && strideAt(3.5) < 2.5);
        assert.ok(Math.abs(eased(play.tracks.striker, 500).strides - strides(500)) < 1e-9);
    });
});
