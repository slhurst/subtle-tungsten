// The career hub's single key, which presses real buttons and follows real links as no fake page can check
const { test, expect } = require("./fixtures");

test("N goes on from the hub, once for each press", async ({ page }) => {
    const continued = [];
    page.on("request", function (request) {
        if (request.method() === "POST" && request.url().endsWith("/career/continue")) {
            continued.push(request.url());
        }
    });
    await page.goto("/career/new");
    await page.locator("#seed").fill("42");
    await page.locator("#startCareer").click();
    await expect(page.locator("#continueCareer")).toBeVisible({ timeout: 60000 });

    await test.step("switched off, it does nothing", async () => {
        await page.keyboard.press("?");
        await expect(page.locator("#shortcutsDialog")).toBeVisible();
        await page.keyboard.press("n");
        await page.locator("#shortcutsOn").uncheck();
        await page.getByRole("button", { name: "Close" }).click();
        await page.keyboard.press("n");
        await expect(page.locator("#continueCareer")).toBeEnabled();
        expect(continued).toEqual([]);
        await page.locator("#showShortcuts").click();
        await page.locator("#shortcutsOn").check();
        await page.getByRole("button", { name: "Close" }).click();
    });

    await test.step("Continue is sent once", async () => {
        // Held up, so that the later presses come while it's still on its way
        await page.route("**/career/continue", async function (route) {
            await new Promise((resolve) => setTimeout(resolve, 1000));
            await route.continue();
        });
        for (let press = 0; press < 3; press++) {
            await page.keyboard.press("n");
            await page.waitForTimeout(100);
        }
        await expect(page.locator("#pickFirst")).toBeVisible({ timeout: 60000 });
        expect(continued).toHaveLength(1);
    });

    await test.step("the link to the team sheet is followed, and the key stays behind", async () => {
        await page.keyboard.press("n");
        await expect(page).toHaveURL(/\/career\/squad\/pick\?fixtureId=\d+/);
        const sheet = page.url();
        await page.keyboard.press("n");
        await page.waitForTimeout(500);
        expect(page.url()).toBe(sheet);
    });
});
