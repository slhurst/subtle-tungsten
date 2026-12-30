// The batting side's over in the action card: how each batter plays is chosen beside the button that bowls it, which
// stays where it is
const { test, expect, startT20, playAnOver } = require("./fixtures");

// Where something is on the page, however far down it the page has been scrolled, as it is to choose a new batter
function placeOf(locator) {
    return locator.evaluate(function (element) {
        const box = element.getBoundingClientRect();
        return { x: box.x + window.scrollX, y: box.y + window.scrollY, width: box.width, height: box.height };
    });
}

test("tells the batters how to play beside the button that bowls the over", async ({ page }) => {
    test.setTimeout(240000);
    await startT20(page, "batting");
    const bowl = page.locator("#batting #bowlNextOver");
    await expect(bowl).toBeEnabled();
    const before = await placeOf(bowl);

    await test.step("each batter has their own choice, by name", async () => {
        for (const role of ["striker", "nonStriker"]) {
            await expect(page.locator(`#batting .aggression[data-batter=${role}] .aggression-batter`))
                .toHaveText(await page.locator("#" + role).textContent());
        }
        await page.locator("#batting label[for=strikerAttack]").click();
        await page.locator("#batting label[for=nonStrikerDefend]").click();
        // The reply has come once they can be chosen again, and says what the server was told
        await expect(page.locator("#strikerAttack")).toBeEnabled();
        await expect(page.locator("#strikerAttack")).toBeChecked();
        await expect(page.locator("#nonStrikerDefend")).toBeChecked();
        await page.keyboard.press("2");
        await expect(page.locator("#strikerNeutral")).toBeChecked();
        await expect(bowl).toBeEnabled();
        // The key is the striker's alone
        await expect(page.locator("#nonStrikerDefend")).toBeChecked();
    });

    await test.step("the button is in the same place for the next over", async () => {
        await page.locator("#replaySpeed").selectOption("instant");
        await playAnOver(page);
        await expect(bowl).toBeEnabled();
        expect(await placeOf(bowl)).toEqual(before);
    });
});
