// A form that can't be undone (resigning, releasing a player) names what it does in its data-confirm attribute, and
// asks before it's sent. The question is read from an attribute rather than written into an onsubmit handler, so a
// club's or player's name with an apostrophe in it can't break the script. Without scripts the form is sent at once,
// as it always was.
document.addEventListener("submit", function (event) {
    var form = event.target;
    var question = form instanceof HTMLFormElement && form.getAttribute("data-confirm");
    if (question && !window.confirm(question)) {
        event.preventDefault();
        event.stopImmediatePropagation();
    }
}, true);
