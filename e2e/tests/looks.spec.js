// The header's choice of look, which is kept by the browser and decides whether anything on the page moves
const { test, expect } = require("./fixtures");

test("the look chosen in the header is worn by the next page too", async ({ page }) => {
    const root = page.locator("html");
    await page.goto("/");
    // A new visitor gets the first look, which moves
    await expect(root).toHaveAttribute("data-st-look", "pavilion");
    await expect(root).toHaveAttribute("data-st-motion", "");

    await test.step("each look can be chosen from the list", async () => {
        await page.locator(".st-look-toggle").click();
        await expect(page.locator("#stLooks")).toBeVisible();
        for (const look of ["floodlit", "almanack", "pavilion"]) {
            await page.locator(`.st-look-choice[data-look=${look}]`).click();
            await expect(root).toHaveAttribute("data-st-look", look);
        }
    });

    await test.step("the classic look is the pages as they were, with nothing moving", async () => {
        await page.locator(".st-look-choice[data-look=classic]").click();
        await expect(root).toHaveAttribute("data-st-look", "classic");
        await expect(root).not.toHaveAttribute("data-st-motion");
        await expect(page.locator(".st-brand-emoji")).toBeVisible();
        await expect(page.locator(".st-brand-mark")).toBeHidden();
    });

    await test.step("the choice outlasts the page", async () => {
        await page.goto("/teams");
        await expect(root).toHaveAttribute("data-st-look", "classic");
        await page.locator(".st-look-toggle").click();
        await page.locator(".st-look-choice[data-look=floodlit]").click();
        await page.reload();
        await expect(root).toHaveAttribute("data-st-look", "floodlit");
        await expect(root).toHaveAttribute("data-st-motion", "");
        await expect(page.locator(".st-brand-mark")).toBeVisible();
    });
});

test("the development page of 3D moments keeps to the classic look, whatever is chosen", async ({ page }) => {
    await page.goto("/");
    await page.locator(".st-look-toggle").click();
    await page.locator(".st-look-choice[data-look=almanack]").click();
    await page.goto("/dev/moments");
    // Its pictures are compared with saved ones, which a look would change
    await expect(page.locator("html")).toHaveAttribute("data-st-look", "classic");
});
