package io.github.unofficialret3.cssim.manager.season;
/** Decision boundaries for the headless month; finance/UI phases arrive in Etappe D/E. */
public enum SeasonPhase {
    /** Next official fixture is ready. */ MATCH_PENDING,
    /** One frozen engine series is owned by its session. */ MATCH_RUNNING,
    /** Weekly tournament awaits acknowledgement. */ TOURNAMENT_REPORT,
    /** All four tournaments are complete. */ SEASON_FINISHED
}
