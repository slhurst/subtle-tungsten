const { describe, test } = require("node:test");
const assert = require("node:assert/strict");
const { load, plain } = require("./load");
const { fakePage } = require("./fakeQuery");

function setUp() {
    const page = fakePage();
    const context = load("insight.js", {
        $: page.$,
        document: { createElementNS: (_, tag) => new page.Element(tag) }
    });
    const text = (id) => page.element(id).textContent;
    const hidden = (id) => page.element(id).classes.has("hidden");
    return { context, page, text, hidden };
}

const point = (balls, runs, wickets = 0, overWickets = 0) => ({ balls, runs, wickets, overWickets });

function innings(team, overrides = {}) {
    return { team, opponents: false, secondInnings: false, points: [point(6, 8)], ...overrides };
}

const conditions = {
    phase: "Powerplay", phaseDetail: "Two fielders out", pitch: "Green", pitchDetail: "Seaming",
    ball: "New", ballDetail: "Swinging", weather: "Overcast", weatherDetail: "Humid",
    ground: "Lord's", groundDetail: "Slope"
};

describe("the partnership", () => {
    test("shows each batter's share and the extras", () => {
        const { context, text } = setUp();
        context.renderPartnership({
            runs: 30, balls: 1,
            batters: [{ name: "Amla", runs: 20, balls: 15 }, { name: "Kallis", runs: 7, balls: 9 }]
        });
        assert.equal(text("partnershipTotal"), "30 runs from 1 ball");
        assert.equal(text("partnershipShares"), "Amla 20 (15) · Kallis 7 (9) · extras 3");
    });

    test("leaves out extras when there are none", () => {
        const { context, text } = setUp();
        context.renderPartnership({ runs: 1, balls: 2, batters: [{ name: "Amla", runs: 1, balls: 2 }] });
        assert.equal(text("partnershipShares"), "Amla 1 (2)");
    });

    test("waits for the new batter after a wicket", () => {
        const { context, text } = setUp();
        context.renderPartnership(null);
        assert.equal(text("partnershipTotal"), "Waiting for the new batter");
        assert.equal(text("partnershipShares"), "");
    });
});

describe("the conditions", () => {
    test("shows the phase when there is one", () => {
        const { context, text, hidden } = setUp();
        context.renderConditions(conditions);
        assert.equal(text("phaseName"), "Powerplay");
        assert.equal(text("groundName"), "Lord's");
        assert.equal(hidden("phaseName"), false);
    });

    test("hides the phase in a Test", () => {
        const { context, hidden } = setUp();
        context.renderConditions({ ...conditions, phase: null, phaseDetail: null });
        assert.equal(hidden("phaseName"), true);
        assert.equal(hidden("phaseDetail"), true);
    });

    test("tells the wind when there is one, and says nothing of a calm", () => {
        const { context, text, hidden } = setUp();
        context.renderConditions({ ...conditions, wind: "Breeze", windDetail: "Across" });
        assert.equal(text("windName"), "Breeze");
        assert.equal(text("windDetail"), "Across");
        assert.equal(hidden("windName"), false);
        context.renderConditions(conditions);
        assert.equal(hidden("windName"), true);
        assert.equal(hidden("windDetail"), true);
    });
});

describe("the last overs", () => {
    test("are totalled and listed latest first", () => {
        const { context, page, text } = setUp();
        context.renderRecentOvers([
            { over: 1, bowler: "Steyn", runs: 4, wickets: 0, finished: true, balls: ["4", "0"] },
            { over: 2, bowler: "Morkel", runs: 1, wickets: 1, finished: false, balls: ["1", "W"] }
        ]);
        assert.equal(text("recentTotal"), "2 overs: 5 runs, 1 wicket");
        const rows = page.element("recentRows").elements();
        assert.equal(rows[0].elements()[0].textContent, "Over 2 (so far), Morkel");
        assert.equal(rows[1].elements()[0].textContent, "Over 1, Steyn");
        const marks = (row) => row.elements()[2].elements().map((e) => [...e.classes].join(" "));
        assert.deepEqual(marks(rows[0]), ["", "wicket"]);
        assert.deepEqual(marks(rows[1]), ["boundary", ""]);
    });

    test("are hidden before a ball is bowled", () => {
        const { context, hidden } = setUp();
        context.renderRecentOvers([]);
        assert.equal(hidden("recentOvers"), true);
    });
});

