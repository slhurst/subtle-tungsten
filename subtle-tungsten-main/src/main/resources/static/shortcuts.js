// Single-key shortcuts for the innings page, and what they share with the career's (careerShortcuts.js). Each presses the
// control it stands for, so does nothing while that control is disabled or out of sight. They can be switched off, as
// single keys are easily set off by accident, e.g. by speech input.

// Listens for a page's keys, for its list of them (?) and for the switch that turns them off, which is one choice for
// every page. keys: what each does, by its key in lower case. escape: what Escape does, if anything, which isn't
// switched off with the rest
function listenForKeys(keys, escape) {
    // Storage can be unavailable, e.g. in a private window, in which case the choice lasts for the page only
    var on = true;
    try {
        on = localStorage.getItem("shortcuts") !== "off";
    } catch (e) {
        // Leave them on until the user switches them off
    }

    var help = document.getElementById("shortcutsDialog");

    function showHelp() {
        help.showModal();
    }

    $(document).on("keydown", function (e) {
        if (e.ctrlKey || e.metaKey || e.altKey || e.originalEvent.repeat || $("dialog[open]").length) {
            return;
        }
        if (e.key === "Escape") {
            if (escape) {
                escape();
            }
            return;
        }
        // Keys typed into a field or a list of options belong to it. Radio buttons make no use of letters
        if (!on || $(e.target).is("select, textarea, input:not([type=radio]):not([type=checkbox]), [contenteditable=true]")) {
            return;
        }
        var action = e.key === "?" ? showHelp : keys[e.key.toLowerCase()];
        if (action) {
            e.preventDefault();
            action();
        }
    });

    $("#showShortcuts").on("click", showHelp);
    $("#shortcutsOn").prop("checked", on).on("change", function () {
        on = this.checked;
        try {
            localStorage.setItem("shortcuts", on ? "on" : "off");
        } catch (e) {
            // The choice isn't remembered, but still applies to this page
        }
    });
}

// overs.stop() stops auto-play, if it is running
function setUpShortcuts(overs) {
    // Invisible controls, such as Skip when there's no replay, count as out of sight too
    function usable(selector) {
        return $(selector).filter(":visible:enabled").not(".invisible");
    }

    function press(selector) {
        var control = usable(selector);
        control.trigger("click");
        return control.length > 0;
    }

    // N moves play on, whatever that means just now
    function next() {
        if (!press("#resumePlay") && !press("#bowlNextOver") && !press("#sendBowler")) {
            usable("#nextBatter").trigger("focus");
        }
    }

    function chooseBowler() {
        var bowlers = $("input[name=bowler]:enabled");
        if (bowlers.length && $("#bowlerList").is(":visible")) {
            $("#bowlerList").prop("open", true);
            var checked = bowlers.filter(":checked");
            (checked.length ? checked : bowlers.first()).trigger("focus");
        }
    }

    // The radio buttons themselves are drawn by their labels, so visibility is judged by the group
    function aggression(id) {
        var input = $("#" + id).filter(":enabled");
        if (input.length && !input.prop("checked") && input.closest(".aggression").is(":visible:not(.invisible)")) {
            input.prop("checked", true).trigger("change");
        }
    }

    // On the bowling page the numbers pick the field instead, in the order its buttons are shown
    function field(number) {
        var input = $("#fieldPresets input").eq(number - 1).filter(":enabled");
        if (input.length && !input.prop("checked") && $("#fieldPresets").is(":visible")) {
            input.prop("checked", true).trigger("change");
        }
    }

    var keys = {
        n: next,
        p: function () {
            press("#playOvers");
        },
        // A moment watched again has only its own button, as no replay is in progress then
        s: function () {
            if (!press("#skipReplay")) {
                press("#momentSkip");
            }
        },
        d: function () {
            press("#declare");
        },
        b: chooseBowler,
        r: function () {
            press("#takeReview");
        },
        a: function () {
            press("#acceptDecision");
        }
    };

    // Each page has only one of the two for a number to act on
    var aggressions = ["strikerAttack", "strikerNeutral", "strikerDefend"];
    [1, 2, 3, 4, 5, 6, 7, 8, 9].forEach(function (number) {
        keys[number] = function () {
            if (number <= aggressions.length) {
                aggression(aggressions[number - 1]);
            }
            field(number);
        };
    });

    listenForKeys(keys, function () {
        overs.stop();
    });

    // A list of options doesn't submit its form on Enter by itself
    $("#nextBatter").on("keydown", function (e) {
        if (e.key === "Enter") {
            e.preventDefault();
            press("#sendBatter");
        }
    });
}
