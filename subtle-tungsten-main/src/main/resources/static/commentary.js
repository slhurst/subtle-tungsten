// The commentary feed on the innings page, newest first. The server words each ball (see Commentator); the page adds a
// ball's line only once the replay has got to it.

// How many of the latest overs the feed holds, as many as the page starts with (Commentator.FEED_OVERS)
var COMMENTARY_OVERS = 10;

// Adds the lines for any of these balls, given in the order bowled, that the feed doesn't have yet, and rewords any
// that a review has since changed
function showCommentary(balls) {
    var list = $("#commentaryLines");
    balls.forEach(function (ball) {
        var line = ball.commentary;
        if (!line) {
            return;
        }
        var shown = list.children('[data-over="' + line.over + '"][data-delivery="' + line.delivery + '"]');
        if (shown.length) {
            if (shown.children("div").children().first().text().trim() !== line.text) {
                shown.replaceWith(commentaryItem(line));
            }
            return;
        }
        $("#commentaryEmpty").remove();
        list.prepend(commentaryItem(line));
        list.children().filter(function () {
            return Number(this.dataset.over) <= line.over - COMMENTARY_OVERS;
        }).remove();
    });
}

// Marked up as in partials/commentary.mustache
function commentaryItem(line) {
    var words = $("<div>").append($("<div>").text(line.text), line.callouts.map(function (callout) {
        return $("<div>").addClass("commentary-callout").attr("data-kind", callout.kind).text(callout.text);
    }));
    return $("<li>").addClass("fresh").attr({ "data-over": line.over, "data-delivery": line.delivery })
            .append($("<span>").addClass("commentary-ball").text(line.label), words);
}

// What screen readers are told about a ball: what happened, then any call-outs. The description already covers a wicket
function describeWithCallouts(ball) {
    var callouts = ball.commentary ? ball.commentary.callouts : [];
    return [describeBall(ball)].concat(callouts.filter(function (callout) {
        return callout.kind !== "WICKET";
    }).map(function (callout) {
        return callout.text;
    })).join(". ");
}
