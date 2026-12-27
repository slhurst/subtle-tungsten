// The page flow of a single match: picking sides, the toss, an over played on the match page, and the end page's
// highlights in 3D. The match is as random as any other, so the test takes whatever the over brings
const { test, expect, coloursIn } = require("./fixtures");

// Answers whatever stops play, one thing at a time, until an over has been bowled
async function playAnOver(page) {
    // What the user may be asked for, in the order to look for it. #sendBowler or #bowlNextOver is there according to
    // whether the user's side is bowling
    const asked = ["#resumePlay", "#acceptDecision", "#sendReplacement", "#sendBatter", "#sendBowler",
        "#bowlNextOver"].map(function (selector) {
        return page.locator(selector + ":visible:enabled");
    });
    await expect(async () => {
        const overs = parseFloat(await page.locator("#overs").textContent());
        if (overs < 1) {
            for (const button of asked) {
                if (await button.count()) {
                    await button.click({ timeout: 2000 });
                    break;
                }
            }
        }
        expect(overs).toBeGreaterThanOrEqual(1);
    }).toPass({ timeout: 120000, intervals: [500] });
}

test("plays a T20 over, and the highlights of the finished match", async ({ page }) => {
    test.setTimeout(300000);

    await test.step("choose the teams and the XI", async () => {
        await page.goto("/teams");
        await page.locator("#type").selectOption({ label: "T20" });
        await page.getByRole("button", { name: "Pick your XI" }).click();
        await page.locator("#confirmXi").click();
    });

    await test.step("toss", async () => {
        await page.getByRole("button", { name: "Heads" }).click();
        // Winning the toss gives the choice, and losing it leaves only the computer's to start
        const start = page.locator("#bowlFirst:visible, #startInningsButton:visible");
        // The server draws the scoreboard, so it shows while the page's scripts are still on their way
        let deliver;
        const held = new Promise((resolve) => { deliver = resolve; });
        await page.route("**/app.js", async (route) => {
            await held;
            await route.continue();
        });
        await start.first().click();
        await expect(page).toHaveURL(/\/(match|startInnings)/);
        await expect(page.locator("#battingTeam")).toBeVisible();
        await expect(page.locator("#runs")).toHaveText("0");
        await expect(page.locator("#sendBowler, #bowlNextOver")).toBeDisabled();
        deliver();
        await expect(page.locator("#sendBowler, #bowlNextOver")).toBeEnabled();
    });

    await test.step("play an over", async () => {
        await expect(page.locator("#overs")).toHaveText("0");
        await page.locator("#momentsSetting").selectOption({ index: (await page.locator("#momentsSetting option")
                .count()) - 1 });
        await playAnOver(page);
        await expect(page.locator("#thisOver .ball").first()).toBeVisible();
    });

    await test.step("chart the chances", async () => {
        await page.locator("#wormTab").click();
        // Drawn rather than visible: a side whose chances haven't moved has a level line, which has no height, and a
        // box with no height isn't visible as Playwright sees it
        await expect(page.locator("#winChance polyline").first()).toBeAttached({ timeout: 60000 });
        await expect(page.locator("#winChance polyline").first()).toHaveAttribute("points", /\d+,[\d.]+ \d+/);
    });

    await test.step("simulate the rest", async () => {
        // A moment still being played has the button under its picture if it fills the window, which it doesn't here
        await page.locator("#playOut").click();
        await page.locator("#playOutConfirm").click();
        await expect(page.getByRole("heading", { name: "Match end" })).toBeVisible({ timeout: 60000 });
        await expect(page.locator("#winChance polyline").first()).toBeVisible({ timeout: 60000 });
    });

    await test.step("watch a highlight", async () => {
        await page.locator(".highlight-play").first().click();
        const canvas = page.locator("#momentStage canvas");
        await expect(canvas).toBeVisible({ timeout: 30000 });
        await expect(page.locator("#momentCard")).toBeHidden();
        await expect(async () => {
            const png = (await canvas.screenshot()).toString("base64");
            expect(await coloursIn(page, "data:image/png;base64," + png)).toBeGreaterThan(12);
        }).toPass({ timeout: 20000 });
        await page.locator("#momentStop").click();
    });
});
