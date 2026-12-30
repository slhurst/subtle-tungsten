const { describe, test } = require("node:test");
const assert = require("node:assert/strict");
const { load, plain } = require("./load");

// The sounds of play, over a page that has only its events. What is played is noted by name
function setUp() {
    const handlers = {};
    const played = [];
    const nothing = new Proxy(function () {
    }, { get: (target, name) => name === Symbol.toPrimitive ? () => "" : () => nothing, apply: () => nothing });
    const document = {};
    const $ = (of) => of === document ? { on: (event, handler) => handlers[event] = handler } : nothing;
    load("atmosphere.js", {
        $, document, setTimeout: () => 0, clearTimeout() {
        },
        createSound: () => ({ play: (name) => played.push(name) }),
        drawGround() {
        },
        ballKind: (ball) => ball.wicket ? "wicket" : { 4: "four", 6: "six" }[ball.symbol] || "other"
    });
    return {
        cue(ball, kind, settles = false, detail = null) {
            handlers.momentCue({}, ball, { kind, detail }, settles);
        },
        show(...balls) {
            handlers.ballsShown({}, balls, 0, balls.length);
        },
        heard: () => plain(played.splice(0))
    };
}

const SIX = { symbol: "6", shot: {}, moment: { kind: "SIX", weight: 50 } };
const BOWLED = { symbol: "W", wicket: true, dismissal: "b Jones", moment: { kind: "WICKET", weight: 50 } };

describe("a ball watched in 3D", () => {
    test("is heard cue by cue, and not again when it's shown", () => {
        const page = setUp();
        page.cue(SIX, "RELEASE");
        assert.deepEqual(page.heard(), []);
        page.cue(SIX, "BAT", false, "LOFT");
        assert.deepEqual(page.heard(), ["bat"]);
        page.cue(SIX, "ROPE", true);
        assert.deepEqual(page.heard(), ["roar"]);
        page.show(SIX);
        assert.deepEqual(page.heard(), []);
    });

    test("has no knock of the bat when it's left or missed, and the stumps once", () => {
        const page = setUp();
        page.cue(BOWLED, "BAT", false, "MISS");
        page.cue(BOWLED, "BAT", false, "LEAVE");
        page.cue(BOWLED, "BAT", false, "PADDED");
        assert.deepEqual(page.heard(), []);
        page.cue(BOWLED, "STUMPS", true);
        page.cue(BOWLED, "CELEBRATE");
        page.show(BOWLED);
        assert.deepEqual(page.heard(), ["stumps", "groan"]);
    });

    test("says nothing of a review's result before its verdict", () => {
        const reviewed = (wicket) => ({ symbol: wicket ? "W" : "0", wicket, shot: {},
            moment: { kind: "REVIEW", weight: 50 } });
        for (const [out, sounds] of [[true, ["groan"]], [false, []]]) {
            const page = setUp();
            page.cue(reviewed(out), "APPEAL");
            page.cue(reviewed(out), "FINGER");
            assert.deepEqual(page.heard(), ["appeal"]);
            page.cue(reviewed(out), "VERDICT", true);
            assert.deepEqual(page.heard(), sounds);
        }
    });

    test("is applauded for a milestone and roared for a win", () => {
        const page = setUp();
        const hundred = { symbol: "4", shot: {}, moment: { kind: "MILESTONE", weight: 80 } };
        page.cue(hundred, "ROPE", true);
        page.cue(hundred, "CELEBRATE", false, "MILESTONE");
        assert.deepEqual(page.heard(), ["cheer", "applause"]);
        page.cue({ symbol: "2", shot: {}, moment: { kind: "RESULT", weight: 100 } }, "CELEBRATE", true, "WIN");
        assert.deepEqual(page.heard(), ["roar"]);
    });

    test("has its one sound when it's skipped before its result", () => {
        const page = setUp();
        page.cue(SIX, "RELEASE");
        page.show(SIX);
        assert.deepEqual(page.heard(), ["six"]);
    });
});

test("a ball that isn't watched has one sound, and the next after one that was has its own", () => {
    const page = setUp();
    page.show(BOWLED);
    page.show({ symbol: "1", shot: {} });
    page.show({ symbol: "1wd", shot: {} });
    assert.deepEqual(page.heard(), ["wicket", "bat"]);
    page.cue(SIX, "ROPE", true);
    page.show(SIX);
    page.show({ symbol: "1", shot: {} });
    assert.deepEqual(page.heard(), ["roar", "bat"]);
});
