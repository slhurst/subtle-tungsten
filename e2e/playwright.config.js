// Browser smoke tests of the built app (docs/browser-tests.md). Build the jar first, as this only runs it.
const { defineConfig, devices } = require("@playwright/test");
const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");

// The config is read again by every worker, which must find the same server and files, so the first reading picks them
// and leaves them in the environment the workers inherit
process.env.E2E_PORT ||= String(20000 + Math.floor(Math.random() * 20000));
process.env.E2E_DATA ||= fs.mkdtempSync(path.join(os.tmpdir(), "subtle-tungsten-e2e-"));

const port = process.env.E2E_PORT;
const data = process.env.E2E_DATA;
const jar = path.resolve(__dirname, "../subtle-tungsten-main/target/subtle-tungsten-main.jar");

module.exports = defineConfig({
    testDir: "tests",
    globalTeardown: "./remove-data.js",
    fullyParallel: true,
    forbidOnly: !!process.env.CI,
    // The GPU is emulated on the CPU, so more workers than this only slow each other down
    workers: 2,
    timeout: 90000,
    retries: process.env.CI ? 1 : 0,
    reporter: process.env.CI ? [["list"], ["html", { open: "never" }]] : "list",
    // The screenshot comparison (docs/screenshot-comparison.md). The baselines are what CI's runner draws, and another
    // machine's fonts and processor draw a little differently, so elsewhere they're only compared when asked for
    ignoreSnapshots: !process.env.CI && !process.env.E2E_SCREENSHOTS,
    // CI never writes a missing baseline while comparing, or a retry would compare with it and pass
    updateSnapshots: process.env.CI ? "none" : "missing",
    snapshotPathTemplate: "{testDir}/../baselines/{arg}{ext}",
    expect: { toHaveScreenshot: { threshold: 0.2, maxDiffPixels: 50 } },
    use: {
        ...devices["Desktop Chrome"],
        baseURL: "http://localhost:" + port,
        // The pages are opened in the classic look, as they were before there were looks (docs/looks.md), by every
        // test but the looks' own. What moves in the others is drawn in software here too, which on CI's few cores
        // left a page seconds in answering a click, and tests that are about something else failing for want of time.
        // E2E_LOOK names another look to open them in
        storageState: {
            cookies: [],
            origins: [{
                origin: "http://localhost:" + port,
                localStorage: [{ name: "st-look", value: process.env.E2E_LOOK || "classic" }]
            }]
        },
        // WebGL drawn in software, so that a machine with no GPU draws, and one with a GPU draws the same
        launchOptions: { args: ["--use-gl=angle", "--use-angle=swiftshader", "--enable-unsafe-swiftshader"] },
        screenshot: "only-on-failure",
        trace: "retain-on-failure"
    },
    webServer: {
        command: `java --enable-native-access=ALL-UNNAMED -jar "${jar}" --spring.profiles.active=dev,singleMatch --server.port=${port}`
                + ` --subtletungsten.matches-db="${data}/matches.db" --subtletungsten.careers-db="${data}/careers.db"`,
        url: `http://localhost:${port}/dev/moments`,
        reuseExistingServer: false,
        timeout: 120000
    }
});
