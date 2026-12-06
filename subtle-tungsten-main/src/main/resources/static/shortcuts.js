// Single-key shortcuts for the innings page. Each presses the control it stands for, so does nothing while that control
// is disabled or out of sight. They can be switched off, as single keys are easily set off by accident, e.g. by speech
// input.

// overs.stop() stops several overs being played, if they are
function setUpShortcuts(overs) {
    // Storage can be unavailable, e.g. in a private window, in which case the choice lasts for the page only
    var on = true;
    try {
        on = localStorage.getItem("shortcuts") !== "off";
    } catch (e) {
        // Leave them on until the user switches them off
    }

    var help = document.getElementById("shortcutsDialog");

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

    function showHelp() {
        help.showModal();
    }

    var keys = {
        n: next,
        p: function () {
            press("#playOvers");
        },
        s: function () {
            press("#skipReplay");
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
        },
        "1": function () {
            aggression("strikerAttack");
        },
        "2": function () {
            aggression("strikerNeutral");
        },
        "3": function () {
            aggression("strikerDefend");
        },
        "?": showHelp
    };

    $(document).on("keydown", function (e) {
        if (e.ctrlKey || e.metaKey || e.altKey || e.originalEvent.repeat || $("dialog[open]").length) {
            return;
        }
        if (e.key === "Escape") {
            overs.stop();
            return;
        }
        // Keys typed into a field or a list of options belong to it. Radio buttons make no use of letters
        if (!on || $(e.target).is("select, textarea, input:not([type=radio]):not([type=checkbox]), [contenteditable=true]")) {
            return;
        }
        var action = keys[e.key.toLowerCase()];
        if (action) {
            e.preventDefault();
            action();
        }
    });

    // A list of options doesn't submit its form on Enter by itself
    $("#nextBatter").on("keydown", function (e) {
        if (e.key === "Enter") {
            e.preventDefault();
            press("#sendBatter");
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
