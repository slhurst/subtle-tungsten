const base = require("@playwright/test");

// Every test fails on anything the page reports as wrong, whether or not it went on to look right
exports.test = base.test.extend({
    pageProblems: [async ({ page }, use) => {
        const problems = [];
        page.on("pageerror", function (error) {
            problems.push("uncaught: " + error.message);
        });
        page.on("console", function (message) {
            // moments.js only warns when it gives up on 3D, as the page carries on without it
            if (message.type() === "error" || message.text().includes("can't be played in 3D")) {
                problems.push(message.type() + ": " + message.text() + " " + (message.location().url || ""));
            }
        });
        await use(problems);
        base.expect(problems, "errors reported by the page").toEqual([]);
    }, { auto: true }]
});
exports.expect = base.expect;

// How many different colours an image has, near ones counted as one. A blank picture has one, and sky and grass alone
// only a few
exports.coloursIn = function (page, source) {
    return page.evaluate(async function (src) {
        const image = new Image();
        image.src = src;
        await image.decode();
        const canvas = document.createElement("canvas");
        canvas.width = 160;
        canvas.height = 90;
        const context = canvas.getContext("2d");
        context.drawImage(image, 0, 0, canvas.width, canvas.height);
        const pixels = context.getImageData(0, 0, canvas.width, canvas.height).data;
        const colours = new Set();
        for (let i = 0; i < pixels.length; i += 4) {
            colours.add((pixels[i] >> 4) << 8 | (pixels[i + 1] >> 4) << 4 | (pixels[i + 2] >> 4));
        }
        return colours.size;
    }, source);
};

// Starts a T20 with the user's side doing what's asked first, "batting" or "bowling". The toss is the server's, and a side
// that loses it does what the computer leaves it, so a new match is started until the user's side has what was asked for
async function startT20(page, side) {
    const { expect } = base;
    await expect(async () => {
        await page.goto("/teams");
        await page.locator("#type").selectOption({ label: "T20" });
        await page.getByRole("button", { name: "Pick your XI" }).click();
        await page.locator("#confirmXi").click();
        await page.getByRole("button", { name: "Heads" }).click();
        const choice = side === "batting" ? "#batFirst" : "#bowlFirst";
        const start = page.locator(choice + ":visible, #startInningsButton:visible");
        await start.first().click();
        await expect(page).toHaveURL(/\/(match|startInnings)/);
        await expect(page.locator("#overs")).toHaveText("0");
        // The action card is named after what the user's side is doing
        expect(await page.locator("#" + side).count()).toBe(1);
    }).toPass({ timeout: 120000 });
}
exports.startT20 = startT20;

// Answers whatever stops play, one thing at a time, until an over has been bowled and the next is ready to be. A wicket off
// the last ball still has something to ask once the over is up
async function playAnOver(page) {
    const { expect } = base;
    const ready = function (selector) {
        return page.locator(selector + ":visible:enabled");
    };
    // What the user may be asked for, in the order to look for it
    const asked = ["#resumePlay", "#acceptDecision", "#sendReplacement", "#sendBatter"].map(ready);
    // One or the other is there, according to whether the user's side is bowling
    const nextOver = ready(":is(#sendBowler, #bowlNextOver)");
    await expect(async () => {
        const overs = parseFloat(await page.locator("#overs").textContent());
        for (const button of overs < 1 ? [...asked, nextOver] : asked) {
            if (await button.count()) {
                await button.click({ timeout: 2000 });
                break;
            }
        }
        expect(overs).toBeGreaterThanOrEqual(1);
        expect(await nextOver.count()).toBe(1);
    }).toPass({ timeout: 120000, intervals: [500] });
}
exports.playAnOver = playAnOver;
