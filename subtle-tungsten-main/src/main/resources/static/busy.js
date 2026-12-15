// A button that starts something slow (playing on to the next decision, simulating a match, founding a career) says
// what it's doing in its data-busy attribute. Once its form is sent, the button shows that with a spinner, and every
// button in the form is disabled, so a second click can't post again while the first is played. Without scripts the
// form is sent as it always was. Only for forms that load another page: one that doesn't (a download, a new tab)
// would leave its buttons disabled.
(function () {
    var busy = [];

    document.addEventListener("submit", function (event) {
        var button = event.submitter;
        if (!button || !button.hasAttribute("data-busy")) {
            return;
        }
        var form = event.target;
        // Disabled only once the form has been sent, as a disabled button's name and value would be left out of it.
        // By then every listener has run, so a submit cancelled by any of them (confirm.js) is seen, whatever order
        // the scripts were loaded in
        setTimeout(function () {
            if (event.defaultPrevented) {
                return;
            }
            form.querySelectorAll("button, input[type=submit]").forEach(function (b) {
                busy.push({button: b, html: b.innerHTML, disabled: b.disabled});
                b.disabled = true;
            });
            button.setAttribute("aria-busy", "true");
            button.innerHTML = '<span class="spinner-border spinner-border-sm me-2" aria-hidden="true"></span>';
            button.appendChild(document.createTextNode(button.getAttribute("data-busy")));
        }, 0);
    });

    // Coming back to the page from the browser's history shows it as it was left, so the buttons work again
    window.addEventListener("pageshow", function (event) {
        if (event.persisted) {
            busy.forEach(function (was) {
                was.button.innerHTML = was.html;
                was.button.disabled = was.disabled;
                was.button.removeAttribute("aria-busy");
            });
            busy = [];
        }
    });
})();
