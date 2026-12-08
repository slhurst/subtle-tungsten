// The buttons that set the user's side's field. The server says which presets suit a seamer and which a spinner (see
// FieldControls); between overs it's the bowler chosen in the list who counts. On a page where the user's side is
// batting there are no buttons, and all of this does nothing.
function createFieldPresets(bowlerPicker, choose) {
    var controls = null;

    function bowler() {
        return controls.bowler || bowlerPicker.chosen();
    }

    function draw() {
        if (!controls) {
            return;
        }
        var presets = controls.spinners.indexOf(bowler()) >= 0 ? controls.spin : controls.pace;
        $("#fieldName").text(controls.label);
        // New buttons start disabled, and app.js enables them along with the other controls
        var disabled = !$("#fieldPresets input:enabled").length;
        $("#fieldPresets").empty().append(presets.map(function (preset, i) {
            var id = "field" + preset.preset;
            var key = String(i + 1);
            var input = $("<input>").addClass("btn-check")
                    .attr({ type: "radio", name: "fieldPreset", id: id, value: preset.preset, autocomplete: "off",
                        "aria-keyshortcuts": key })
                    .prop({ checked: preset.preset === controls.current, disabled: disabled });
            var label = $("<label>").addClass("btn btn-sm btn-outline-secondary")
                    .attr({ "for": id, title: preset.description + " (" + key + ")" }).text(preset.label);
            return $("<span>").append(input, label);
        }));
        $("#field").removeClass("hidden");
    }

    return {
        start: function () {
            $("#fieldPresets").on("change", "input", function () {
                choose(this.value, bowler());
            });
            // The presets on offer follow the choice of bowler
            $("#bowlers").on("change", "input", draw);
        },

        render: function (fieldControls) {
            if (fieldControls && $("#field").length) {
                controls = fieldControls;
                draw();
            }
        }
    };
}