describe("the fall of wickets", () => {
    test("has a row for each wicket", () => {
        const { context, page, hidden } = setUp();
        context.renderFallOfWickets([{ score: 12, wicket: 1, batter: "Amla", overs: "2.3", partnership: 12 }]);
        const row = page.element("wicketRows").elements()[0];
        assert.deepEqual(row.elements().map((e) => e.textContent), ["12/1", "Amla", "2.3", "12"]);
        assert.equal(hidden("noWickets"), true);
        assert.equal(hidden("fallOfWickets"), false);
    });

    test("says there are none before the first", () => {
        const { context, hidden } = setUp();
        context.renderFallOfWickets([]);
        assert.equal(hidden("noWickets"), false);
        assert.equal(hidden("fallOfWickets"), true);
    });
});

describe("rendering the insight", () => {
    test("does nothing without any", () => {
        const { context, text } = setUp();
        context.renderInsight(null);
        assert.equal(text("partnershipTotal"), "");
    });

    test("shows the panel", () => {
        const { context, page, hidden } = setUp();
        page.element("insight").classes.add("hidden");
        context.renderInsight({ partnership: null, conditions, recentOvers: [], fallOfWickets: [], inningses: [] });
        assert.equal(hidden("insight"), false);
    });
});

describe("the charts", () => {
    test("steps the axis by a round number", () => {
        const { context } = setUp();
        const steps = [[20, 4], [50, 4], [187, 4], [450, 4], [50, 8], [2, 4]]
            .map(([max, count]) => context.tickStep(max, count));
        assert.deepEqual(steps, [5, 20, 50, 200, 10, 1]);
    });

    // latestInsight is set by rendering, as on the page
    function series(chart, inningses) {
        const { context } = setUp();
        context.renderInsight({ partnership: null, conditions, recentOvers: [], fallOfWickets: [], inningses });
        return context.chartSeries(context.CHARTS[chart]);
    }

    test("starts the worm from nothing", () => {
        assert.deepEqual(plain(series("worm", [innings("England")])[0].points), [point(0, 0), point(6, 8)]);
    });

    test("has no run rate before a ball is bowled", () => {
        const [line] = series("rate", [innings("England", { points: [point(0, 0), point(6, 8)] })]);
        assert.deepEqual(plain(line.points), [point(6, 8)]);
        assert.equal(line.overs.length, 2);
    });

    test("tells the sides apart and dashes a second innings", () => {
        const lines = series("worm", [innings("England"), innings("India", { opponents: true }),
            innings("England", { secondInnings: true })]);
        assert.deepEqual(plain(lines.map((l) => [l.name, l.cls])), [
            ["England, 1st inns", "series-you"],
            ["India, 1st inns", "series-them"],
            ["England, 2nd inns", "series-you series-second"]
        ]);
    });

    test("names an innings by its side alone when no side bats twice", () => {
        assert.equal(series("worm", [innings("England")])[0].name, "England");
    });

    test("reads the score off the worm and the runs an over off the rate", () => {
        const { context } = setUp();
        assert.equal(context.CHARTS.worm.text(point(12, 15, 2)), "15/2");
        assert.equal(context.CHARTS.rate.text(point(12, 15)), "7.50");
    });

    test("gives the hundred's run rate per five balls", () => {
        const { context } = setUp();
        context.renderInsight({ partnership: null, conditions, recentOvers: [], fallOfWickets: [], inningses: [],
            ballsPerOver: 5 });
        assert.equal(context.CHARTS.rate.text(point(10, 15)), "7.50");
    });
});
