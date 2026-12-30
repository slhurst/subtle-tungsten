const { describe, test } = require("node:test");
const assert = require("node:assert/strict");
const path = require("node:path");
const { pathToFileURL } = require("node:url");

// How the 3D stage reads a script: when a match's crowd is on its feet. The stage's parts are modules, and this one
// needs no three.js, so it's imported as it is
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
