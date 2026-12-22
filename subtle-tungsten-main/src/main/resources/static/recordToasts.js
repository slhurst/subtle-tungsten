// Tells the user of the career records a ball broke as it's shown on the innings page (docs/record-books.md,
// "Breaking a record"): a toast for each, in a live region so that a screen reader hears of it too, which goes by
// itself after a while or when it's closed. The server says what each ball broke. This listens for ballsShown, so a
// ball played in 3D first only tells of its record once its result is shown, and play goes on the same without it.

// How long a toast stays up, in ms
var RECORD_TOAST_TIME = 9000;

// The records broken by the balls of an over that have just been shown, from `from` up to `to`, each in a sentence
function recordsBroken(balls, from, to) {
    return balls.slice(from, to).reduce(function (lines, ball) {
        return lines.concat(ball.records || []);
    }, []);
}

function showRecordToast(line) {
    var host = document.getElementById("recordToasts");
    if (!host) {
        return;
    }
    var toast = document.createElement("div");
    toast.className = "record-toast alert alert-warning shadow-sm d-flex align-items-start gap-2 mb-2";
    var text = document.createElement("div");
    var title = document.createElement("strong");
    title.textContent = "Record! ";
    text.appendChild(title);
    text.appendChild(document.createTextNode(line));
    var close = document.createElement("button");
    close.type = "button";
    close.className = "btn-close ms-auto";
    close.setAttribute("aria-label", "Dismiss");
    toast.appendChild(text);
    toast.appendChild(close);
    host.appendChild(toast);
    var timer = setTimeout(remove, RECORD_TOAST_TIME);

    function remove() {
        clearTimeout(timer);
        if (toast.parentNode) {
            toast.parentNode.removeChild(toast);
        }
    }

    close.addEventListener("click", remove);
}

$(document).on("ballsShown", function (e, balls, from, to) {
    recordsBroken(balls, from, to).forEach(showRecordToast);
});
