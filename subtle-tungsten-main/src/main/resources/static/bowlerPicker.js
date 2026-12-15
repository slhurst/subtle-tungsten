// The list the user picks their side's next bowler from, with each one's figures, overs left and tiredness. The server
// works all of that out (see PlayControls); this draws it, and shows who is chosen above the list. On a page where the
// user's side is batting there's no list, and all of this does nothing.
function createBowlerPicker() {
    function chosenInput() {
        return $("input[name=bowler]:checked");
    }

    function showChosen() {
        var row = chosenInput().closest(".bowler-option");
        $("#chosenBowler").text(chosenInput().val() || "");
        $("#chosenBowlerDetail").text(row.length
                ? row.find(".bowler-ability").text() + " · " + row.find(".bowler-figures").text() + " · " + row.find(".bowler-tiredness").text() : "");
    }

    function span(cls, text) {
        return $("<span>").addClass(cls).text(text || "");
    }

    // The same as the rows in bowlerPicker.mustache
    function row(bowler) {
        var input = $("<input>").addClass("form-check-input flex-shrink-0")
                .attr({ type: "radio", name: "bowler", value: bowler.name })
                .prop("checked", bowler.offered);
        if (bowler.unavailable) {
            input.attr("data-unavailable", "true");
        }
        var name = $("<span>").append(span("fw-semibold", bowler.name));
        if (bowler.suggested) {
            name.append(" ", span("badge text-bg-st", "Captain's pick"));
        }
        var gauge = span("tiredness-gauge").attr("aria-hidden", "true")
                .append($("<span>").css("width", bowler.tirednessPercent + "%"));
        // The spaces keep the parts of the radio button's name apart for screen readers
        return $("<label>").addClass("list-group-item list-group-item-action d-flex gap-2 bowler-option")
                .toggleClass("unavailable", !!bowler.unavailable)
                .append(input, span("flex-grow-1").append(
                        span("d-flex justify-content-between gap-2")
                                .append(name, " ", span("bowler-figures", bowler.figures)), " ",
                        span("d-flex justify-content-between gap-2 small text-body-secondary")
                                .append($("<span>").append(span("bowler-type", bowler.type), " · ",
                                        span("bowler-ability", "Bowling " + bowler.ability)), " ",
                                        $("<span>").text(bowler.unavailable || bowler.oversLeft || "")), " ",
                        span("d-flex align-items-center gap-2 small")
                                .append(gauge, span("bowler-tiredness", bowler.tiredness))));
    }

    // Scrolls the list, but not the page, so that the chosen bowler can be seen
    function reveal() {
        var list = $("#bowlers")[0];
        var chosen = chosenInput().closest(".bowler-option")[0];
        if (list && chosen) {
            var above = chosen.getBoundingClientRect().top - list.getBoundingClientRect().top;
            var below = above + chosen.offsetHeight - list.clientHeight;
            if (above < 0) {
                list.scrollTop += above;
            } else if (below > 0) {
                list.scrollTop += below;
            }
        }
    }

    function narrow() {
        return window.matchMedia("(max-width: 991.98px)").matches;
    }

    return {
        start: function () {
            if (narrow()) {
                $("#bowlerList").prop("open", false);
            }
            $("#bowlers").on("change", "input", showChosen)
                    // A tap makes the choice, so the list can get out of the way. Arrow keys also fire a click, but
                    // with no count of clicks, and mustn't close it
                    .on("click", ".bowler-option:not(.unavailable)", function (e) {
                        if (narrow() && e.originalEvent && e.originalEvent.detail > 0) {
                            $("#bowlerList").prop("open", false);
                        }
                    });
            $("#bowlerList").on("toggle", reveal);
            showChosen();
            reveal();
        },

        // keepChoice: leave the user's choice as it is, rather than going back to the bowler offered
        render: function (controls, keepChoice) {
            var list = $("#bowlers");
            if (!controls || !list.length) {
                return;
            }
            var scrolled = list.scrollTop();
            var chosen = keepChoice && chosenInput().val();
            list.empty().append(controls.bowlers.map(row)).scrollTop(scrolled);
            if (chosen) {
                list.find("input").filter(function () {
                    return this.value === chosen;
                }).prop("checked", true);
            }
            showChosen();
            reveal();
        },

        // Keeps those who can't bowl the next over disabled, whatever else has been enabled
        restrict: function () {
            $("input[name=bowler][data-unavailable]").prop("disabled", true);
        },

        chosen: function () {
            return chosenInput().val() || null;
        }
    };
}
