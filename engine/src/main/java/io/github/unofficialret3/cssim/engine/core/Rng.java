package io.github.unofficialret3.cssim.engine.core;

import java.util.Random;

/**
 * The one RNG instance for a match (roadmap 1.1: "Eine RNG-Instanz pro Match, explizit
 * durchgereicht" — never Math.random(), never ThreadLocalRandom, never a static field).
 *
 * Exposes a deliberately narrow surface: no ints()/doubles()/longs() stream methods.
 * Those invite lazy or .parallel() consumption, which would silently break the "fixed
 * order per tick" rule as more call sites (combat/perception/ai) start drawing from
 * this in later blocks.
 */
public final class Rng {

    private final Random delegate;

    /**
     * Creates the match's single RNG instance. Must be called exactly once per match
     * (roadmap 1.1) — construct it in {@link MatchState}'s constructor and pass the
     * resulting {@code Rng} through explicitly; never store one statically.
     *
     * @param seed the match seed; same seed always produces the same sequence of draws
     */
    public Rng(long seed) {
        this.delegate = new Random(seed);
    }

    /**
     * Draws the next uniformly distributed value.
     *
     * @return a pseudorandom {@code double} in {@code [0.0, 1.0)}
     */
    public double nextDouble() {
        return delegate.nextDouble();
    }

    /**
     * Draws the next uniformly distributed integer in {@code [0, bound)}.
     *
     * @param bound the exclusive upper bound, must be positive
     * @return a pseudorandom {@code int} in {@code [0, bound)}
     * @throws IllegalArgumentException if {@code bound} is not positive
     */
    public int nextInt(int bound) {
        return delegate.nextInt(bound);
    }

    /**
     * Draws the next boolean.
     *
     * @return a pseudorandom {@code boolean}, true and false equally likely
     */
    public boolean nextBoolean() {
        return delegate.nextBoolean();
    }

    /**
     * Draws the next normally distributed value (mean 0, standard deviation 1). Future
     * use: duel-model noise (Block C), Consistency/Composure sigma (roadmap 1.8).
     *
     * @return a pseudorandom {@code double} from a standard normal distribution
     */
    public double nextGaussian() {
        return delegate.nextGaussian();
    }
}
