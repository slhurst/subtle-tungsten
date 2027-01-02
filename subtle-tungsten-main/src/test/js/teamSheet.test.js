const { describe, test } = require("node:test");
const assert = require("node:assert/strict");
const { load, plain } = require("./load");

const sheet = load("teamSheet.js");

// Eleven batting in order, the first keeping and the second captaining, with a reserve and one left out
function side() {
    const rows = [];
    for (let i = 1; i <= 11; i++) {
        rows.push({ name: "P" + i, place: String(i), overseas: false, keeper: i === 1, captain: i === 2 });
    }
    rows.push({ name: "R", place: "R", overseas: false, keeper: false, captain: false });
    rows.push({ name: "Out", place: "", overseas: false, keeper: false, captain: false });
    return rows;
}

describe("the team sheet's summary", () => {
    test("a full side with a keeper and a captain has nothing to fix", () => {
        const summary = plain(sheet.summariseSheet(side(), 2));
        assert.deepEqual(summary, { size: 11, batters: 11, duplicates: [], keeper: "P1", captain: "P2", overseas: 0,
            problems: [] });
        assert.equal(sheet.describeSheet(summary, 2), "XI: 11 of 11 · Keeper: P1 · Captain: P2 · Overseas: 0 of 2.");
    });

    test("a club short of players fills as many places as it has players", () => {
        const summary = plain(sheet.summariseSheet(side().slice(0, 9), 2, 9));
        assert.deepEqual(summary.problems, []);
        assert.match(sheet.describeSheet(summary, 2), /^XI: 9 of 9 /);
        assert.deepEqual(plain(sheet.summariseSheet(side(), 2, 9)).problems.length > 0, true);
    });

    test("two at one place are both marked, and the side is a batter short", () => {
        const rows = side();
        rows[10].place = "3";
        const summary = plain(sheet.summariseSheet(rows, 2));
        assert.deepEqual(summary.duplicates, [3]);
        assert.equal(summary.batters, 11);
        assert.deepEqual(summary.problems, ["two bat at 3"]);
        rows[9].place = "R";
        assert.deepEqual(plain(sheet.summariseSheet(rows, 2)).problems, ["10 picked to bat, not 11", "two bat at 3"]);
    });

    test("a keeper or captain left out of the XI is pointed out", () => {
        const rows = side();
        rows[0].place = "R";
        rows[1].place = "";
        rows[11].place = "1";
        rows[12].place = "2";
        const summary = plain(sheet.summariseSheet(rows, 2));
        assert.equal(summary.keeper, null);
        assert.equal(summary.captain, null);
        assert.deepEqual(summary.problems, ["no wicketkeeper in the XI", "P2 captains but isn't in the XI"]);
        assert.match(sheet.describeSheet(summary, 2), /Keeper: none · Captain: the selectors' choice .*To fix: /);
    });

    test("a club captain in the XI must be the captain", () => {
        const rows = side();
        rows[4].clubCaptain = true;
        assert.deepEqual(plain(sheet.summariseSheet(rows, 2)).problems,
            ["P5 is club captain, so must captain if they play"]);
        rows[4].place = "";
        rows[12].place = "5";
        assert.deepEqual(plain(sheet.summariseSheet(rows, 2)).problems, [], "another captains when they don't play");
    });

    test("a captain left out is pointed out as well as the club captain", () => {
        const rows = side();
        rows[1].place = "";
        rows[12].place = "2";
        rows[4].clubCaptain = true;
        assert.deepEqual(plain(sheet.summariseSheet(rows, 2)).problems, ["P2 captains but isn't in the XI",
            "P5 is club captain, so must captain if they play"]);
    });

    test("more overseas players than the limit are counted", () => {
        const rows = side();
        rows.slice(0, 3).forEach((row) => { row.overseas = true; });
        rows[12].overseas = true;
        const summary = plain(sheet.summariseSheet(rows, 2));
        assert.equal(summary.overseas, 3, "only those in the XI count");
        assert.deepEqual(summary.problems, ["3 overseas players, more than 2"]);
    });
});
