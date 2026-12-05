// Shows or clears the warning that the match isn't being saved. The text is only set when it changes, so that screen
// readers aren't told again after every over
function showSaveWarning(warning) {
    var alert = $("#saveWarning");
    if (alert.text() !== (warning || "")) {
        alert.text(warning || "");
    }
    alert.toggleClass("hidden", !warning);
}
