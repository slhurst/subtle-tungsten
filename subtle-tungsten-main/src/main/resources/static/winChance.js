// The chances of each result over a match (docs/win-probability.md), on the worm's tab of the innings page and on the
// end page. The server works them out when asked, which can take a moment, so they're only asked for where they show.

(function () {
    var SVG = "http://www.w3.org/2000/svg";
    var latest = null;
    var asked = null;
    var wanted = false;

    function element(tag, attributes, text) {
        var made = document.createElementNS(SVG, tag);
        Object.keys(attributes).forEach(function (name) {
            made.setAttribute(name, attributes[name]);
        });
        if (text !== undefined) {
            made.textContent = text;
        }
        return made;
    }

    // Asks for the chances, unless the chart is out of sight. A request made while one is waiting follows it
    function refresh() {
        var panel = $("#winChance");
        if (!panel.length || !panel.width()) {
            return;
        }
        if (asked) {
            wanted = true;
            return;
        }
        asked = $.getJSON("/match/chances", { matchId: panel.attr("data-match-id") || $("body").data("matchId") })
                .done(function (report) {
                    latest = report;
                    draw();
                })
                .always(function () {
                    asked = null;
                    if (wanted) {
                        wanted = false;
                        refresh();
                    }
                });
    }

    function sides() {
        var drawn = latest.points.some(function (p) {
            return p.draw > 0;
        });
        return [{ key: "win", name: latest.us, cls: "series-you" }, { key: "loss", name: latest.them, cls: "series-them" }]
                .concat(drawn ? [{ key: "draw", name: "Draw", cls: "series-draw" }] : []);
    }

    function draw() {
        var panel = $("#winChance");
        if (!latest || !latest.points.length) {
            return;
        }
        panel.removeClass("hidden");
        var series = sides();
        var now = latest.points[latest.points.length - 1];
        panel.find(".chart-readout").text(series.map(function (s) {
            return s.name + " " + now[s.key] + "%";
        }).join(", "));
        panel.find(".chart-legend").empty().append(series.map(function (s) {
            var key = element("svg", { width: 20, height: 8, "aria-hidden": "true" });
            key.appendChild(element("line", { x1: 0, y1: 4, x2: 20, y2: 4, "class": "chart-line " + s.cls }));
            return $("<li>").addClass("list-inline-item").append(key, " ", document.createTextNode(s.name));
        }));
        $("#turningPoint").toggleClass("hidden", !latest.turningPoint).find("span").text(latest.turningPoint || "");
        panel.find(".chart-table").empty().append($("<table>").addClass("table table-sm mb-0").append(
            $("<thead>").append($("<tr>").append($("<th>").text("Overs"), series.map(function (s) {
                return $("<th>").addClass("text-end").text(s.name);
            }))),
            $("<tbody>").append(latest.points.map(function (p) {
                return $("<tr>").append($("<td>").text(Math.round(p.overs * 10) / 10), series.map(function (s) {
                    return $("<td>").addClass("text-end").text(p[s.key] + "%");
                }));
            }))));
        plot(panel.find(".chart-plot")[0], series);
    }

    function plot(holder, series) {
        $(holder).empty();
        var width = holder.clientWidth;
        if (!width) {
            return;
        }
        var height = 200;
        var margin = { top: 8, right: 12, bottom: 34, left: 34 };
        var overs = Math.max(1, latest.points[latest.points.length - 1].overs);
        var x = function (value) {
            return margin.left + value / overs * (width - margin.left - margin.right);
        };
        var y = function (percent) {
            return height - margin.bottom - percent / 100 * (height - margin.top - margin.bottom);
        };
        var root = element("svg", { width: width, height: height, "aria-hidden": "true" });
        [0, 25, 50, 75, 100].forEach(function (percent) {
            root.appendChild(element("line", { x1: margin.left, x2: width - margin.right, y1: y(percent),
                y2: y(percent), "class": "chart-grid" }));
            root.appendChild(element("text", { x: margin.left - 6, y: y(percent) + 4, "text-anchor": "end" },
                    percent + "%"));
        });
        root.appendChild(element("text", { x: (margin.left + width - margin.right) / 2, y: height - 8,
            "text-anchor": "middle" }, "Overs of the match"));
        root.appendChild(element("text", { x: width - margin.right, y: height - 8, "text-anchor": "end" },
                Math.round(overs)));
        series.forEach(function (s) {
            root.appendChild(element("polyline", { "class": "chart-line " + s.cls,
                points: latest.points.map(function (p) {
                    return x(p.overs) + "," + y(p[s.key]);
                }).join(" ") }));
        });
        holder.appendChild(root);
    }

    window.winChance = { refresh: refresh };

    $(function () {
        // Drawn when first shown, such as by opening its tab, and again when the width changes
        var shown = 0;
        var panel = $("#winChance");
        if (!panel.length) {
            return;
        }
        new ResizeObserver(function (entries) {
            var width = Math.round(entries[0].contentRect.width);
            if (width && width !== shown) {
                if (latest && shown) {
                    draw();
                } else {
                    refresh();
                }
            }
            shown = width;
        }).observe(panel.parent()[0]);
    });
})();
