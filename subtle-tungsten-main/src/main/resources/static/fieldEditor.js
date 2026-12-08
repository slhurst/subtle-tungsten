// The dialog for moving single fielders: click a fielder, then somewhere empty. The lists under the picture do the same
// from the keyboard. The counts the restrictions limit are kept up to date, and a field that breaks one can't be
// applied. The server checks again.
function createFieldEditor(apply) {
    // The part of the picture round the bat, where the positions are too close together to tell apart at full size
    var CLOSE_UP = "62 78 76 76";

    var controls, bowlerName, original, positions, selected;
    var zoomed = false;

    function dialog() {
        return document.getElementById("fieldEditor");
    }

    function spot(position) {
        return controls.spots.find(function (s) {
            return s.position === position;
        });
    }

    function count(property) {
        return positions.filter(function (position) {
            return spot(position)[property];
        }).length;
    }

    function move(from, to) {
        positions[positions.indexOf(from)] = to;
        selected = null;
        draw();
    }

    function options(select, spots, chosen) {
        $(select).empty().append(spots.map(function (s) {
            return $("<option>").val(s.position).text(s.label);
        }));
        if (spots.some(function (s) {
            return s.position === chosen;
        })) {
            $(select).val(chosen);
        }
    }

    function draw() {
        var svg = document.getElementById("editorGround");
        svg.setAttribute("viewBox", zoomed ? CLOSE_UP : "0 0 200 200");
        $("#editorZoom").attr("aria-pressed", String(zoomed))
                .text(zoomed ? "Show the whole ground" : "Zoom in on close catchers");
        var group = document.getElementById("editorSpots");
        group.textContent = "";
        controls.spots.forEach(function (s) {
            var at = shotEnd(s);
            var taken = positions.indexOf(s.position) >= 0;
            var dot = svgElement("circle", { cx: at.x, cy: at.y, r: zoomed ? 1.05 : 2.4, "data-position": s.position,
                "class": (taken ? "fielder" : "spot") + (s.position === selected ? " fielder-active" : "") });
            var title = svgElement("title", {});
            title.textContent = s.label;
            dot.appendChild(title);
            group.appendChild(dot);
        });

        var taken = controls.spots.filter(function (s) {
            return positions.indexOf(s.position) >= 0;
        });
        var empty = controls.spots.filter(function (s) {
            return positions.indexOf(s.position) < 0;
        });
        options("#editorFrom", taken, selected || $("#editorFrom").val());
        options("#editorTo", empty, $("#editorTo").val());

        var rules = [
            ["outsideCircle", "Outside the circle", controls.limits.outsideCircle],
            ["legSide", "Leg side", controls.limits.legSide],
            ["behindSquareLeg", "Behind square on the leg side", controls.limits.behindSquareLeg]
        ];
        var broken = false;
        $("#editorCounts").empty().append(rules.map(function (rule) {
            var n = count(rule[0]);
            var over = n > rule[2];
            broken = broken || over;
            // A limit of all of them is no limit
            var text = rule[1] + ": " + n + (rule[2] < positions.length ? " of " + rule[2] : "");
            return $("<li>").toggleClass("text-danger fw-semibold", over).text(text + (over ? " (too many)" : ""));
        }));
        $("#editorApply").prop("disabled", broken);
        $("#editorSelected").text(selected ? "Moving " + spot(selected).label + ": choose where to."
                : "Click a fielder, then where to put them.");
    }

    function close() {
        var element = dialog();
        if (element && element.open) {
            element.close();
        }
    }

    $(function () {
        $("#editorSpots").on("click", "circle", function () {
            var position = this.getAttribute("data-position");
            if (positions.indexOf(position) >= 0) {
                selected = selected === position ? null : position;
                draw();
            } else if (selected) {
                move(selected, position);
            }
        });
        $("#editorMove").on("click", function () {
            move($("#editorFrom").val(), $("#editorTo").val());
        });
        $("#editorZoom").on("click", function () {
            zoomed = !zoomed;
            draw();
        });
        $("#editorReset").on("click", function () {
            positions = original.slice();
            selected = null;
            draw();
        });
        $("#editorCancel").on("click", close);
        $("#editorApply").on("click", function () {
            close();
            // Applying an unmoved field would only mark it as the user's own
            if (positions.slice().sort().join() !== original.slice().sort().join()) {
                apply(positions, controls.bowlers[bowlerName].field.preset, bowlerName);
            }
        });
    });

    return {
        open: function (fieldControls, bowler) {
            controls = fieldControls;
            bowlerName = bowler;
            original = controls.bowlers[bowler].field.fielders.map(function (fielder) {
                return fielder.position;
            });
            positions = original.slice();
            selected = null;
            draw();
            dialog().showModal();
        },
        close: close
    };
}
