// Shows how the innings is going: the partnership, the last overs, the conditions, the fall of wickets and the charts.
// app.js hands over each state reply's insight along with the scorecard, so none of it runs ahead of a replay.

// The latest insight shown, which the charts are drawn from
var latestInsight = null;

// The legal balls in one of the format's overs, which is five in the hundred
function ballsPerOver() {
    return latestInsight && latestInsight.ballsPerOver || 6;
}

function renderInsight(insight) {
    if (!insight) {
        return;
    }
    latestInsight = insight;
    renderPartnership(insight.partnership);
    renderConditions(insight.conditions);
    renderRecentOvers(insight.recentOvers);
    renderFallOfWickets(insight.fallOfWickets);
    $(".chart[data-chart]").each(function () {
        renderChart(this);
    });
    $("#insight").removeClass("hidden");
    // Absent where this script runs without winChance.js, as in its tests
    if (typeof winChance !== "undefined") {
        winChance.refresh();
    }
}

function counted(n, noun) {
    return n + " " + noun + (n === 1 ? "" : "s");
}

function renderPartnership(partnership) {
    if (!partnership) {
        $("#partnershipTotal").text("Waiting for the new batter");
        $("#partnershipShares").text("");
        return;
    }
    $("#partnershipTotal").text(counted(partnership.runs, "run") + " from " + counted(partnership.balls, "ball"));
    var extras = partnership.runs;
    var shares = partnership.batters.map(function (b) {
        extras -= b.runs;
        return b.name + " " + b.runs + " (" + b.balls + ")";
    });
    if (extras) {
        shares.push("extras " + extras);
    }
    $("#partnershipShares").text(shares.join(" · "));
}

function renderConditions(conditions) {
    // A Test has no phases
    $("#phaseName, #phaseDetail").toggleClass("hidden", !conditions.phase);
    $("#phaseName").text(conditions.phase || "");
    $("#phaseDetail").text(conditions.phaseDetail || "");
    $("#pitchName").text(conditions.pitch);
    $("#pitchDetail").text(conditions.pitchDetail);
    $("#ballName").text(conditions.ball);
    $("#ballDetail").text(conditions.ballDetail);
    $("#weatherName").text(conditions.weather);
    $("#weatherDetail").text(conditions.weatherDetail);
    // Nothing is said of a calm
    $("#windName, #windDetail").toggleClass("hidden", !conditions.wind);
    $("#windName").text(conditions.wind || "");
    $("#windDetail").text(conditions.windDetail || "");
    $("#groundName").text(conditions.ground);
    $("#groundDetail").text(conditions.groundDetail);
}

function renderRecentOvers(overs) {
    $("#recentOvers").toggleClass("hidden", overs.length === 0);
    var total = function (field) {
        return overs.reduce(function (sum, over) {
            return sum + over[field];
        }, 0);
    };
    $("#recentTotal").text((overs.length === 1 ? "1 over: " : overs.length + " overs: ")
            + counted(total("runs"), "run") + ", " + counted(total("wickets"), "wicket"));
    // Latest first
    $("#recentRows").empty().append(overs.slice().reverse().map(function (over) {
        var balls = $("<span>").addClass("recent-balls");
        over.balls.forEach(function (ball) {
            // The spaces keep the balls apart when read aloud or copied
            balls.append($("<span>").toggleClass("wicket", /W$/.test(ball))
                    .toggleClass("boundary", ball === "4" || ball === "6").text(ball), " ");
        });
        return $("<li>").append(
            $("<span>").addClass("recent-bowler").text("Over " + over.over + (over.finished ? "" : " (so far)")
                    + ", " + over.bowler),
            $("<span>").addClass("recent-runs").text(counted(over.runs, "run")),
            balls);
    }));
}

function renderFallOfWickets(wickets) {
    $("#noWickets").toggleClass("hidden", wickets.length > 0);
    $("#fallOfWickets").toggleClass("hidden", wickets.length === 0);
    $("#wicketRows").empty().append(wickets.map(function (w) {
        return $("<tr>").append(
            $("<td>").addClass("fw-semibold").text(w.score + "/" + w.wicket),
            $("<td>").text(w.batter),
            $("<td>").addClass("text-end").text(w.overs),
            $("<td>").addClass("text-end").text(w.partnership));
    }));
}

