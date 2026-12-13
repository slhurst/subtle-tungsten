// Plays the rest of the match out without showing it, once the user has confirmed, as there's no going back. The
// server answers with the end of the match, which can take a few seconds for a long match, so the dialog says so.
$(function () {
    var dialog = document.getElementById("playOutDialog");
    $("#playOut").on("click", function () {
        dialog.showModal();
    });
    $("#playOutCancel").on("click", function () {
        dialog.close();
    });
    // Submitted from here rather than by the button, as the page stops its forms submitting themselves (app.js)
    $("#playOutConfirm").on("click", function () {
        $("#playOutConfirm, #playOutCancel").prop("disabled", true);
        $("#playOutConfirm").text("Playing…");
        document.getElementById("playOutForm").submit();
    });
    // While the server plays, the dialog can't be dismissed and its buttons pressed again
    dialog.addEventListener("cancel", function (e) {
        if ($("#playOutConfirm").prop("disabled")) {
            e.preventDefault();
        }
    });
});
