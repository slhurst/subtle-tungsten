const { test } = require("node:test");
const assert = require("node:assert/strict");
const { load } = require("./load");

function pitchMap() {
    const page = { on() { return page; } };
    return load("pitchMap.js", { $: () => page, document: {} });
}

const ball = (length, variation) => ({ landing: { length, variation } });

test("the caption counts the lengths from the fullest", () => {
    assert.equal(pitchMap().describeLengths([ball("short"), ball("yorker"), ball("short"), {}]),
            "Where this over's balls landed: 1 yorker, 2 short.");
});

test("the caption names the balls that weren't stock balls", () => {
    assert.equal(pitchMap().describeLengths([ball("yorker", "slower ball"), ball("yorker", null),
        ball("full", "slower ball"), ball("full", "cutter")]),
            "Where this over's balls landed: 2 yorker, 2 full. Among them 2 slower balls, 1 cutter.");
});

test("more than one googly are googlies", () => {
    assert.match(pitchMap().describeLengths([ball("full", "googly"), ball("full", "googly")]), /Among them 2 googlies\.$/);
});

test("there's no caption before a ball has landed", () => {
    assert.equal(pitchMap().describeLengths([]), "");
});
