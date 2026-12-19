const { describe, test } = require("node:test");
const assert = require("node:assert/strict");
const { load, plain } = require("./load");
const { fakePage } = require("./fakeQuery");

// The chart of chances on a page as partials/winChance.mustache lays it out, with the server's replies held until a
// test gives them. width: the panel's, which is none when it's out of sight
function setUp({ width = 600, plotWidth = 0, present = true } = {}) {
    const page = fakePage();
    const requests = [];
    const observers = [];
    page.$.getJSON = (url, data) => {
        const request = {
            url, data,
            done(fn) {
                this.onDone = fn;
                return this;
            },
            always(fn) {
                this.onAlways = fn;
                return this;
            }
        };
        requests.push(request);
        return request;
    };
    const window = {};
    load("winChance.js", {
        $: page.$,
        document: page.document,
        window,
        ResizeObserver: class {
            constructor(callback) {
                this.callback = callback;
                observers.push(this);
            }

            observe(target) {
                this.target = target;
            }
        }
    });
    if (present) {
        const tab = page.add("div", "insightTab");
        const panel = page.add("div", "winChance", tab, {
            width, classes: ["chart", "hidden"], attributes: { "data-match-id": "42" } });
        page.add("p", null, panel, { classes: ["chart-readout"] });
        page.add("ul", null, panel, { classes: ["chart-legend"] });
        page.add("div", null, panel, { classes: ["chart-table"] });
        page.add("div", null, panel, { classes: ["chart-plot"], clientWidth: plotWidth });
        page.add("span", null, page.add("p", "turningPoint", page.document, { classes: ["hidden"] }));
    } else {
        page.$("#winChance").remove();
    }
    page.ready();

    const part = (cls) => page.$("." + cls)[0];
    return {
        page,
        requests,
        refresh: () => window.winChance.refresh(),
        respond(report, request = requests[requests.length - 1]) {
            request.onDone(report);
            request.onAlways();
        },
        resize: (to) => observers[0].callback([{ contentRect: { width: to } }]),
        observers,
        part,
        hidden: (id) => page.element(id).classes.has("hidden"),
        rows: () => page.$(".chart-table").find("tr").elements.map((tr) => tr.elements().map((cell) => cell.textContent)),
        lines: () => page.$(".chart-plot").find("polyline").elements.map((line) => line.getAttribute("points"))
    };
}

function report({ drawn = false, turningPoint = null } = {}) {
    return {
        us: "Yorkshire",
        them: "Lancashire",
        turningPoint,
        points: [
            { overs: 0, win: 50, loss: drawn ? 30 : 50, draw: drawn ? 20 : 0 },
            { overs: 10.3333, win: 100, loss: 0, draw: 0 }
        ]
    };
}

describe("asking for the chances", () => {
    test("asks for the match's", () => {
        const { refresh, requests } = setUp();
        refresh();
        assert.equal(requests.length, 1);
        assert.equal(requests[0].url, "/match/chances");
        assert.deepEqual(plain(requests[0].data), { matchId: "42" });
    });

    test("waits until the chart is in sight", () => {
        const { refresh, requests } = setUp({ width: 0 });
        refresh();
        assert.equal(requests.length, 0);
    });

    test("asks nothing of a page without the chart", () => {
        const { refresh, requests, observers } = setUp({ present: false });
        refresh();
        assert.equal(requests.length, 0);
        assert.equal(observers.length, 0);
    });

    test("asks again once, after the request under way, however often it's wanted meanwhile", () => {
        const { refresh, requests, respond } = setUp();
        refresh();
        refresh();
        refresh();
        assert.equal(requests.length, 1);
        respond(report());
        assert.equal(requests.length, 2);
        respond(report());
        assert.equal(requests.length, 2);
    });
});

describe("drawing the chances", () => {
    test("shows the chart with the latest chances", () => {
        const { refresh, respond, hidden, part } = setUp();
        refresh();
        respond(report());
        assert.ok(!hidden("winChance"));
        assert.equal(part("chart-readout").textContent, "Yorkshire 100%, Lancashire 0%");
        assert.deepEqual(part("chart-legend").elements().map((li) => li.textContent), [" Yorkshire", " Lancashire"]);
    });

    test("tabulates each point, by the over to one place", () => {
        const { refresh, respond, rows } = setUp();
        refresh();
        respond(report());
        assert.deepEqual(rows(), [
            ["Overs", "Yorkshire", "Lancashire"],
            ["0", "50%", "50%"],
            ["10.3", "100%", "0%"]
        ]);
    });

    test("includes the draw only once it's possible", () => {
        const { refresh, respond, part, rows } = setUp();
        refresh();
        respond(report({ drawn: true }));
        assert.equal(part("chart-readout").textContent, "Yorkshire 100%, Lancashire 0%, Draw 0%");
        assert.deepEqual(rows()[1], ["0", "50%", "30%", "20%"]);
    });

    test("shows the turning point when there's been one", () => {
        const { refresh, respond, hidden, page } = setUp();
        refresh();
        respond(report({ turningPoint: "Root's wicket" }));
        assert.ok(!hidden("turningPoint"));
        assert.equal(page.element("turningPoint").textContent, "Root's wicket");
        refresh();
        respond(report());
        assert.ok(hidden("turningPoint"));
        assert.equal(page.element("turningPoint").textContent, "");
    });

    test("leaves the chart hidden until there's a point to draw", () => {
        const { refresh, respond, hidden } = setUp();
        refresh();
        respond({ us: "Yorkshire", them: "Lancashire", points: [] });
        assert.ok(hidden("winChance"));
    });

    test("plots a line for each side across the overs and the percentages", () => {
        const { refresh, respond, lines } = setUp({ plotWidth: 300 });
        refresh();
        respond({ us: "Yorkshire", them: "Lancashire", points: [
            { overs: 0, win: 50, loss: 50, draw: 0 }, { overs: 10, win: 100, loss: 0, draw: 0 }] });
        assert.deepEqual(lines(), ["34,87 288,8", "34,87 288,166"]);
    });

    test("plots nothing until the plot has a width", () => {
        const { refresh, respond, lines } = setUp();
        refresh();
        respond(report());
        assert.deepEqual(lines(), []);
    });
});

describe("resizing", () => {
    test("asks for the chances when the chart is first shown", () => {
        const { resize, requests, observers, page } = setUp();
        assert.equal(observers[0].target, page.element("insightTab"));
        resize(0);
        assert.equal(requests.length, 0);
        resize(600);
        assert.equal(requests.length, 1);
    });

    test("redraws without asking again when the width changes", () => {
        const { resize, respond, requests, rows, part } = setUp();
        resize(600);
        respond(report());
        part("chart-table").childNodes = [];
        resize(400);
        assert.equal(requests.length, 1);
        assert.equal(rows().length, 3);
    });

    test("asks again when shown after being hidden", () => {
        const { resize, respond, requests } = setUp();
        resize(600);
        respond(report());
        resize(0);
        resize(600);
        assert.equal(requests.length, 2);
    });
});
