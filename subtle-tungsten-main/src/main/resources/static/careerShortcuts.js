// The career hub's single-key shortcut (shortcuts.js): N goes on to what's next, as it moves play on in a match. It
// presses the hub's main button, whichever that is, which the page marks with the key (aria-keyshortcuts).
$(function () {
    function next() {
        // Something slow is already under way, perhaps from another button, and only its own form's are disabled
        // (busy.js). Nor does the key press what a celebration filling the window hides
        if ($("[aria-busy=true]").length || $("#momentOverlay.moment-full").is(":visible")) {
            return;
        }
        var main = $("[aria-keyshortcuts=N]").filter(":visible").not(":disabled").first();
        // The browser's own click, as jQuery's doesn't follow a link. The form is then sent as it is by the mouse, so
        // confirm.js and busy.js have their say
        main.each(function () {
            this.click();
        });
    }

    listenForKeys({ n: next });
    // Without scripts there are no shortcuts to list
    $("#showShortcuts").prop("hidden", false);
});
