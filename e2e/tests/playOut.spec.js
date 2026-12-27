// Simulating the rest of a match, which the server takes a while over with the match page still open
const { test, expect, startT20 } = require("./fixtures");

test("a reply that arrives while the rest is simulated doesn't take the page elsewhere", async ({ page }) => {
    test.setTimeout(150000);
    await startT20(page, "bowling");
    await expect(page.locator("#sendBowler")).toBeEnabled();

    // Held here, the simulation is still going on when the reply arrives
    let simulate;
    const held = new Promise((resolve) => { simulate = resolve; });
    await page.route("**/playOut", async (route) => {
        await held;
        // Fails if the page has gone elsewhere, which the checks below then find
        await route.continue().catch(() => {});
    });
    const elsewhere = [];
    page.on("request", (request) => {
        if (request.url().includes("/afterInnings")) {
            elsewhere.push(request.url());
        }
    });

    // What the server says if it's asked how things stand once the simulation has finished the first innings. The page
    // sends it to itself, as Playwright waits for a form being submitted before it runs anything there
    await page.evaluate(() => {
        document.getElementById("playOutConfirm").addEventListener("click", () => {
            setTimeout(() => {
                receive({ matchId: Number(document.body.dataset.matchId), inningsComplete: true, balls: [] });
                console.log("late reply received");
            }, 200);
        });
    });

    const submitted = page.waitForRequest("**/playOut");
    const received = page.waitForEvent("console", (message) => message.text() === "late reply received");
    await page.locator("#playOut").click();
    // Not kept until the form is answered, which it isn't until the simulation is let go
    const pressed = page.locator("#playOutConfirm").click();
    await submitted;
    await received;
    // Long enough for the page to have gone, had it been going to. Playwright's own wait would hold on for the form too
    await new Promise((resolve) => setTimeout(resolve, 500));
    expect(elsewhere).toEqual([]);

    simulate();
    await pressed;
    await expect(page.getByRole("heading", { name: "Match end" })).toBeVisible({ timeout: 60000 });
});
