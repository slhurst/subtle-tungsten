// The saves the server made for this run
const fs = require("node:fs");

module.exports = async function () {
    fs.rmSync(process.env.E2E_DATA, { recursive: true, force: true });
};