// The two charts differ only in what they plot against the overs
var CHARTS = {
    worm: {
        // The worm starts from nothing, whereas there's no run rate before a ball is bowled
        fromZero: true,
        value: function (point) {
            return point.runs;
        },
        text: function (point) {
            return point.runs + "/" + point.wickets;
        },
        wickets: true,
        target: true
    },
    rate: {
        fromZero: false,
        value: function (point) {
            return point.runs * ballsPerOver() / point.balls;
        },
        text: function (point) {
            return (point.runs * ballsPerOver() / point.balls).toFixed(2);
        },
        wickets: false,
        target: false
    }
};

// The innings as the lines of a chart. A side keeps its colour, and its second innings is dashed
function chartSeries(chart) {
    var twice = latestInsight.inningses.some(function (i) {
        return i.secondInnings;
    });
    return latestInsight.inningses.map(function (innings) {
        var points = innings.points.filter(function (p) {
            return chart.fromZero || p.balls > 0;
        });
        return {
            name: innings.team + (twice ? (innings.secondInnings ? ", 2nd inns" : ", 1st inns") : ""),
            cls: (innings.opponents ? "series-them" : "series-you") + (innings.secondInnings ? " series-second" : ""),
            // By the over: the first entry is the first over
            overs: innings.points,
            points: (chart.fromZero ? [{ balls: 0, runs: 0, wickets: 0, overWickets: 0 }] : []).concat(points)
        };
    });
}

function svg(tag, attributes, text) {
    var element = document.createElementNS("http://www.w3.org/2000/svg", tag);
    Object.keys(attributes).forEach(function (name) {
        element.setAttribute(name, attributes[name]);
    });
    if (text !== undefined) {
        element.textContent = text;
    }
    return element;
}

// A round step that splits 0 to max into about `count` parts
function tickStep(max, count) {
    var rough = max / count;
    var power = Math.pow(10, Math.floor(Math.log10(rough)));
    var step = [1, 2, 5, 10].find(function (s) {
        return s * power >= rough;
    }) * power;
    return Math.max(1, step);
}

function renderChart(container) {
    if (!latestInsight) {
        return;
    }
    var chart = CHARTS[container.dataset.chart];
    var series = chartSeries(chart);
    renderLegend($(container).find(".chart-legend"), series);
    renderTable($(container).find(".chart-table"), chart, series);
    drawPlot($(container).find(".chart-plot")[0], $(container).find(".chart-readout"), chart, series);
}

function renderLegend(legend, series) {
    // A single line needs no key
    legend.empty().toggleClass("hidden", series.length < 2).append(series.map(function (s) {
        var key = svg("svg", { width: 20, height: 8, "aria-hidden": "true" });
        key.appendChild(svg("line", { x1: 0, y1: 4, x2: 20, y2: 4, "class": "chart-line " + s.cls }));
        return $("<li>").addClass("list-inline-item").append(key, " ", document.createTextNode(s.name));
    }));
}

function renderTable(holder, chart, series) {
    var overs = Math.max.apply(null, series.map(function (s) {
        return s.overs.length;
    }));
    var head = $("<tr>").append($("<th>").text("Over"), series.map(function (s) {
        return $("<th>").addClass("text-end").text(s.name);
    }));
    var rows = [];
    for (var i = 0; i < overs; i++) {
        rows.push($("<tr>").append($("<td>").text(i + 1), series.map(function (s) {
            var point = s.overs[i];
            return $("<td>").addClass("text-end").text(point && (chart.fromZero || point.balls) ? chart.text(point) : "");
        })));
    }
    holder.empty().append($("<table>").addClass("table table-sm mb-0")
            .append($("<thead>").append(head), $("<tbody>").append(rows)));
}

