package io.github.unofficialret3.cssim.manager.career;
/** Career-level decision boundary, derived from the current season and never stored separately. */
public enum CareerPhase {
    /** A season is running, including match, report and loan-decision boundaries. */ IN_SEASON,
    /** A match boundary is reached but the human club lacks five entitled active players; payments continue, matches are locked. */ ROSTER_DECISION,
    /** The season is finished and the market may act before the next season starts. */ TRANSFER_WINDOW,
    /** The human club failed its debt decision; terminal. */ GAME_OVER
}
