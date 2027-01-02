// The header's choice of look, which is kept by the browser and decides whether anything on the page moves
const { test, expect: promptly, startT20, playAnOver } = require("./fixtures");

// Whatever moves is drawn in software here, and a busy machine can be seconds in drawing it, so nothing in these
// tests is given up on as soon as it is elsewhere
const expect = promptly.configure({ timeout: 30000 });

// The other tests open the pages in the classic look (playwright.config.js). These are a new visitor's, who has
// chosen none and so gets the first
test.use({ storageState: { cookies: [], origins: [] } });

// Chooses a look from the header's list, which a look that moves puts on a moment after the click (motion.js opens
// it out from the button), so the page isn't left before it's worn. The list stays open over the page until it's shut
async function choose(page, look) {
    await page.locator(".st-look-toggle").click();
    await page.locator(`.st-look-choice[data-look=${look}]`).click();
    await expect(page.locator("html")).toHaveAttribute("data-st-look", look);
    await page.keyboard.press("Escape");
    await expect(page.locator("#stLooks")).toBeHidden();
}

// Notes, from before a page is drawn, the name of every animation and transition that starts on it
function noteWhatMoves(page) {
    return page.addInitScript(function () {
        window.moved = [];
        ["animationstart", "transitionrun"].forEach(function (name) {
            document.addEventListener(name, function (event) {
                window.moved.push(event.animationName || event.propertyName);
            });
        });
    });
}

// What has started moving, once the browser has had the frames in which to start whatever was going to
function whatMoved(page) {
    return page.evaluate(async function () {
        for (let frame = 0; frame < 3; frame++) {
            await new Promise(requestAnimationFrame);
        }
        return window.moved;
    });
}

// Fires the confetti cannons, and says how many of the two threw anything
function cannonsFired(page) {
    return page.evaluate(function () {
        window.stMotion.cannons(10);
        return document.querySelectorAll(".st-confetti").length;
    });
}

