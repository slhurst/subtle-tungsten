package org.merrihurst.subtletungsten.web;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The team sheet as a test's browser fills it in. Every match of a career is played with a side the user has confirmed
 * there, so a test that plays or simulates one sends the sheet's form as it opens.
 */
public final class TeamSheets {

    /**
     * The fixture the hub asks the user to pick a side for, by its link to the team sheet.
     */
    public static final Pattern FIXTURE = Pattern.compile("pick\\?fixtureId=(\\d+)");

    private TeamSheets() {
    }

    /**
     * @return the fixture the hub asks about
     * @throws IllegalArgumentException if it asks about none
     */
    public static String fixtureId(String hub) {
        Matcher matcher = FIXTURE.matcher(hub);
        if (!matcher.find()) {
            throw new IllegalArgumentException("The hub asks about no fixture: " + hub);
        }
        return matcher.group(1);
    }

    /**
     * @param sheet  the team sheet's page
     * @param action the button pressed: {@code save}, {@code play} or {@code simulate}
     * @return the sheet's form as it stands, as the browser sends it
     */
    public static String form(String sheet, String fixture, String action) {
        StringBuilder form = new StringBuilder("fixtureId=" + fixture + "&action=" + action);
        Matcher slots = Pattern.compile("name=\"slot_(\\d+)\"[^>]*>(.*?)</select>", Pattern.DOTALL).matcher(sheet);
        while (slots.find()) {
            Matcher chosen = Pattern.compile("<option value=\"([^\"]*)\" selected>").matcher(slots.group(2));
            form.append("&slot_").append(slots.group(1)).append('=').append(chosen.find() ? chosen.group(1) : "");
        }
        checked(sheet, "keeper").ifPresent(id -> form.append("&keeper=").append(id));
        checked(sheet, "captain").ifPresent(id -> form.append("&captain=").append(id));
        return form.toString();
    }

    private static java.util.Optional<String> checked(String sheet, String name) {
        Matcher matcher = Pattern.compile("name=\"" + name + "\" value=\"(\\d+)\" checked").matcher(sheet);
        return matcher.find() ? java.util.Optional.of(matcher.group(1)) : java.util.Optional.empty();
    }
}
