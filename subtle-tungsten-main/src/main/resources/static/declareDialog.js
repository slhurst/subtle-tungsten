// Asks the user to confirm a declaration, warning them of what it would cost if they're behind. On a page where the
// user's side is bowling there's no dialog, and it's never opened.
function createDeclareDialog(declare) {
    function dialog() {
        return document.getElementById("declareDialog");
    }

    function close() {
        if (dialog() && dialog().open) {
            dialog().close();
        }
    }

    $(function () {
        $("#declareCancel").on("click", close);
        $("#declareConfirm").on("click", function () {
            close();
            declare();
        });
    });

    return {
        open: function (score, warning) {
            $("#declareScore").text(score + ".");
            $("#declareWarning").text(warning || "").toggleClass("hidden", !warning);
            dialog().showModal();
        },
        close: close
    };
}
