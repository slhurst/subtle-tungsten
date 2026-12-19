package org.merrihurst.subtletungsten.service;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.UserEdit;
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

    public static void edit(CareerRepository careers, UUID clientId, UnaryOperator<Career> change) {
        read(careers, clientId, career -> new UserEdit.Result<>(change.apply(career), null));
    }

    public static <T> T read(CareerRepository careers, UUID clientId, Function<Career, UserEdit.Result<T>> change) {
        return careers.update(clientId, current -> {
            Career career = current.orElseThrow(() -> new IllegalStateException("There's no career"));
            UserEdit.Result<T> result = change.apply(career);
            return result.career() == career ? Change.unchanged(result.value())
                    : Change.of(result.career(), result.value());
        });
    }
}
