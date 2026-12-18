package org.merrihurst.subtletungsten.league.commerce;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.merrihurst.subtletungsten.repository.CareerRepository.Change;

import java.util.UUID;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * How the money services change a client's career: one change under its lock, saved before it returns.
 *
 * <p>It's public because a layer's own services, such as the versus layer's stadium, change the user's club as the
 * career's do.
 */
public final class Edits {

    private Edits() {
    }

    /**
     * @return the club the user manages
     * @throws IllegalStateException if they're out of work
     */
    public static int club(Career career) {
        return career.userBusiness().orElseThrow(() -> new IllegalStateException("You have no club to do that for"));
    }

    public static void edit(CareerRepository careers, UUID clientId, UnaryOperator<Career> change) {
        read(careers, clientId, career -> new Result<>(change.apply(career), null));
    }

    /**
     * A career after a change, and what the change has to say.
     */
    public record Result<T>(Career career, T value) {
    }

    public static <T> T read(CareerRepository careers, UUID clientId, Function<Career, Result<T>> change) {
        return careers.update(clientId, current -> {
            Career career = current.orElseThrow(() -> new IllegalStateException("There's no career"));
            Result<T> result = change.apply(career);
            return result.career() == career ? Change.unchanged(result.value())
                    : Change.of(result.career(), result.value());
        });
    }
}
