// The 3D stage on its development page, one test for each kind of scene (docs/3d-moments.md)
const { test, expect, coloursIn } = require("./fixtures");

// The page's buttons, in order. The first test below keeps this in step with them
const KINDS = [
    "bowled", "lbw", "caughtSlip", "caughtDeep", "caughtBehind", "four", "six", "reviewOut", "reviewOverturned",
    "reviewLeg", "reviewOff", "reviewMissing", "reviewCall", "reviewCatch", "stumped", "missedStumping", "runOut",
    "runOutDirect", "runOutSecond", "runOutThird", "dropped", "droppedSlip", "hitWicket", "fifty", "hundred",
    "fiveFor", "winningRuns", "finalWicket", "ramp", "reverseSweep", "switchHit", "noBall", "hitOnBody", "hitOnHead",
    "hitOnGlove", "seasonLeague", "seasonCup", "seasonPromotion"
];

// Fewer than this and there's no more than a background in the picture
const DRAWN = 12;

// The size of the pictures compared, and so of the baselines kept
test.use({ viewport: { width: 960, height: 540 } });

// Opens the page on one frame, which it draws as a picture in the canvas's place, checks there's something in it, and
// compares it, with any words laid over it, with its baseline
async function frame(page, query) {
    await page.goto("/dev/moments?" + query);
    const picture = page.locator("#stage img");
    const failure = page.locator("#status", { hasText: "can't be played" });
    await expect(picture.or(failure)).toBeVisible({ timeout: 30000 });
    await expect(failure).toHaveCount(0);
    expect(await coloursIn(page, await picture.getAttribute("src")), "colours in " + query).toBeGreaterThan(DRAWN);
    // Soft, so that a difference in one frame doesn't hide one in the next
    await expect.soft(page).toHaveScreenshot(query.replace(/^moment=/, "").replace(/[=&]/g, "-") + ".png");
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

test("says so when there's no such kind of moment", async ({ page }) => {
    for (const query of ["moment=googly&w=3", "moment=googly"]) {
        await page.goto("/dev/moments?" + query);
        await expect(page.locator("#status")).toContainText("can't be played");
        await expect(page.locator("#status")).toContainText("googly");
        await expect(page.locator("#stage img")).toHaveCount(0);
    }
});

for (const kind of KINDS) {
    test(`draws ${kind}`, async ({ page }) => {
        // Early in the moment, and after its last shot, when any celebration and verdict are up
        await frame(page, `moment=${kind}&w=3`);
        await frame(page, `moment=${kind}&w=1000`);
    });
}

// What the plain made-up balls leave out: a ground with stands, crowd and kits, a night, other skies, and the other players
for (const query of ["moment=six&ground=big&w=6", "moment=four&ground=night&w=5",
    "moment=six&ground=overcast&w=3", "moment=four&sky=rain&w=3",
    "moment=bowled&ground=building&hand=left&arm=left&bowler=spin&w=3", "moment=runOut&category=women&w=4"]) {
    test(`draws ${query}`, async ({ page }) => {
        await frame(page, query);
    });
}

test("plays a moment through", async ({ page }) => {
    await page.goto("/dev/moments?moment=bowled");
    await expect(page.locator("#status")).toContainText("finished after", { timeout: 60000 });
});