test("the look chosen in the header is worn by the next page too", async ({ page }) => {
    const root = page.locator("html");
    await noteWhatMoves(page);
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
        // Nothing comes up as the page loads, and there's no confetti to throw
        await page.reload();
        expect(await whatMoved(page)).toEqual([]);
        expect(await cannonsFired(page)).toBe(0);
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

for (const look of ["pavilion", "floodlit", "almanack"]) {
    test(`nothing moves in the ${look} look for someone who has asked their system for less motion`, async ({ page }) => {
        const root = page.locator("html");
        await noteWhatMoves(page);
        await page.goto("/");
        await choose(page, look);

        await test.step("the page moves for anyone else", async () => {
            await page.reload();
            // The menu's card comes up as the page loads
            await expect.poll(() => whatMoved(page), { timeout: 30000 }).toContain("st-rise");
            expect(await cannonsFired(page)).toBe(2);
        });

        await test.step("the look is worn without its motion", async () => {
            await page.emulateMedia({ reducedMotion: "reduce" });
            await page.reload();
            await expect(root).toHaveAttribute("data-st-look", look);
            // Whatever a look times for the pointer: the header's buttons, the menu's rows and its buttons
            for (const part of [".navbar-brand", ".st-theme", ".st-menu-row", "main .btn"]) {
                for (const under of await page.locator(part).all()) {
                    await under.hover();
                }
            }
            await page.locator(".st-look-toggle").click();
            await page.locator(".st-look-choice[data-look=classic]").hover();
            await page.keyboard.press("Escape");
            // As motion.js marks the page while a slow form is on its way, when a bar runs along the header
            await root.evaluate((html) => html.classList.add("st-busy"));
            expect(await cannonsFired(page)).toBe(0);
            expect(await whatMoved(page)).toEqual([]);
        });
    });
}

test("a look chosen on a page decides whether that page gives way to the next with a transition", async ({ page }) => {
    // Whether each page was left with a transition, kept where the next page can read it
    await page.addInitScript(function () {
        window.addEventListener("pageswap", function (event) {
            sessionStorage.setItem("leftWithTransition", String(Boolean(event.viewTransition)));
        });
    });
    const leftWithTransition = async function () {
        await page.locator("#newMatch").click();
        await expect(page).toHaveURL(/\/teams/);
        return page.evaluate(() => sessionStorage.getItem("leftWithTransition"));
    };
    await page.goto("/");
    expect(await leftWithTransition()).toBe("true");

    // Opened in a look that moves, and changed for the classic one
    await page.goto("/");
    await choose(page, "classic");
    expect(await leftWithTransition()).toBe("false");

    // Opened in the classic look, and changed for one that moves
    await page.goto("/");
    await choose(page, "floodlit");
    expect(await leftWithTransition()).toBe("true");
});

test("a page too slow in being drawn for its transition reports no error", async ({ page }) => {
    // What the page was told of its transition, once it was drawn
    await page.addInitScript(function () {
        window.addEventListener("pagereveal", function (event) {
            window.revealedWith = event.viewTransition ? "a transition" : "none";
        });
    });
    await page.goto("/");
    // The next page's stylesheet is kept back for longer than the browser waits to make a transition (four seconds
    // or so), as a busy machine's page can be
    await page.route("**/style.css", async (route) => {
        await new Promise((resolve) => setTimeout(resolve, 7000));
        await route.continue();
    });
    await page.locator("#newMatch").click();
    await expect(page).toHaveURL(/\/teams/);
    // The browser gave the transition up, which it reports only as a promise nobody handled. Any error the page
    // reports fails the test (fixtures.js)
    await expect.poll(() => page.evaluate(() => window.revealedWith), { timeout: 30000 }).toBe("none");
});

test("the scoreboard's figures roll over as an over is played, but not in the classic look or with less motion", async ({ page }) => {
    test.setTimeout(180000);
    // The match is started in the classic look, which this browser is quick to draw, and played in one that moves
    await page.goto("/");
    await choose(page, "classic");
    await startT20(page, "batting");
    await choose(page, "pavilion");
    // The ghost of each old value, noted as it's laid over its figure, since it's gone again in under half a second
    await page.evaluate(function () {
        window.ghosts = [];
        new MutationObserver(function (changes) {
            changes.forEach(function (change) {
                change.addedNodes.forEach(function (node) {
                    if (node.nodeType === 1 && node.matches(".st-ghost")) {
                        window.ghosts.push(node.textContent);
                    }
                });
            });
        }).observe(document.body, { childList: true });
    });
    const ghosts = () => page.evaluate(() => window.ghosts);
    const runs = page.locator("#runs");
    // As app.js does when a ball is shown, for a total the test can be sure is new
    const score = (total) => runs.evaluate(function (figure, text) {
        figure.textContent = text;
    }, total);

    await test.step("an over is played with everything moving", async () => {
        // Without the 3D moments, which the match's own test plays
        await page.locator("#momentsSetting").selectOption("OFF");
        await page.locator("#replaySpeed").selectOption("instant");
        await playAnOver(page);
        // The overs at least have changed, from none
        expect(await ghosts()).toContain("0");
    });

    await test.step("a figure says its new value at once, under the ghost of its old one", async () => {
        const before = await runs.textContent();
        await score("900");
        await expect(runs).toHaveText("900");
        expect((await ghosts()).at(-1)).toBe(before);
        // A ghost goes once it has faded
        await expect(page.locator(".st-ghost")).toHaveCount(0);
    });

    await test.step("a figure that changes again at once keeps only its latest ghost", async () => {
        expect(await runs.evaluate(async function (figure) {
            for (const total of ["901", "902"]) {
                figure.textContent = total;
                // motion.js is told of the change before this goes on
                await Promise.resolve();
            }
            return Array.from(document.querySelectorAll(".st-ghost"), (ghost) => ghost.textContent);
        })).toEqual(["901"]);
    });

    await test.step("there's no ghost for someone who has asked for less motion, or in the classic look", async () => {
        const already = (await ghosts()).length;
        await page.emulateMedia({ reducedMotion: "reduce" });
        await score("903");
        await expect(runs).toHaveText("903");
        await page.emulateMedia({ reducedMotion: "no-preference" });
        await choose(page, "classic");
        await score("904");
        await expect(runs).toHaveText("904");
        expect(await ghosts()).toHaveLength(already);
    });
});

test("a celebration on the hub is greeted with confetti once, and only in a look that moves", async ({ page }) => {
    // The hub has something to celebrate only after a season that won it, so another page is given one here
    await page.route("**/teams", async (route) => {
        const response = await route.fetch();
        const body = (await response.text()).replace("</body>", '<p class="season-moment" data-key="e2e"></p></body>');
        await route.fulfill({ response, body });
    });
    await page.addInitScript(function () {
        window.thrown = 0;
        new MutationObserver(function (changes) {
            changes.forEach(function (change) {
                change.addedNodes.forEach(function (node) {
                    if (node.nodeType === 1 && node.matches(".st-confetti")) {
                        window.thrown++;
                    }
                });
            });
        }).observe(document, { childList: true, subtree: true });
    });
    // The confetti is thrown a little after the page opens, so the clock is the test's to move on past that
    await page.clock.install();
    const thrown = async function () {
        await page.clock.runFor(2000);
        return page.evaluate(() => window.thrown);
    };

    await test.step("the classic look doesn't greet it, and leaves it to be greeted", async () => {
        await page.goto("/");
        await choose(page, "classic");
        await page.goto("/teams");
        expect(await thrown()).toBe(0);
    });

    await test.step("a look that moves greets it from both corners, the first time", async () => {
        await choose(page, "pavilion");
        await page.reload();
        expect(await thrown()).toBe(2);
        await page.reload();
        expect(await thrown()).toBe(0);
    });
});
