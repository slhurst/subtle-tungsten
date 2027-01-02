// The team sheet's line of how the side stands as the user changes it: how many are in the XI, the keeper, the captain
// and the overseas players, and what would stop it being saved. A place given to two players is marked on both. The
// server checks the side again when it's saved, so this only saves the user a refusal.

// Each row as the sheet has it: the player's name, the place chosen for them ("" for none, "R" for a reserve, or a
// batting place), whether they're overseas, whether they're chosen to keep wicket or to captain,
// and whether they're the club captain, who captains whenever they play
// size is how many the side has: eleven, or as many as can play
function summariseSheet(rows, maxOverseas, size) {
    var XI = size || 11;
    var inSide = rows.filter(function (row) {
        return /^\d+$/.test(row.place);
    });
    var taken = {};
    inSide.forEach(function (row) {
        taken[row.place] = (taken[row.place] || 0) + 1;
    });
    var duplicates = Object.keys(taken).filter(function (place) {
        return taken[place] > 1;
    }).map(Number).sort(function (a, b) {
        return a - b;
    });
    var keeper = rows.find(function (row) {
        return row.keeper;
    });
    var captain = rows.find(function (row) {
        return row.captain;
    });
    var clubCaptain = inSide.find(function (row) {
        return row.clubCaptain;
    });
    var overseas = inSide.filter(function (row) {
        return row.overseas;
    }).length;
    var problems = [];
    if (inSide.length !== XI) {
        problems.push(inSide.length + " picked to bat, not " + XI);
    }
    duplicates.forEach(function (place) {
        problems.push("two bat at " + place);
    });
    if (!keeper || inSide.indexOf(keeper) < 0) {
        problems.push("no wicketkeeper in the XI");
    }
    if (captain && inSide.indexOf(captain) < 0) {
        problems.push(captain.name + " captains but isn't in the XI");
    }
    if (captain && clubCaptain && captain !== clubCaptain) {
        problems.push(clubCaptain.name + " is club captain, so must captain if they play");
    }
    if (overseas > maxOverseas) {
        problems.push(overseas + " overseas players, more than " + maxOverseas);
    }
    return {
        size: XI,
        batters: inSide.length,
        duplicates: duplicates,
        keeper: keeper && inSide.indexOf(keeper) >= 0 ? keeper.name : null,
        captain: captain && inSide.indexOf(captain) >= 0 ? captain.name : null,
        overseas: overseas,
        problems: problems
    };
}

// The summary in words
function describeSheet(summary, maxOverseas) {
    var said = "XI: " + summary.batters + " of " + summary.size + " · Keeper: " + (summary.keeper || "none")
        + " · Captain: " + (summary.captain || "the selectors' choice") + " · Overseas: " + summary.overseas
        + " of " + maxOverseas;
    return summary.problems.length ? said + ". To fix: " + summary.problems.join("; ") + "." : said + ".";
}

function watchTeamSheet(form) {
    var summaryLine = document.getElementById("sheetSummary");
    var maxOverseas = Number(form.getAttribute("data-max-overseas"));
    var size = Number(form.getAttribute("data-size"));
    var clubCaptain = form.getAttribute("data-club-captain");

    function rows() {
        return Array.prototype.map.call(form.querySelectorAll("tr[data-player]"), function (tr) {
            var place = tr.querySelector("select.st-place");
            var keeper = tr.querySelector("input[name=keeper]");
            var captain = tr.querySelector("input[name=captain]");
            return {
                element: tr,
                select: place,
                name: tr.getAttribute("data-name"),
                place: place ? place.value : "",
                overseas: tr.getAttribute("data-overseas") === "true",
                keeper: !!(keeper && keeper.checked),
                captain: !!(captain && captain.checked),
                clubCaptain: clubCaptain !== null && tr.getAttribute("data-player") === clubCaptain
            };
        });
    }

    function update() {
        var all = rows();
        var summary = summariseSheet(all, maxOverseas, size);
        all.forEach(function (row) {
            if (row.select) {
                row.select.classList.toggle("is-invalid", summary.duplicates.indexOf(Number(row.place)) >= 0);
            }
        });
        summaryLine.textContent = describeSheet(summary, maxOverseas);
        summaryLine.classList.toggle("text-danger", summary.problems.length > 0);
        summaryLine.hidden = false;
    }

    form.addEventListener("change", update);
    update();
}

if (typeof document !== "undefined" && document.getElementById) {
    var sheet = document.getElementById("pickForm");
    if (sheet) {
        watchTeamSheet(sheet);
    }
}
