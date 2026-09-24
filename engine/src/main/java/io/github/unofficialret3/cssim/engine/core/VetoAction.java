package io.github.unofficialret3.cssim.engine.core;

/** One step of a frozen veto script (J-07, roadmap J4 &#167;9). {@code A}/{@code B} are the
 * persistent team identities declared in setup ({@link FullMatchSetup#teamA()}/{@link
 * FullMatchSetup#teamB()}), never the current T/CT side. {@link #REMAINING} is not an
 * acted-on step — it marks the pool's last unbanned/unpicked map, resolved
 * automatically once every other step commits.
 */
public enum VetoAction {
    /** Team A removes one map from the remaining pool. */ A_BAN,
    /** Team B removes one map from the remaining pool. */ B_BAN,
    /** Team A selects one map to be played; the non-picker (B) chooses its starting side. */ A_PICK,
    /** Team B selects one map to be played; the non-picker (A) chooses its starting side. */ B_PICK,
    /** The single map left after every other step is automatically played; its
     * starting side comes from {@link VetoRules#remainingMapSideChooser()}. */ REMAINING
}
