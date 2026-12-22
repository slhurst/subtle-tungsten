// Shows the hub's dialog of the club and competition records broken since the user last saw it (docs/record-books.md,
// "Breaking a record"), once: after a simulated fixture, or the weeks Continue played. The server lists this season's
// and last season's, each with when it was set (its stamp, the season times a hundred and the week), and this
// remembers the latest stamp shown. Storage can be unavailable, e.g. in a private window, when it's never shown:
// better never than every time the hub is opened. Without scripts it isn't shown either, and the records are still in
// the news and on the records page.

// The stamps of the records not yet seen, given the latest seen, or null if none has been: then only the latest
// week's are new, as a career's first visit, or one in a new browser, needn't go over the whole season
function unseenStamps(stamps, seen) {
    if (!stamps.length) {
        return [];
    }
    var latest = Math.max.apply(null, stamps);
    var after = seen === null || isNaN(seen) ? latest - 1 : seen;
    return stamps.filter(function (stamp) {
        return stamp > after;
    });
}

(function () {
    var dialog = document.getElementById("recordsDialog");
    if (!dialog || typeof dialog.showModal !== "function") {
        return;
    }
    var key = dialog.dataset.key;
    var seen;
    try {
        seen = localStorage.getItem(key);
    } catch (e) {
        return;
    }
    var items = Array.prototype.slice.call(dialog.querySelectorAll("[data-stamp]"));
    var stamps = items.map(function (item) {
        return Number(item.dataset.stamp);
    });
    var unseen = unseenStamps(stamps, seen === null ? null : Number(seen));
    if (!unseen.length) {
        return;
    }
    items.forEach(function (item) {
        item.hidden = unseen.indexOf(Number(item.dataset.stamp)) < 0;
    });
    try {
        localStorage.setItem(key, String(Math.max.apply(null, stamps)));
    } catch (e) {
        return;
    }
    document.getElementById("recordsClose").addEventListener("click", function () {
        dialog.close();
    });
    dialog.showModal();
})();
