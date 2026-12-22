const { describe, test } = require("node:test");
const assert = require("node:assert/strict");
const { load } = require("./load");
const { fakePage } = require("./fakeQuery");

// An auto-play run on a page with its controls set as given, and timers that move only when a test says so
function setUp({ mode = "3", captain = false, batting = true, wickets = 0 } = {}) {
    const page = fakePage();
    let now = 0;
    let nextId = 1;
    const timers = new Map();
    const context = load("playOvers.js", {
        $: page.$,
        setTimeout: (fn, delay) => {
            timers.set(nextId, { fn, at: now + delay });
            return nextId++;
        },
        clearTimeout: (id) => timers.delete(id)
    });
    page.add("select", "playMode", page.document, { value: mode });
    page.add("input", "playCaptain", page.document, { checked: captain, attributes: { type: "checkbox" } });
    page.element("wickets").textContent = String(wickets);
    if (!batting) {
        page.$("#batting").remove();
    }
    const calls = [];
    const record = (name) => (...args) => calls.push([name, ...args]);
    const run = context.createOverRun({
        bowlFirst: record("bowlFirst"),
        bowlNext: record("bowlNext"),
        captain: record("captain"),
        resume: record("resume"),
        pause: (atBreak) => atBreak ? 5000 : 1000,
        changed: () => {},
        announce: record("announce")
    });
    run.start();

    return {
        page,
        run,
        calls: (name) => calls.filter((c) => c[0] === name).map((c) => c.slice(1)),
        status: () => page.element("playStatus").classes.has("hidden") ? "" : page.element("playStatus").textContent,
        button: () => page.element("playOvers").textContent,
        hint: () => page.element("playHint").textContent,
        click: () => page.$("#playOvers").trigger("click"),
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

describe("the line under the controls", () => {
    test("says a batting run stops for wickets and reviews and plays through breaks", () => {
        assert.equal(setUp().hint(), "Stops for a wicket or review. Plays on through breaks.");
    });

    test("says the captain sends in batters when left to", () => {
        assert.equal(setUp({ captain: true }).hint(),
            "Your captain sends in batters and decides reviews. Plays on through breaks.");
    });

    test("says the captain picks bowlers when bowling", () => {
        assert.equal(setUp({ captain: true, batting: false }).hint(),
            "Your captain decides reviews. Plays on through breaks. Your captain picks bowlers after the first over.");
    });

    test("says a run until a wicket still stops at one", () => {
        assert.equal(setUp({ mode: "wicket", captain: true }).hint(),
            "Stops at a wicket; your captain decides reviews. Plays on through breaks.");
        assert.equal(setUp({ mode: "wicket" }).hint(), "Stops at a wicket or review. Plays on through breaks.");
    });

    test("follows a change of stretch", () => {
        const { page, hint } = setUp();
        page.element("playMode").value = "break";
        page.$("#playMode").trigger("change");
        assert.equal(hint(), "Stops for a wicket or review. Stops at the break.");
    });
});

describe("a run of overs", () => {
    test("asks for the first over when started", () => {
        const { run, calls, status, button, click } = setUp();
        click();
        assert.equal(calls("bowlFirst").length, 1);
        assert.equal(status(), "Playing over 1 of 3");
        assert.equal(button(), "Stop");
        assert.ok(run.active());
    });

    test("asks for the next over after a pause", () => {
        const { run, calls, status, click, tick } = setUp();
        click();
        const state = { wickets: 0 };
        run.overShown(state);
        tick(999);
        assert.equal(calls("bowlNext").length, 0);
        tick(1);
        assert.deepEqual(calls("bowlNext"), [[state]]);
        assert.equal(status(), "Playing over 2 of 3");
    });

    test("ends when it has played the overs asked for", () => {
        const { run, calls, status, button, click, tick } = setUp({ mode: "2" });
        click();
        run.overShown({ wickets: 0 });
        tick(1000);
        run.overShown({ wickets: 0 });
        assert.equal(status(), "Played 2 overs");
        assert.deepEqual(calls("announce"), [["Played 2 overs."]]);
        assert.equal(button(), "Start");
        assert.ok(!run.active());
    });

    test("pays no heed to a reply while it waits", () => {
        const { run, calls, click, tick } = setUp();
        click();
        run.overShown({ wickets: 0 });
        run.overShown({ wickets: 0 });
        tick(1000);
        assert.equal(calls("bowlNext").length, 1);
    });

    test("pays no heed to a reply when there's no run", () => {
        const { run, status } = setUp();
        run.overShown({ wickets: 5 });
        assert.equal(status(), "");
    });

    test("names the stretch when it isn't a number of overs", () => {
        const { status, click } = setUp({ mode: "expensive" });
        click();
        assert.equal(status(), "Playing over 1, until an expensive over");
    });
});

describe("stopping a run", () => {
    test("stops at a wicket the user's side has to answer", () => {
        const { run, status, click } = setUp({ wickets: 2 });
        click();
        run.overShown({ wickets: 3 });
        assert.equal(status(), "Stopped after 1 of 3 overs: a wicket fell");
    });

    test("plays on through a wicket the captain answers", () => {
        const { run, calls, click, tick } = setUp({ captain: true });
        click();
        run.overShown({ wickets: 1 });
        tick(1000);
        assert.equal(calls("bowlNext").length, 1);
    });

    test("stops at a wicket when that's the stretch, even with the captain", () => {
        const { run, status, click } = setUp({ mode: "wicket", captain: true });
        click();
        run.overShown({ wickets: 1 });
        assert.equal(status(), "Stopped after 1 over: a wicket fell");
    });

    test("stops at a break when that's the stretch", () => {
        const { run, status, click } = setUp({ mode: "break" });
        click();
        run.overShown({ wickets: 0, intervalTitle: "Lunch" });
        assert.equal(status(), "Stopped after 1 over: lunch");
    });

    test("stops after an expensive over when that's the stretch", () => {
        const { run, status, click } = setUp({ mode: "expensive" });
        click();
        run.overShown({ wickets: 0, controls: { expensiveOver: "18 came off it" } });
        assert.equal(status(), "Stopped after 1 over: 18 came off it");
    });

    test("stops at a bowling change when that's the stretch", () => {
        const { run, status, click } = setUp({ mode: "change" });
        click();
        run.overShown({ wickets: 0, controls: { bowlingChange: "Bowling change: JM Anderson replaces SCJ Broad" } });
        assert.equal(status(), "Stopped after 1 over: bowling change: JM Anderson replaces SCJ Broad");
    });

    test("stops when the new ball falls due, whatever the stretch", () => {
        for (const [mode, played] of [["3", "1 of 3 overs"], ["wicket", "1 over"], ["break", "1 over"],
            ["change", "1 over"], ["expensive", "1 over"]]) {
            const { page, run, status, click } = setUp({ mode, batting: false });
            page.element("newBall").classes.add("hidden");
            click();
            run.overShown({ wickets: 0, controls: { newBall: { age: 80, advice: "Take it." } } });
            assert.equal(status(), "Stopped after " + played + ": the new ball is due", mode);
        }
    });

    test("bowls on without a new ball that was on offer when it started", () => {
        const { page, run, calls, click, tick } = setUp({ batting: false });
        page.element("newBall").classes.delete("hidden");
        click();
        run.overShown({ wickets: 0, controls: { newBall: { age: 84, advice: "Keep it." } } });
        tick(1000);
        assert.equal(calls("bowlNext").length, 1);
    });

    test("stops for a new ball that falls due again after one is taken", () => {
        const { page, run, status, click, tick } = setUp({ mode: "wicket", batting: false });
        page.element("newBall").classes.add("hidden");
        click();
        run.overShown({ wickets: 0, controls: {} });
        tick(1000);
        run.overShown({ wickets: 0, controls: { newBall: { age: 80, advice: "Take it." } } });
        assert.equal(status(), "Stopped after 2 overs: the new ball is due");
    });

    test("keeps the capitals of a reason that starts with a player's name", () => {
        for (const name of ["JM Anderson", "John Smith"]) {
            const { run, status, click } = setUp({ mode: "change" });
            click();
            run.overShown({ wickets: 0, controls: { bowlingChange: name + " comes on" } });
            assert.equal(status(), "Stopped after 1 over: " + name + " comes on");
        }
    });

    test("lowers the first word of a stoppage", () => {
        const { run, status, click } = setUp({ mode: "break" });
        click();
        run.overShown({ wickets: 0, intervalTitle: "Bad light stopped play" });
        assert.equal(status(), "Stopped after 1 over: bad light stopped play");
    });

    test("sees the over under way through when the user stops it", () => {
        const { run, status, click, calls } = setUp();
        click();
        click();
        assert.equal(status(), "Stopping when this over is done");
        run.overShown({ wickets: 0 });
        assert.equal(status(), "Stopped after 1 of 3 overs: you stopped play");
        assert.equal(calls("bowlNext").length, 0);
    });

    test("stops at once between overs", () => {
        const { run, status, click, calls, tick } = setUp();
        click();
        run.overShown({ wickets: 0 });
        run.stop();
        tick(1000);
        assert.equal(status(), "Stopped after 1 of 3 overs: you stopped play");
        assert.equal(calls("bowlNext").length, 0);
    });

    test("tells the user when an over is refused", () => {
        const { run, status, click } = setUp();
        click();
        run.overShown({ error: true });
        assert.equal(status(), "Stopped after 0 of 3 overs: the over couldn't be bowled");
    });

    test("gives up without a word when cancelled", () => {
        const { run, status, calls, click } = setUp();
        click();
        run.cancel();
        assert.equal(status(), "");
        assert.deepEqual(calls("announce"), []);
        assert.ok(!run.active());
    });
});

describe("breaks", () => {
    test("play on after a longer pause, taking the break away", () => {
        const { run, calls, status, click, tick } = setUp();
        click();
        run.overShown({ wickets: 0, intervalTitle: "Tea" });
        assert.equal(status(), "Tea. Play goes on shortly");
        tick(4999);
        assert.equal(calls("resume").length, 0);
        tick(1);
        assert.equal(calls("resume").length, 1);
        assert.equal(calls("bowlNext").length, 1);
        assert.equal(status(), "Playing over 2 of 3");
    });
});

describe("decisions play waits on", () => {
    test("are left to the captain when the user has said so", () => {
        const { run, calls, status, click, tick } = setUp({ captain: true });
        click();
        const state = { wickets: 1, needsBatter: true };
        assert.ok(run.captainDecides(state));
        run.overShown(state);
        assert.equal(status(), "Your captain is choosing the next batter");
        tick(1000);
        assert.equal(calls("captain").length, 1);
    });

    test("count the over only once it's finished", () => {
        const { run, status, click, tick } = setUp({ mode: "2", captain: true });
        click();
        run.overShown({ wickets: 1, needsBatter: true });
        tick(1000);
        run.overShown({ wickets: 1 });
        tick(1000);
        assert.equal(status(), "Playing over 2 of 2");
    });

    test("name a concussion replacement and a review", () => {
        const replacing = setUp({ captain: true });
        replacing.click();
        replacing.run.overShown({ wickets: 0, needsBatter: true, replacement: true });
        assert.equal(replacing.status(), "Your captain is choosing a concussion replacement");

        const reviewing = setUp({ captain: true });
        reviewing.click();
        reviewing.run.overShown({ wickets: 0, reviews: { decision: {} } });
        assert.equal(reviewing.status(), "Your captain is deciding whether to review");
    });

    test("stop the run when the user would rather make them", () => {
        const batter = setUp();
        batter.click();
        assert.ok(!batter.run.captainDecides({ needsBatter: true }));
        batter.run.overShown({ wickets: 1, needsBatter: true });
        assert.equal(batter.status(), "Stopped after 0 of 3 overs: a wicket fell");

        const review = setUp();
        review.click();
        review.run.overShown({ wickets: 0, reviews: { decision: {} } });
        assert.equal(review.status(), "Stopped after 0 of 3 overs: there's a decision to review");
    });

    test("leave the next batter to the user in a run until a wicket, but not a review", () => {
        const { run, click } = setUp({ mode: "wicket", captain: true });
        click();
        assert.ok(!run.captainDecides({ needsBatter: true }));
        assert.ok(run.captainDecides({ reviews: { decision: {} } }));
    });

    test("stop the run when the captain can't decide", () => {
        const { run, status, click, tick } = setUp({ captain: true });
        click();
        run.overShown({ wickets: 1, needsBatter: true });
        tick(1000);
        run.overShown({ error: true });
        assert.equal(status(), "Stopped after 0 of 3 overs: your captain couldn't decide");
    });

    test("aren't left to the captain once the user has stopped the run", () => {
        const { run, status, click } = setUp({ captain: true });
        click();
        run.stop();
        assert.ok(!run.captainDecides({ needsBatter: true }));
        run.overShown({ wickets: 1, needsBatter: true });
        assert.equal(status(), "Stopped after 0 of 3 overs: you stopped play");
    });
});
