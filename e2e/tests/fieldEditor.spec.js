// The field editor in a real page: that ground.js puts each fielder's dot where its position says, and that moving one
// in the picture moves it on the ground once applied. Which hand the striker bats with isn't known, so sides are
// checked against each other: the slips stand on the same side as cover, and fine leg on the same side as square leg
const { test, expect, startT20 } = require("./fixtures");

// In the picture's coordinates (see ground.js): where the striker stands, and the boundary rope round the centre
const STRIKER = { x: 100, y: 112 };
const CENTRE = { x: 100, y: 100 };
const ROPE = 88;

// Every dot in the editor, fielder or empty spot, by position
async function dots(page) {
    return page.locator("#editorSpots circle").evaluateAll(function (circles) {
        return Object.fromEntries(circles.map(function (c) {
            return [c.getAttribute("data-position"), {
                x: Number(c.getAttribute("cx")), y: Number(c.getAttribute("cy")),
                fielder: c.classList.contains("fielder")
            }];
        }));
    });
}

function fielders(all) {
    return Object.keys(all).filter((position) => all[position].fielder).sort();
}

test("places the fielders where their positions say, and moves one", async ({ page }) => {
    await startT20(page, "bowling");
    await expect(page.locator("#editField")).toBeEnabled();
    await page.locator("#editField").click();
    await expect(page.locator("#fieldEditor")).toBeVisible();
    const before = await dots(page);

    await test.step("nine fielders, all inside the rope", async () => {
        expect(fielders(before)).toHaveLength(9);
        for (const [position, at] of Object.entries(before)) {
            expect(Math.hypot(at.x - CENTRE.x, at.y - CENTRE.y), position).toBeLessThan(ROPE);
        }
    });

    await test.step("each where its position is", async () => {
        const off = Math.sign(before.COVER.x - STRIKER.x);
        expect(off).not.toBe(0);
        // The bowler's end is at the top of the picture, so behind the batter is further down
        for (const position of ["FIRST_SLIP", "GULLY", "DEEP_THIRD_MAN"]) {
            expect(before[position].y, position).toBeGreaterThan(STRIKER.y);
            expect(Math.sign(before[position].x - STRIKER.x), position).toBe(off);
        }
        for (const position of ["SHORT_FINE_LEG", "LONG_LEG", "LEG_SLIP"]) {
            expect(before[position].y, position).toBeGreaterThan(STRIKER.y);
            expect(Math.sign(before[position].x - STRIKER.x), position).toBe(-off);
        }
        expect(Math.sign(before.SQUARE_LEG.x - STRIKER.x)).toBe(-off);
        for (const position of ["MID_OFF", "MID_ON", "LONG_OFF", "LONG_ON"]) {
            expect(before[position].y, position).toBeLessThan(STRIKER.y);
        }
        expect(before.LONG_OFF.y).toBeLessThan(before.MID_OFF.y);
        // The slips stand in a line, fanning out from first towards gully
        expect(Math.abs(before.SECOND_SLIP.x - STRIKER.x)).toBeGreaterThan(Math.abs(before.FIRST_SLIP.x - STRIKER.x));
    });

    await test.step("click a fielder, then somewhere empty", async () => {
        // From one place in the ring on the off side, in front of square, to another, so no restriction is broken
        const ring = ["POINT", "COVER_POINT", "COVER", "EXTRA_COVER", "MID_OFF"];
        const from = ring.find((position) => before[position].fielder);
        const to = ring.find((position) => !before[position].fielder);
        expect(from && to, "a fielder and an empty place in the off-side ring").toBeTruthy();
        await page.locator(`#editorSpots circle[data-position="${from}"]`).click();
        await expect(page.locator("#editorSelected")).toContainText("Moving");
        await page.locator(`#editorSpots circle[data-position="${to}"]`).click();

        const after = await dots(page);
        expect(fielders(after)).toHaveLength(9);
        expect(after[to].fielder).toBe(true);
        expect(after[from].fielder).toBe(false);
        // The spots stay where they were; only who stands on them changes
        expect(after[to].x).toBe(before[to].x);
        expect(after[to].y).toBe(before[to].y);

        await expect(page.locator("#editorApply")).toBeEnabled();
        await page.locator("#editorApply").click();
        await expect(page.locator("#fieldEditor")).toBeHidden();
        await expect(page.locator(`#groundField circle[data-position="${to}"]`)).toHaveCount(1);
        await expect(page.locator(`#groundField circle[data-position="${from}"]`)).toHaveCount(0);
        await expect(page.locator("#groundField circle")).toHaveCount(9);
    });
});
