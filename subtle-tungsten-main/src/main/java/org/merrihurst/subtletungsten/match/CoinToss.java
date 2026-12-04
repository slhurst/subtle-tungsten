package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.model.Toss;
import org.springframework.stereotype.Component;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Tosses the coin before a match. It's a component of its own so that tests can fix which way it lands. It uses
 * {@link ThreadLocalRandom} rather than the seeded stream the balls are drawn from, so it can't change their results.
 */
@Component
public class CoinToss {

    public Toss.Coin flip() {
        return ThreadLocalRandom.current().nextBoolean() ? Toss.Coin.HEADS : Toss.Coin.TAILS;
    }
}
