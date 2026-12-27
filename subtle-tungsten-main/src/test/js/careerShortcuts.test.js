const { describe, test } = require("node:test");
const assert = require("node:assert/strict");
const vm = require("node:vm");
const fs = require("node:fs");
const path = require("node:path");
const { load } = require("./load");
const { fakePage } = require("./fakeQuery");

// The career hub's shortcut, over a page holding the controls a test gives it. Each control's clicks are noted
function setUp({ stored, build } = {}) {
    const page = fakePage();
    const clicks = [];
    const context = load("shortcuts.js", {
        $: page.$,
        document: page.document,
        localStorage: { getItem: () => stored ?? null, setItem() {} }
    });
    const help = page.add("dialog", "shortcutsDialog", page.document, {
        showModal() {
            this.shown = true;
        }
    });
    page.add("button", "showShortcuts", page.document, { hidden: true });
    const control = (tag, id, { attributes, ...properties } = {}) => page.add(tag, id, page.document, {
        attributes, click: () => clicks.push(id), ...properties
    });
    const main = (tag, id, properties) => control(tag, id, { attributes: { "aria-keyshortcuts": "N" }, ...properties });
    build && build({ page, control, main });
    // The two scripts share the page's one global scope, as they do in a browser
    const script = path.join(__dirname, "../../main/resources/static/careerShortcuts.js");
    vm.runInContext(fs.readFileSync(script, "utf8"), context, { filename: script });
    page.ready();
    return {
        page, clicks, help,
        key: (key, { target = page.document, repeat = false, ...modifiers } = {}) =>
            page.dispatch(target, "keydown", { key, originalEvent: { repeat }, ...modifiers })
    };
}

describe("N on the hub", () => {
    test("presses the main button and no other", () => {
        const { key, clicks } = setUp({
            build: ({ control, main }) => {
                control("button", "simulateFixture");
                main("button", "playFixture");
            }
        });
        key("n");
        assert.deepEqual(clicks, ["playFixture"]);
    });

    test("follows the main button that is a link", () => {
        const { key, clicks } = setUp({ build: ({ main }) => main("a", "pickSide") });
        key("N");
        assert.deepEqual(clicks, ["pickSide"]);
    });

    test("does nothing once the main button's form is sent", () => {
        const { key, clicks } = setUp({ build: ({ main }) => main("button", "continueCareer", { disabled: true }) });
        key("n");
        assert.deepEqual(clicks, []);
    });

    test("does nothing while another form's button is at work", () => {
        const { key, clicks } = setUp({
            build: ({ control, main }) => {
                main("button", "playFixture");
                control("button", "simulateFixture", { attributes: { "aria-busy": "true" } });
            }
        });
        key("n");
        assert.deepEqual(clicks, []);
    });

    test("does nothing behind a celebration filling the window", () => {
        const { key, clicks, page } = setUp({
            build: ({ page, main }) => {
                main("button", "continueCareer");
                page.add("div", "momentOverlay", page.document, { classes: ["moment-overlay", "moment-full"] });
            }
        });
        key("n");
        assert.deepEqual(clicks, []);
        page.element("momentOverlay").classes.delete("moment-full");
        key("n");
        assert.deepEqual(clicks, ["continueCareer"], "but does while it's in its card");
    });

    test("is left alone held down, with a modifier, typing or with a dialog open", () => {
        const { key, clicks, page } = setUp({ build: ({ main }) => main("button", "continueCareer") });
        key("n", { repeat: true });
        key("n", { ctrlKey: true });
        key("n", { target: page.add("input", "name", page.document, { attributes: { type: "text" } }) });
        page.add("dialog", "recordsDialog", page.document, { attributes: { open: "" } });
        key("n");
        assert.deepEqual(clicks, []);
    });

    test("is off where the match page's shortcuts were switched off", () => {
        const { key, clicks } = setUp({ stored: "off", build: ({ main }) => main("button", "continueCareer") });
        key("n");
        assert.deepEqual(clicks, []);
    });
});

describe("the hub's list of shortcuts", () => {
    test("is offered once the script runs, and shown by ? or its button", () => {
        const { key, help, page } = setUp();
        assert.equal(page.element("showShortcuts").hidden, false);
        key("?");
        assert.ok(help.shown);
        help.shown = false;
        page.$("#showShortcuts").trigger("click");
        assert.ok(help.shown);
    });

    test("leaves Escape to whatever else on the page uses it", () => {
        const { key } = setUp();
        assert.ok(!key("Escape").defaultPrevented);
    });
});
