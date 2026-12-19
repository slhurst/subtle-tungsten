const { describe, test } = require("node:test");
const assert = require("node:assert/strict");
const { load } = require("./load");
const { fakePage } = require("./fakeQuery");

// The innings page's shortcuts, over a page holding only the buttons a test gives it. Each button's clicks are noted
function setUp({ buttons = [], stored, storageFails = false, build } = {}) {
    const page = fakePage();
    const saved = new Map(stored ? [["shortcuts", stored]] : []);
    const refuse = () => {
        throw new Error("Storage is unavailable");
    };
    const context = load("shortcuts.js", {
        $: page.$,
        document: page.document,
        localStorage: {
            getItem: storageFails ? refuse : (key) => saved.has(key) ? saved.get(key) : null,
            setItem: storageFails ? refuse : (key, value) => saved.set(key, value)
        }
    });
    const help = page.add("dialog", "shortcutsDialog", page.document, {
        showModal() {
            this.shown = true;
        }
    });
    page.add("input", "shortcutsOn", page.document, { attributes: { type: "checkbox" } });
    const clicks = [];
    const changes = [];
    const button = (id, properties) => {
        const made = page.add("button", id, page.document, properties);
        page.$("#" + id).on("click", () => clicks.push(id));
        return made;
    };
    buttons.forEach((id) => button(id));
    build && build({ page, button, changes });
    let stops = 0;
    context.setUpShortcuts({ stop: () => stops++ });

    return {
        page,
        clicks,
        changes,
        help,
        saved,
        stops: () => stops,
        focused: () => page.document.activeElement,
        key: (key, { target = page.document, repeat = false, ...modifiers } = {}) =>
            page.dispatch(target, "keydown", { key, originalEvent: { repeat }, ...modifiers })
    };
}

describe("N", () => {
    test("resumes play after a break first of all", () => {
        const { key, clicks } = setUp({ buttons: ["resumePlay", "bowlNextOver", "sendBowler"] });
        key("n");
        assert.deepEqual(clicks, ["resumePlay"]);
    });

    test("bowls the next over, or sends in the bowler chosen", () => {
        const bowl = setUp({ buttons: ["bowlNextOver", "sendBowler"] });
        bowl.key("n");
        assert.deepEqual(bowl.clicks, ["bowlNextOver"]);
        const send = setUp({ buttons: ["sendBowler"] });
        send.key("n");
        assert.deepEqual(send.clicks, ["sendBowler"]);
    });

    test("passes over a button that's out of sight, disabled or invisible", () => {
        const { key, clicks } = setUp({
            buttons: ["sendBowler"],
            build: ({ button }) => {
                button("resumePlay", { hidden: true });
                button("bowlNextOver", { disabled: true });
            }
        });
        key("n");
        assert.deepEqual(clicks, ["sendBowler"]);
        const invisible = setUp({ buttons: ["sendBowler"], build: ({ button }) => button("resumePlay", { classes: ["invisible"] }) });
        invisible.key("n");
        assert.deepEqual(invisible.clicks, ["sendBowler"]);
    });

    test("goes to the list of batters when one has to be chosen", () => {
        const { key, focused, page } = setUp({ build: ({ page }) => page.add("select", "nextBatter") });
        key("N");
        assert.equal(focused(), page.element("nextBatter"));
    });
});

describe("the other letters", () => {
    test("press the button each stands for", () => {
        const { key, clicks } = setUp({ buttons: ["playOvers", "declare", "takeReview", "acceptDecision"] });
        ["p", "d", "r", "a"].forEach((k) => key(k));
        assert.deepEqual(clicks, ["playOvers", "declare", "takeReview", "acceptDecision"]);
    });

    test("S skips the replay, or else the moment watched again", () => {
        const replay = setUp({ buttons: ["skipReplay", "momentSkip"] });
        replay.key("s");
        assert.deepEqual(replay.clicks, ["skipReplay"]);
        const moment = setUp({ buttons: ["momentSkip"], build: ({ button }) => button("skipReplay", { classes: ["invisible"] }) });
        moment.key("s");
        assert.deepEqual(moment.clicks, ["momentSkip"]);
    });

    test("? shows the list of shortcuts, as its button does", () => {
        const { key, help } = setUp();
        key("?");
        assert.ok(help.shown);
        const clicked = setUp({ buttons: ["showShortcuts"] });
        clicked.page.$("#showShortcuts").trigger("click");
        assert.ok(clicked.help.shown);
    });
});

describe("B", () => {
    function bowlers({ listHidden = false, checked = null } = {}) {
        return ({ page }) => {
            const list = page.add("details", "bowlerList", page.document, { hidden: listHidden });
            ["Archer", "Wood", "Rashid"].forEach((name, i) => page.add("input", name, list, {
                attributes: { type: "radio", name: "bowler" }, disabled: i === 0, checked: name === checked }));
        };
    }

    test("opens the list of bowlers at the one chosen", () => {
        const { key, focused, page } = setUp({ build: bowlers({ checked: "Rashid" }) });
        key("b");
        assert.ok(page.element("bowlerList").open);
        assert.equal(focused(), page.element("Rashid"));
    });

    test("goes to the first who can bowl when none is chosen", () => {
        const { key, focused, page } = setUp({ build: bowlers() });
        key("b");
        assert.equal(focused(), page.element("Wood"));
    });

    test("does nothing when the list is out of sight", () => {
        const { key, focused, page } = setUp({ build: bowlers({ listHidden: true }) });
        key("b");
        assert.ok(!page.element("bowlerList").open);
        assert.equal(focused(), undefined);
    });
});

