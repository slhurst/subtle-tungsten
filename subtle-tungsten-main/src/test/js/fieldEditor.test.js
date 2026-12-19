const { describe, test } = require("node:test");
const assert = require("node:assert/strict");
const { load, plain } = require("./load");
const { fakePage } = require("./fakeQuery");

// Where each place is on the ground doesn't matter here, only what the restrictions count it as
const SPOTS = [
    { position: "SLIP", label: "Slip" },
    { position: "GULLY", label: "Gully" },
    { position: "FINE_LEG", label: "Fine leg", outsideCircle: true, legSide: true, behindSquareLeg: true },
    { position: "DEEP_SQUARE", label: "Deep square leg", outsideCircle: true, legSide: true, behindSquareLeg: true },
    { position: "LONG_ON", label: "Long on", outsideCircle: true },
    { position: "MID_ON", label: "Mid on", legSide: true }
];

// An editor opened on a field of a slip, a gully and a fine leg
function setUp({ limits = { outsideCircle: 2, legSide: 2, behindSquareLeg: 1 } } = {}) {
    const page = fakePage();
    const context = load("fieldEditor.js", {
        $: page.$,
        document: page.document,
        shotEnd: () => ({ x: 0, y: 0 }),
        svgElement: (name, attributes) => page.add(name, null, new page.Element("svg"), { attributes })
    });
    page.add("dialog", "fieldEditor", page.document, {
        showModal() {
            this.open = true;
        },
        close() {
            this.open = false;
        }
    });
    ["editorFrom", "editorTo"].forEach((id) => page.add("select", id));
    ["editorMove", "editorZoom", "editorReset", "editorCancel", "editorApply"].forEach((id) => page.add("button", id));
    const applied = [];
    const editor = context.createFieldEditor((positions, preset, bowler) =>
        applied.push([plain(positions), preset, bowler]));
    page.ready();
    editor.open({
        spots: SPOTS,
        limits,
        bowlers: { Archer: { field: { preset: "ATTACKING", fielders: [
            { position: "SLIP" }, { position: "GULLY" }, { position: "FINE_LEG" }] } } }
    }, "Archer");

    const dots = () => page.element("editorSpots").elements();
    const options = (id) => page.element(id).elements().map((o) => o.textContent);
    return {
        page,
        editor,
        applied,
        dots,
        options,
        dialog: page.element("fieldEditor"),
        fielders: () => dots().filter((d) => d.attributes.class.startsWith("fielder"))
            .map((d) => d.attributes["data-position"]),
        counts: () => page.element("editorCounts").elements().map((li) => li.textContent),
        text: (id) => page.element(id).textContent,
        click: (id) => page.$("#" + id).trigger("click"),
        clickSpot: (position) => page.dispatch(dots().find((d) => d.attributes["data-position"] === position), "click"),
        moveByList(from, to) {
            page.element("editorFrom").value = from;
            page.element("editorTo").value = to;
            page.$("#editorMove").trigger("click");
        }
    };
}

describe("opening the editor", () => {
    test("shows the dialog with a dot for every place, the fielders marked", () => {
        const { dialog, dots, fielders } = setUp();
        assert.ok(dialog.open);
        assert.equal(dots().length, SPOTS.length);
        assert.deepEqual(fielders(), ["SLIP", "GULLY", "FINE_LEG"]);
    });

    test("lists the fielders to move and the places to move them to", () => {
        const { options } = setUp();
        assert.deepEqual(options("editorFrom"), ["Slip", "Gully", "Fine leg"]);
        assert.deepEqual(options("editorTo"), ["Deep square leg", "Long on", "Mid on"]);
    });

    test("counts what the restrictions limit", () => {
        const { counts, page } = setUp();
        assert.deepEqual(counts(), ["Outside the circle: 1 of 2", "Leg side: 1 of 2",
            "Behind square on the leg side: 1 of 1"]);
        assert.ok(!page.element("editorApply").disabled);
    });

    test("leaves out a limit of every fielder", () => {
        const { counts } = setUp({ limits: { outsideCircle: 3, legSide: 9, behindSquareLeg: 1 } });
        assert.deepEqual(counts().slice(0, 2), ["Outside the circle: 1", "Leg side: 1"]);
    });

    test("shows the whole ground", () => {
        const { page, text } = setUp();
        assert.equal(page.element("editorGround").getAttribute("viewBox"), "0 0 200 200");
        assert.equal(text("editorZoom"), "Zoom in on close catchers");
    });
});

