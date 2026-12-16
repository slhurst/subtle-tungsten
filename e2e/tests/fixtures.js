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
