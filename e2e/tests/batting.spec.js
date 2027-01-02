// The batting side's over in the action card: how each batter plays is chosen beside the button that bowls it, which
// stays where it is
const { test, expect, startT20, playAnOver } = require("./fixtures");

// Where something is on the page, however far down it the page has been scrolled, as it is to choose a new batter.
// That's where it comes to rest: a card is still on its way up as the page loads (motion.css)
function placeOf(locator) {
    return locator.evaluate(async function (element) {
        await Promise.all(document.getAnimations().filter(function (animation) {
            // One that never ends, such as a spinner, isn't waited for
            return animation.effect && animation.effect.getComputedTiming().endTime !== Infinity;
        }).map(function (animation) {
            return animation.finished.catch(function () {
                // One that was cancelled has stopped moving as well
            });
        }));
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
        // A look may lift a button under the pointer, which isn't where it is in the page
        await page.mouse.move(0, 0);
        expect(await placeOf(bowl)).toEqual(before);
    });
});
