// The pages' scripts are plain browser scripts, with no modules and no bundler, so a test runs one in a context of its
// own, with stand-ins for what it expects of a browser. Its top-level names are then properties of that context.
const fs = require("node:fs");
const path = require("node:path");
const vm = require("node:vm");

const STATIC = path.join(__dirname, "../../main/resources/static");

function load(script, globals = {}) {
    const context = vm.createContext({ ...globals });
    const file = path.join(STATIC, script);
    vm.runInContext(fs.readFileSync(file, "utf8"), context, { filename: file });
    return context;
}

// What a script builds belongs to its context, so its arrays and objects aren't strictly equal to a test's
function plain(value) {
    return JSON.parse(JSON.stringify(value));
}

module.exports = { load, plain };
