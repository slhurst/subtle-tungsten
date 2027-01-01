// The 3D stage's sums (static/moments3d/sums.js) that turn a bat as one thing, which need no picture. It's an ES module,
// so it's imported, where the other scripts are loaded into a context
const { describe, test, before } = require("node:test");
const assert = require("node:assert/strict");
const path = require("node:path");
const { pathToFileURL } = require("node:url");

let sums;

before(async function () {
    sums = await import(pathToFileURL(path.join(__dirname, "../../main/resources/static/moments3d/sums.js")));
});

function near(actual, expected) {
    actual.forEach(function (value, i) {
        assert.ok(Math.abs(value - expected[i]) < 1e-9, `${actual} isn't ${expected}`);
    });
}

const DOWN = [0, -1, 0];
const BOWLER = [1, 0, 0];
const UP = [0, 1, 0];
const KEEPER = [-1, 0, 0];
const OFF = [0, 0, 1];
const LEG = [0, 0, -1];

describe("turning a vector", () => {
    test("goes round the axis the way a right hand's fingers curl", () => {
        near(sums.turned3(DOWN, OFF, Math.PI / 2), BOWLER);
        near(sums.turned3(OFF, UP, Math.PI / 2), BOWLER);
    });

    test("leaves the axis where it is", () => {
        near(sums.turned3(UP, UP, 1.3), UP);
    });
});

describe("the turn between two bats", () => {
    // A bat hanging down with its face to the bowler, and one swung up to point at the bowler with its face to the sky
    test("is about the one axis that takes both the blade and the face", () => {
        const turn = sums.turnBetween(DOWN, BOWLER, BOWLER, UP);
        near(turn.axis, OFF);
        assert.ok(Math.abs(turn.angle - Math.PI / 2) < 1e-9);
    });

    test("carries each direction to where the other bat has it", () => {
        const from = sums.unit3([-.33, -.94, .04]);
        const face = sums.square3(BOWLER, from);
        const to = sums.unit3([.55, .05, .83]);
        const toFace = sums.square3([.83, 0, -.55], to);
        const turn = sums.turnBetween(from, face, to, toFace);
        near(sums.turned3(from, turn.axis, turn.angle), to);
        near(sums.turned3(face, turn.axis, turn.angle), toFace);
    });

    test("is the short way round", () => {
        // Three quarters of a turn one way is a quarter the other
        const turn = sums.turnBetween(DOWN, BOWLER, KEEPER, DOWN);
        near(turn.axis, LEG);
        assert.ok(Math.abs(turn.angle - Math.PI / 2) < 1e-9);
    });

    test("is no turn at all between two bats held alike", () => {
        assert.equal(sums.turnBetween(DOWN, BOWLER, DOWN, BOWLER).angle, 0);
    });

    test("is half a turn about the blade for a bat turned back to front", () => {
        const turn = sums.turnBetween(DOWN, BOWLER, DOWN, KEEPER);
        assert.equal(turn.angle, Math.PI);
        near(sums.turned3(BOWLER, turn.axis, turn.angle), KEEPER);
        near(sums.turned3(DOWN, turn.axis, turn.angle), DOWN);
    });

    test("is half a turn for a bat swung from straight down to straight up", () => {
        const turn = sums.turnBetween(DOWN, BOWLER, UP, KEEPER);
        assert.equal(turn.angle, Math.PI);
        near(sums.turned3(DOWN, turn.axis, turn.angle), UP);
        near(sums.turned3(BOWLER, turn.axis, turn.angle), KEEPER);
    });
});

describe("squaring a direction to another", () => {
    test("takes out what lies along it", () => {
        near(sums.square3([1, 1, 0], UP), BOWLER);
    });

    test("gives what it's told to when there's nothing left", () => {
        assert.deepEqual(sums.square3(UP, UP, OFF), OFF);
    });
});
