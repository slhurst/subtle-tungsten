const { describe, test } = require("node:test");
const assert = require("node:assert/strict");
const { load, plain } = require("./load");
const { fakePage } = require("./fakeQuery");

describe("recordToasts.js", () => {
    const page = fakePage();
    const context = load("recordToasts.js", { $: page.$, document: page.document });

    test("tells of the records of the balls just shown, in order", () => {
        const balls = [{ records: ["one"] }, {}, { records: ["two", "three"] }, { records: ["four"] }];

        assert.deepEqual(plain(context.recordsBroken(balls, 1, 3)), ["two", "three"]);
        assert.deepEqual(plain(context.recordsBroken(balls, 0, 1)), ["one"]);
    });

    test("tells of nothing when no ball broke a record", () => {
        assert.deepEqual(plain(context.recordsBroken([{}, { records: null }], 0, 2)), []);
    });
});

describe("recordsBroken.js", () => {
    // With no dialog on the page it shows nothing, which leaves its stamps to be tested alone
    const context = load("recordsBroken.js", { document: { getElementById: () => null } });

    test("shows only what's newer than the latest seen", () => {
        assert.deepEqual(plain(context.unseenStamps([203003, 203005, 203004], 203004)), [203005]);
        assert.deepEqual(plain(context.unseenStamps([203003], 203004)), []);
    });

    test("shows only the latest week's when nothing has been seen", () => {
        assert.deepEqual(plain(context.unseenStamps([203003, 203005, 203005], null)), [203005, 203005]);
    });

    test("shows nothing when there's nothing", () => {
        assert.deepEqual(plain(context.unseenStamps([], null)), []);
    });
});
