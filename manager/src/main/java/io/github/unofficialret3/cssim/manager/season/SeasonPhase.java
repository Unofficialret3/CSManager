package io.github.unofficialret3.cssim.manager.season;
/** Decision boundaries for the headless month; money pauses are part of the lifecycle. */
public enum SeasonPhase {
    /** Next official fixture is ready. */ MATCH_PENDING,
    /** One frozen engine series is owned by its session. */ MATCH_RUNNING,
    /** Weekly tournament awaits acknowledgement. */ TOURNAMENT_REPORT,
    /** The human club is below zero and must answer a loan offer. */ DEBT_DECISION,
    /** The human club declined its loan or had no eligible offer; terminal. */ GAME_OVER,
    /** All four tournaments are complete. */ SEASON_FINISHED
}
