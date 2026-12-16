const { describe, test } = require("node:test");
const assert = require("node:assert/strict");
const { load } = require("./load");
const { fakePage } = require("./fakeQuery");

function setUp() {
    const page = fakePage();
    const context = load("commentary.js", { $: page.$, describeBall: () => "what happened" });
    const list = page.element("commentaryLines");
    const lines = () => list.elements().map((item) => ({
        label: item.elements()[0].textContent,
        words: item.elements()[1].elements().map((e) => e.textContent)
    }));
    return { context, page, list, lines };
}

function ball(over, delivery, text = "Defended.", callouts = []) {
    return { commentary: { over, delivery, label: `${over - 1}.${delivery}`, text, callouts } };
}

describe("the commentary feed", () => {
    test("puts the newest line first, with its call-outs", () => {
        const { context, lines } = setUp();
        context.showCommentary([ball(1, 1), ball(1, 2, "Bowled him!", [{ kind: "WICKET", text: "1 for 1" }])]);
        assert.deepEqual(lines(), [
            { label: "0.2", words: ["Bowled him!", "1 for 1"] },
            { label: "0.1", words: ["Defended."] }
        ]);
    });

    test("does not repeat a ball it already has", () => {
        const { context, list, lines } = setUp();
        context.showCommentary([ball(1, 1)]);
        const item = list.elements()[0];
        context.showCommentary([ball(1, 1), ball(1, 2)]);
        assert.equal(lines().length, 2);
        assert.equal(list.elements()[1], item);
    });

    test("rewords a ball, in its place, that a review has changed", () => {
        const { context, lines } = setUp();
        context.showCommentary([ball(1, 1, "Out!"), ball(1, 2)]);
        context.showCommentary([ball(1, 1, "Not out on review.")]);
        assert.deepEqual(lines().map((l) => l.words[0]), ["Defended.", "Not out on review."]);
    });

    test("takes away the line saying nothing has been bowled", () => {
        const { context, page } = setUp();
        const empty = page.element("commentaryEmpty");
        const parent = new page.Element("div");
        parent.appendChild(empty);
        context.showCommentary([ball(1, 1)]);
        assert.deepEqual(parent.elements(), []);
    });

    test("keeps only the latest overs", () => {
        const { context, list } = setUp();
        for (let over = 1; over <= 12; over++) {
            context.showCommentary([ball(over, 1), ball(over, 2)]);
        }
        const overs = [...new Set(list.elements().map((item) => Number(item.dataset.over)))];
        assert.deepEqual(overs, [12, 11, 10, 9, 8, 7, 6, 5, 4, 3]);
    });

    test("ignores a ball with no line", () => {
        const { context, lines } = setUp();
        context.showCommentary([{}]);
        assert.deepEqual(lines(), []);
    });
});

describe("what a screen reader is told", () => {
    test("is the ball and its call-outs, without saying a wicket twice", () => {
        const { context } = setUp();
        const callouts = [{ kind: "WICKET", text: "Gone" }, { kind: "MILESTONE", text: "Fifty up" }];
        assert.equal(context.describeWithCallouts(ball(1, 1, "", callouts)), "what happened. Fifty up");
    });

    test("is just the ball when there is no commentary", () => {
        assert.equal(setUp().context.describeWithCallouts({}), "what happened");
    });
});