describe("moving a fielder", () => {
    test("from the lists", () => {
        const { fielders, moveByList, options } = setUp();
        moveByList("SLIP", "LONG_ON");
        assert.deepEqual(fielders(), ["GULLY", "FINE_LEG", "LONG_ON"]);
        assert.deepEqual(options("editorTo"), ["Slip", "Deep square leg", "Mid on"]);
    });

    test("by clicking the fielder and then the place", () => {
        const { fielders, clickSpot, text, page } = setUp();
        clickSpot("GULLY");
        assert.equal(text("editorSelected"), "Moving Gully: choose where to.");
        assert.equal(page.element("editorFrom").value, "GULLY");
        assert.match(page.element("editorSpots").elements()[1].attributes.class, /fielder-active/);
        clickSpot("MID_ON");
        assert.deepEqual(fielders(), ["SLIP", "FINE_LEG", "MID_ON"]);
        assert.equal(text("editorSelected"), "Click a fielder, then where to put them.");
    });

    test("is let go of by clicking the fielder again", () => {
        const { fielders, clickSpot, text } = setUp();
        clickSpot("GULLY");
        clickSpot("GULLY");
        assert.equal(text("editorSelected"), "Click a fielder, then where to put them.");
        clickSpot("MID_ON");
        assert.deepEqual(fielders(), ["SLIP", "GULLY", "FINE_LEG"]);
    });

    test("too many in a restricted area can't be applied", () => {
        const { counts, moveByList, page } = setUp();
        moveByList("SLIP", "DEEP_SQUARE");
        assert.equal(counts()[2], "Behind square on the leg side: 2 of 1 (too many)");
        assert.ok(page.element("editorCounts").elements()[2].classes.has("text-danger"));
        assert.ok(page.element("editorApply").disabled);
    });
});

describe("the editor's buttons", () => {
    test("zoom in on the close catchers and out again", () => {
        const { page, click, text, dots } = setUp();
        click("editorZoom");
        assert.equal(page.element("editorGround").getAttribute("viewBox"), "62 78 76 76");
        assert.equal(page.element("editorZoom").getAttribute("aria-pressed"), "true");
        assert.equal(text("editorZoom"), "Show the whole ground");
        assert.equal(dots()[0].attributes.r, "1.05");
        click("editorZoom");
        assert.equal(page.element("editorGround").getAttribute("viewBox"), "0 0 200 200");
    });

    test("reset the field to how it was", () => {
        const { fielders, moveByList, click } = setUp();
        moveByList("SLIP", "LONG_ON");
        click("editorReset");
        assert.deepEqual(fielders(), ["SLIP", "GULLY", "FINE_LEG"]);
    });

    test("apply a changed field for the bowler", () => {
        const { applied, moveByList, click, dialog } = setUp();
        moveByList("SLIP", "LONG_ON");
        click("editorApply");
        assert.ok(!dialog.open);
        assert.deepEqual(applied, [[["LONG_ON", "GULLY", "FINE_LEG"], "ATTACKING", "Archer"]]);
    });

    test("don't apply a field moved back to how it was", () => {
        const { applied, moveByList, click, dialog } = setUp();
        moveByList("SLIP", "LONG_ON");
        moveByList("LONG_ON", "SLIP");
        click("editorApply");
        assert.ok(!dialog.open);
        assert.deepEqual(applied, []);
    });

    test("cancel without applying", () => {
        const { applied, moveByList, click, dialog } = setUp();
        moveByList("SLIP", "LONG_ON");
        click("editorCancel");
        assert.ok(!dialog.open);
        assert.deepEqual(applied, []);
    });
});
