package io.github.unofficialret3.cssim.engine.tactics;

/**
 * A coarse, publicly-known summary of the bomb's state (roadmap I, P6/§7.1's "known
 * bomb state") — reduced from {@code engine.core.BombState}'s full sealed hierarchy,
 * since a {@link CallPredicate} only ever needs to compare against one of these.
 */
public enum BombStateSummary {
    NOT_PLANTED, PLANTED, DEFUSING, DEFUSED, EXPLODED
}
