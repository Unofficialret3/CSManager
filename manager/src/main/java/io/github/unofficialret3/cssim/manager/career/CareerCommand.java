package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.manager.season.SeasonCommand;
import java.util.Objects;
/** Explicit revision-checked input to the whole career. */
public sealed interface CareerCommand permits CareerCommand.ApplySeason,CareerCommand.StartNextSeason {
    /** Stable input identity for duplicate detection.
     * @return command identity
     */
    String id();
    /** Expected career revision, which is the season revision.
     * @return nonnegative revision
     */
    long revision();
    /** Forwards one season command unchanged to the season coordinator.
     * @param id career command identity
     * @param revision expected revision; must equal the wrapped command's revision
     * @param command wrapped season input
     */
    record ApplySeason(String id,long revision,SeasonCommand command) implements CareerCommand {
        /** Validates the wrapper.
         * @throws NullPointerException if a reference is null
         * @throws IllegalArgumentException if the id is blank or the revisions differ
         */
        public ApplySeason { Objects.requireNonNull(command);if(id==null||id.isBlank()||revision!=command.revision())throw new IllegalArgumentException("Invalid season wrapper"); }
    }
    /** Leaves the transfer window and starts the next season.
     * @param id command identity
     * @param revision expected career revision
     */
    record StartNextSeason(String id,long revision) implements CareerCommand {
        /** Validates the identity.
         * @throws IllegalArgumentException if the id is blank
         */
        public StartNextSeason { if(id==null||id.isBlank())throw new IllegalArgumentException("Invalid command identity"); }
    }
}
