const { describe, test } = require("node:test");
const assert = require("node:assert/strict");
const { load } = require("./load");

// A replay with the browser's storage, motion preference and timers faked. Time passes only when a test says so
function setUp({ stored, reducedMotion = false, storageFails = false, holds, show } = {}) {
    let now = 0;
    let nextId = 1;
    const timers = new Map();
    const saved = new Map(stored ? [["replaySpeed", stored]] : []);
    const refuse = () => {
        throw new Error("Storage is unavailable");
    };
    const context = load("replay.js", {
        localStorage: {
            getItem: storageFails ? refuse : (key) => saved.has(key) ? saved.get(key) : null,
            setItem: storageFails ? refuse : (key, value) => saved.set(key, value)
        },
        window: { matchMedia: () => ({ matches: reducedMotion }) },
        setTimeout: (fn, delay) => {
            timers.set(nextId, { fn, at: now + delay });
            return nextId++;
        },
        clearTimeout: (id) => timers.delete(id)
    });
    const shown = [];
    let done = 0;
    const replay = context.createReplay((balls, from, to, watched) => {
        shown.push([from, to, watched]);
        return show && show(balls, from, to, watched);
    }, holds);

    return {
        context,
        replay,
        shown,
        saved,
        done: () => done,
        play: (balls, from = 0, endsInnings = false) => replay.play(balls, from, endsInnings, () => done++),
        tick(ms) {
            const end = now + ms;
            for (;;) {
                const due = [...timers].filter(([, t]) => t.at <= end).sort((a, b) => a[1].at - b[1].at)[0];
                if (!due) {
                    break;
                }
                timers.delete(due[0]);
                now = due[1].at;
                due[1].fn();
            }
            now = end;
        }
    };
}

function over(number, count) {
    return Array.from({ length: count }, (_, i) => ({ over: number, ball: i + 1 }));
}

// Lets a kept or broken promise's callbacks run
const settle = () => new Promise(setImmediate);

describe("choosing the speed", () => {
    test("is normal until the user chooses", () => {
        assert.equal(setUp().replay.speed(), "normal");
    });

    test("is instant for a user who wants less motion", () => {
        assert.equal(setUp({ reducedMotion: true }).replay.speed(), "instant");
    });

    test("is what the user chose before", () => {
        assert.equal(setUp({ stored: "slow", reducedMotion: true }).replay.speed(), "slow");
    });

    test("ignores a stored value that is not a speed", () => {
        assert.equal(setUp({ stored: "toString" }).replay.speed(), "normal");
    });

    test("is remembered", () => {
        const t = setUp();
        t.replay.setSpeed("slow");
        assert.equal(t.saved.get("replaySpeed"), "slow");
    });

    test("still applies without storage", () => {
        const t = setUp({ storageFails: true });
        t.replay.setSpeed("instant");
        assert.equal(t.replay.speed(), "instant");
    });
});

describe("what has been seen", () => {
    test("everything is new at first", () => {
        const t = setUp();
        assert.equal(t.replay.firstNew(over(1, 3)), 0);
        assert.equal(t.replay.isNew(over(1, 3)), true);
    });

    test("only the balls added to the latest over are new", () => {
        const t = setUp();
        t.replay.markSeen(over(2, 3));
        assert.equal(t.replay.isNew(over(2, 3)), false);
        assert.equal(t.replay.firstNew(over(2, 5)), 3);
        assert.equal(t.replay.firstNew(over(3, 1)), 0);
    });

    test("an earlier over is not new, and does not move back what has been seen", () => {
        const t = setUp();
        t.replay.markSeen(over(2, 3));
        t.replay.markSeen(over(1, 6));
        assert.equal(t.replay.firstNew(over(1, 6)), 6);
        assert.equal(t.replay.firstNew(over(2, 4)), 3);
    });

    test("no balls are not new", () => {
        assert.equal(setUp().replay.isNew([]), false);
    });

    test("an over with balls taken back has nothing new", () => {
        const t = setUp();
        t.replay.markSeen(over(1, 4));
        assert.equal(t.replay.firstNew(over(1, 2)), 2);
    });
});