function drawPlot(plot, readout, chart, series) {
    readout.text("");
    $(plot).empty().off(".chart");
    var width = plot.clientWidth;
    // A tab that isn't showing has no width; it's drawn when it gets one
    if (!width) {
        return;
    }
    var height = 240;
    var margin = { top: 12, right: 44, bottom: 34, left: 34 };
    var all = [].concat.apply([], series.map(function (s) {
        return s.points;
    }));
    var maxOvers = Math.max.apply(null, [latestInsight.scheduledOvers || 10].concat(all.map(function (p) {
        return p.balls / ballsPerOver();
    })));
    var target = chart.target ? latestInsight.target : null;
    var highest = Math.max.apply(null, [chart.fromZero ? 20 : 6, target || 0].concat(all.map(chart.value)));
    var yStep = tickStep(highest, 4);
    var maxValue = Math.ceil(highest / yStep) * yStep;
    var x = function (overs) {
        return margin.left + overs / maxOvers * (width - margin.left - margin.right);
    };
    var y = function (value) {
        return height - margin.bottom - value / maxValue * (height - margin.top - margin.bottom);
    };

    var root = svg("svg", { width: width, height: height, "aria-hidden": "true" });
    var add = function (tag, attributes, text) {
        return root.appendChild(svg(tag, attributes, text));
    };
    for (var value = 0; value <= maxValue; value += yStep) {
        add("line", { x1: margin.left, x2: width - margin.right, y1: y(value), y2: y(value), "class": "chart-grid" });
        add("text", { x: margin.left - 6, y: y(value) + 4, "text-anchor": "end" }, value);
    }
    var xStep = tickStep(maxOvers, width < 400 ? 5 : 8);
    for (var over = 0; over <= maxOvers; over += xStep) {
        add("text", { x: x(over), y: height - margin.bottom + 16, "text-anchor": "middle" }, over);
    }
    add("text", { x: (margin.left + width - margin.right) / 2, y: height - 4, "text-anchor": "middle" }, "Overs");
    if (target) {
        add("line", { x1: margin.left, x2: width - margin.right, y1: y(target), y2: y(target), "class": "chart-target" });
        add("text", { x: margin.left + 4, y: y(target) - 4 }, "Target " + target);
    }

    series.forEach(function (s, index) {
        if (!s.points.length) {
            return;
        }
        add("polyline", {
            "class": "chart-line " + s.cls,
            points: s.points.map(function (p) {
                return x(p.balls / ballsPerOver()) + "," + y(chart.value(p));
            }).join(" ")
        });
        if (chart.wickets) {
            s.points.filter(function (p) {
                return p.overWickets > 0;
            }).forEach(function (p) {
                add("circle", { cx: x(p.balls / ballsPerOver()), cy: y(chart.value(p)), r: 4, "class": "chart-dot " + s.cls });
            });
        }
        // Only the latest innings is labelled; the readout and the table have the rest
        if (index === series.length - 1) {
            var last = s.points[s.points.length - 1];
            add("circle", { cx: x(last.balls / ballsPerOver()), cy: y(chart.value(last)), r: 4, "class": "chart-dot " + s.cls });
            if (last.balls) {
                add("text", { x: x(last.balls / ballsPerOver()) + 7, y: y(chart.value(last)) - 4, "class": "chart-value" },
                        chart.fromZero ? last.runs : chart.text(last));
            }
        }
    });

    var cursor = add("line", { y1: margin.top, y2: height - margin.bottom, "class": "chart-cursor", visibility: "hidden" });
    plot.appendChild(root);

    var overs = Math.max.apply(null, series.map(function (s) {
        return s.overs.length;
    }));
    var selected = 0;
    // Describes every innings after the given over, counting from 1, and marks it on the chart
    var select = function (number) {
        if (!overs) {
            return;
        }
        selected = Math.min(Math.max(number, 1), overs);
        var at = x(Math.min(selected, maxOvers));
        cursor.setAttribute("x1", at);
        cursor.setAttribute("x2", at);
        cursor.setAttribute("visibility", "visible");
        var parts = series.filter(function (s) {
            var point = s.overs[selected - 1];
            return point && (chart.fromZero || point.balls);
        }).map(function (s) {
            return s.name + " " + chart.text(s.overs[selected - 1]);
        });
        readout.text("After over " + selected + ": " + parts.join("; "));
    };
    var point = function (e) {
        var offset = e.clientX - root.getBoundingClientRect().left;
        select(Math.round((offset - margin.left) / (width - margin.left - margin.right) * maxOvers));
    };
    $(plot).on("pointermove.chart pointerdown.chart", function (e) {
        point(e.originalEvent);
    }).on("keydown.chart", function (e) {
        var move = { ArrowLeft: -1, ArrowRight: 1 }[e.key];
        if (move) {
            e.preventDefault();
            // The first press shows the latest over
            select(selected ? selected + move : overs);
        }
    });
}

$(function () {
    // Draws a chart when its tab is first shown, and again whenever the width changes, e.g. on turning a phone
    var widths = new WeakMap();
    var observer = new ResizeObserver(function (entries) {
        entries.forEach(function (entry) {
            var width = Math.round(entry.contentRect.width);
            // Hiding a tab counts as a change too: the chart may be out of date by the time it's shown again
            var changed = widths.get(entry.target) !== width;
            widths.set(entry.target, width);
            if (width && changed) {
                renderChart($(entry.target).closest(".chart")[0]);
            }
        });
    });
    $(".chart[data-chart] .chart-plot").each(function () {
        observer.observe(this);
    });
});
