// The 3D stage on its development page, one test for each kind of scene (docs/3d-moments.md)
const { test, expect, coloursIn } = require("./fixtures");

// The page's buttons, in order. The first test below keeps this in step with them
const KINDS = [
    "bowled", "lbw", "caughtSlip", "caughtDeep", "caughtBehind", "four", "six", "reviewOut", "reviewOverturned",
    "reviewLeg", "reviewOff", "reviewMissing", "reviewCall", "reviewCatch", "stumped", "missedStumping", "runOut",
    "runOutDirect", "runOutSecond", "dropped", "droppedSlip", "hitWicket", "fifty", "hundred", "fiveFor",
    "winningRuns", "finalWicket", "seasonLeague", "seasonCup", "seasonPromotion"
];

// Fewer than this and there's no more than a background in the picture
const DRAWN = 12;

// Opens the page on one frame, which it draws as a picture in the canvas's place, and checks there's something in it
async function frame(page, query) {
    await page.goto("/dev/moments?" + query);
    const picture = page.locator("#stage img");
    const failure = page.locator("#status", { hasText: "can't be played" });
    await expect(picture.or(failure)).toBeVisible({ timeout: 30000 });
    await expect(failure).toHaveCount(0);
    expect(await coloursIn(page, await picture.getAttribute("src")), "colours in " + query).toBeGreaterThan(DRAWN);
}

test("every kind of scene on the page has a test", async ({ page }) => {
    await page.goto("/dev/moments");
    await expect(page.locator("#moments button").first()).toBeVisible();
    expect(await page.locator("#moments button").evaluateAll(function (buttons) {
        return buttons.map(function (button) {
            return button.dataset.moment;
        });
    }), "add a new kind of scene to KINDS in moments.spec.js").toEqual(KINDS);
});

for (const kind of KINDS) {
    test(`draws ${kind}`, async ({ page }) => {
        // Early in the moment, and after its last shot, when any celebration and verdict are up
        await frame(page, `moment=${kind}&w=3`);
        await frame(page, `moment=${kind}&w=1000`);
    });
}

// What the plain made-up balls leave out: a ground with stands, crowd and kits, a night, and the other players
for (const query of ["moment=six&ground=big&w=6", "moment=four&ground=night&w=5",
    "moment=bowled&ground=building&hand=left&arm=left&bowler=spin&w=3", "moment=runOut&category=women&w=4"]) {
    test(`draws ${query}`, async ({ page }) => {
        await frame(page, query);
    });
}

test("plays a moment through", async ({ page }) => {
    await page.goto("/dev/moments?moment=bowled");
    await expect(page.locator("#status")).toContainText("finished after", { timeout: 60000 });
});
