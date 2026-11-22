// Navigates to `url` by submitting a hidden form, so that `params` arrive as a regular form POST.
function postRedirect(url, params) {
    var form = document.createElement("form");
    form.method = "POST";
    form.action = url;
    Object.keys(params).forEach(function (name) {
        var input = document.createElement("input");
        input.type = "hidden";
        input.name = name;
        input.value = params[name];
        form.appendChild(input);
    });
    document.body.appendChild(form);
    form.submit();
}
