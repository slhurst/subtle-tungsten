const { describe, test } = require("node:test");
const assert = require("node:assert/strict");
const { load } = require("./load");
const { fakePage } = require("./fakeQuery");

function setUp() {
    const page = fakePage();
    // The page's own set-up when it's ready isn't under test
    const $ = (selector) => typeof selector === "function" ? undefined : page.$(selector);
    return { context: load("ground.js", { $ }), page };
}

describe("the wind", () => {
    test("is an arrow turned the way it blows", () => {
        const { context, page } = setUp();
        context.showWind({ bearing: 250, mph: 14 });
        assert.equal(page.element("groundWindArrow").getAttribute("transform"), "rotate(250)");
        assert.equal(page.element("groundWindMph").textContent, "14 mph");
        assert.equal(page.element("groundWind").classes.has("hidden"), false);
    });

    test("isn't drawn in a calm", () => {
        const { context, page } = setUp();
        context.showWind(null);
        assert.equal(page.element("groundWind").classes.has("hidden"), true);
    });
});