describe("playing an over", () => {
    test("shows a ball at a time, the first straight away", () => {
        const t = setUp();
        t.play(over(1, 3));
        assert.deepEqual(t.shown, [[0, 1, true]]);
        t.tick(899);
        assert.equal(t.shown.length, 1);
        t.tick(1);
        assert.deepEqual(t.shown[1], [1, 2, true]);
        t.tick(900);
        assert.deepEqual(t.shown[2], [2, 3, true]);
        assert.equal(t.done(), 1);
        assert.equal(t.replay.active(), false);
    });

    test("starts from the first new ball and marks them all seen", () => {
        const t = setUp();
        t.play(over(1, 4), 2);
        assert.deepEqual(t.shown, [[2, 3, true]]);
        assert.equal(t.replay.isNew(over(1, 4)), false);
    });

    test("leaves the last ball of an innings up before moving on", () => {
        const t = setUp();
        t.play(over(1, 1), 0, true);
        assert.equal(t.replay.endsInnings(), true);
        t.tick(1999);
        assert.equal(t.done(), 0);
        t.tick(1);
        assert.equal(t.done(), 1);
        assert.equal(t.replay.endsInnings(), false);
    });

    test("shows the whole over at once at instant speed", () => {
        const t = setUp({ stored: "instant" });
        t.play(over(1, 6));
        assert.deepEqual(t.shown, [[0, 6, false]]);
        assert.equal(t.done(), 1);
    });

    test("still shows a ball that holds the replay up in its turn at instant speed", () => {
        const t = setUp({ stored: "instant", holds: (ball) => ball.ball === 3 });
        t.play(over(1, 6));
        t.tick(0);
        assert.deepEqual(t.shown, [[0, 2, false], [2, 3, true], [3, 6, false]]);
        assert.equal(t.done(), 1);
    });

    test("cancelling shows nothing more and never finishes", () => {
        const t = setUp();
        t.play(over(1, 3));
        t.replay.cancel();
        t.tick(10000);
        assert.equal(t.shown.length, 1);
        assert.equal(t.done(), 0);
    });

    test("skipping shows the rest at once", () => {
        const t = setUp();
        t.play(over(1, 4));
        t.replay.skip();
        assert.deepEqual(t.shown[1], [1, 4, false]);
        assert.equal(t.done(), 1);
        t.replay.skip();
        assert.equal(t.shown.length, 2);
    });

    test("skipping twice at the end of an innings moves straight on", () => {
        const t = setUp();
        t.play(over(1, 4), 0, true);
        t.replay.skip();
        assert.equal(t.done(), 0);
        t.replay.skip();
        assert.equal(t.done(), 1);
    });

    test("a change of speed takes effect on the ball being waited for", () => {
        const t = setUp();
        t.play(over(1, 3));
        t.replay.setSpeed("slow");
        t.tick(1799);
        assert.equal(t.shown.length, 1);
        t.tick(1);
        assert.equal(t.shown.length, 2);
    });
});

describe("holding up for a moment", () => {
    function held() {
        const promises = [];
        const t = setUp({
            show: (balls, from, to, watched) => watched && new Promise((keep, fail) => promises.push({ keep, fail }))
        });
        return { t, promises };
    }

    for (const [outcome, settleIt] of [["kept", (p) => p.keep()], ["broken", (p) => p.fail(new Error())]]) {
        test(`waits until the promise is ${outcome}, and then the usual time`, async () => {
            const { t, promises } = held();
            t.play(over(1, 2));
            t.tick(10000);
            assert.equal(t.replay.holding(), true);
            assert.equal(t.shown.length, 1);
            settleIt(promises[0]);
            await settle();
            assert.equal(t.replay.holding(), false);
            t.tick(900);
            assert.equal(t.shown.length, 2);
        });
    }

    test("a change of speed does not cut a held ball short", () => {
        const { t } = held();
        t.play(over(1, 2));
        t.replay.setSpeed("instant");
        t.tick(10000);
        assert.equal(t.shown.length, 1);
    });

    test("a ball let go of after skipping changes nothing", async () => {
        const { t, promises } = held();
        t.play(over(1, 3));
        t.replay.skip();
        promises[0].keep();
        await settle();
        t.tick(10000);
        assert.equal(t.shown.length, 2);
        assert.equal(t.done(), 1);
    });

    test("a ball let go of after another over has started does not hurry it", async () => {
        const { t, promises } = held();
        t.play(over(1, 2));
        t.play(over(2, 2));
        promises[0].keep();
        await settle();
        t.tick(10000);
        assert.equal(t.replay.holding(), true);
        assert.equal(t.shown.length, 2);
    });
});

describe("describing a ball", () => {
    const { context } = setUp();
    const outcomes = [
        ["0", "no run"], ["1", "1 run"], ["2", "2 runs"], ["4", "FOUR"], ["6", "SIX"],
        ["1wd", "wide"], ["3wd", "wide, 3 runs"], ["1nb", "no-ball, 1 run"], ["5nb", "no-ball, 5 runs"],
        ["1b", "1 bye"], ["4b", "4 byes"], ["2lb", "2 leg byes"], ["5p", "5 penalty runs"]
    ];
    for (const [symbol, words] of outcomes) {
        test(`${symbol} is "${words}"`, () => {
            assert.equal(context.describeOutcome({ symbol }), words);
        });
    }

    test("a wicket names who was out and how", () => {
        const wicket = { symbol: "W", wicket: true, dismissed: "HM Amla", dismissal: "b Anderson" };
        assert.equal(context.describeOutcome(wicket), "WICKET! HM Amla b Anderson");
        assert.equal(context.describeOutcome({ ...wicket, symbol: "1W", dismissal: "run out" }),
            "1 run, then WICKET! HM Amla run out");
    });

    test("overs are counted from nought", () => {
        const ball = { over: 14, ball: 4, bowler: "JM Anderson", batter: "HM Amla", symbol: "4" };
        assert.equal(context.describeBall(ball), "13.4 JM Anderson to HM Amla: FOUR");
    });
});
