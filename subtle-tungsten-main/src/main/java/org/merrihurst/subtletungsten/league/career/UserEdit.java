package org.merrihurst.subtletungsten.league.career;

/**
 * What the rules of the user's own business share: the club they're done for, and a change with what it has to say.
 */
public final class UserEdit {

    private UserEdit() {
    }

    /**
     * @return the club the user manages
     * @throws IllegalStateException if they're out of work
     */
    public static int club(Career career) {
        return career.userBusiness().orElseThrow(() -> new IllegalStateException("You have no club to do that for"));
    }

    /**
     * A career after a change, and what the change has to say.
     */
    public record Result<T>(Career career, T value) {
    }
}
