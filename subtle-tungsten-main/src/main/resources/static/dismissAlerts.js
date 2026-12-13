// Hides the hub's alerts that the user has dismissed, and offers the button to dismiss the rest that can be. What's
// been dismissed is remembered in the browser rather than the career, as seasonMoments.js remembers what's been seen:
// it's only about what this page shows. An alert names its key and what it's about (data-dismiss-items), and once
// dismissed stays hidden until it's about something it wasn't then. Without scripts the button never shows.
(function () {
    // Storage can be unavailable, e.g. in a private window, when dismissing lasts for the page only
    function stored(key) {
        try {
            return localStorage.getItem(key);
        } catch (e) {
            return null;
        }
    }

    function remember(key, value) {
        try {
            localStorage.setItem(key, value);
        } catch (e) {
            // Hidden until the page is next opened
        }
    }

    document.querySelectorAll("[data-dismiss-key]").forEach(function (alert) {
        var key = alert.dataset.dismissKey;
        var items = alert.dataset.dismissItems.split(" ");
        var dismissed = stored(key);
        if (dismissed !== null) {
            var seen = dismissed.split(" ");
            if (items.every(function (item) {
                return seen.indexOf(item) >= 0;
            })) {
                alert.hidden = true;
                return;
            }
        }
        var button = alert.querySelector(".btn-close");
        button.hidden = false;
        button.addEventListener("click", function () {
            remember(key, items.join(" "));
            alert.hidden = true;
        });
    });
})();