describe("numbers", () => {
    function aggression({ invisible = false, checked = "strikerNeutral" } = {}) {
        return ({ page, changes }) => {
            const group = page.add("div", null, page.document, { classes: invisible ? ["aggression", "invisible"] : ["aggression"] });
            ["strikerAttack", "strikerNeutral", "strikerDefend"].forEach((id) => {
                page.add("input", id, group, { attributes: { type: "radio" }, checked: id === checked });
                page.$("#" + id).on("change", () => changes.push(id));
            });
        };
    }

    test("set how the striker bats", () => {
        const { key, changes, page } = setUp({ build: aggression() });
        key("1");
        assert.deepEqual(changes, ["strikerAttack"]);
        assert.ok(page.element("strikerAttack").checked);
        key("3");
        assert.deepEqual(changes, ["strikerAttack", "strikerDefend"]);
    });

    test("leave alone how the striker already bats", () => {
        const { key, changes } = setUp({ build: aggression() });
        key("2");
        assert.deepEqual(changes, []);
    });

    test("leave alone how the striker bats while the choice is invisible", () => {
        const { key, changes } = setUp({ build: aggression({ invisible: true }) });
        key("1");
        assert.deepEqual(changes, []);
    });

    test("pick the field on the bowling page, in the order shown", () => {
        const { key, changes, page } = setUp({
            build: ({ page, changes }) => {
                const presets = page.add("div", "fieldPresets");
                ["standard", "attacking", "defensive", "boundary"].forEach((id, i) => {
                    page.add("input", id, presets, { attributes: { type: "radio" }, checked: i === 0 });
                    page.$("#" + id).on("change", () => changes.push(id));
                });
            }
        });
        key("4");
        assert.deepEqual(changes, ["boundary"]);
        assert.ok(page.element("boundary").checked);
        key("1");
        key("5");
        assert.deepEqual(changes, ["boundary"]);
    });
});

describe("Escape", () => {
    test("stops auto-play, even with the shortcuts off or typing", () => {
        const { key, stops, page } = setUp({ stored: "off" });
        key("Escape");
        key("Escape", { target: page.add("input", "notes", page.document, { attributes: { type: "text" } }) });
        assert.equal(stops(), 2);
    });
});

describe("keys that are left alone", () => {
    test("with a modifier, held down or with a dialog open", () => {
        const { key, clicks, page } = setUp({ buttons: ["playOvers"] });
        key("p", { ctrlKey: true });
        key("p", { metaKey: true });
        key("p", { altKey: true });
        key("p", { repeat: true });
        const open = page.add("dialog", "other", page.document, { attributes: { open: "" } });
        key("p");
        assert.deepEqual(clicks, []);
        open.detach();
        key("p");
        assert.deepEqual(clicks, ["playOvers"]);
    });

    test("typed into a field or list, but not on a radio button", () => {
        const { key, clicks, page } = setUp({ buttons: ["playOvers"] });
        key("p", { target: page.add("input", "name", page.document, { attributes: { type: "text" } }) });
        key("p", { target: page.add("select", "list") });
        key("p", { target: page.add("textarea", "words") });
        key("p", { target: page.add("div", "editable", page.document, { attributes: { contenteditable: "true" } }) });
        assert.deepEqual(clicks, []);
        key("p", { target: page.add("input", "choice", page.document, { attributes: { type: "radio" } }) });
        assert.deepEqual(clicks, ["playOvers"]);
    });

    test("that stand for nothing, without stopping the browser's own use of them", () => {
        const { key } = setUp();
        assert.ok(!key("x").defaultPrevented);
        assert.ok(key("?").defaultPrevented);
    });
});

describe("switching the shortcuts off", () => {
    test("stops them and is remembered", () => {
        const { key, clicks, page, saved } = setUp({ buttons: ["playOvers"] });
        assert.ok(page.element("shortcutsOn").checked);
        page.element("shortcutsOn").checked = false;
        page.$("#shortcutsOn").trigger("change");
        key("p");
        assert.deepEqual(clicks, []);
        assert.equal(saved.get("shortcuts"), "off");
    });

    test("lasts to the next page", () => {
        const { key, clicks, page } = setUp({ buttons: ["playOvers"], stored: "off" });
        assert.ok(!page.element("shortcutsOn").checked);
        key("p");
        assert.deepEqual(clicks, []);
    });

    test("still works on this page when it can't be remembered", () => {
        const { key, clicks, page } = setUp({ buttons: ["playOvers"], storageFails: true });
        key("p");
        page.element("shortcutsOn").checked = false;
        page.$("#shortcutsOn").trigger("change");
        key("p");
        assert.deepEqual(clicks, ["playOvers"]);
    });
});

describe("the list of batters", () => {
    test("sends the batter chosen on Enter", () => {
        const { clicks, page } = setUp({ buttons: ["sendBatter"], build: ({ page }) => page.add("select", "nextBatter") });
        const event = page.dispatch(page.element("nextBatter"), "keydown", { key: "Enter", originalEvent: {} });
        assert.deepEqual(clicks, ["sendBatter"]);
        assert.ok(event.defaultPrevented);
    });
});
