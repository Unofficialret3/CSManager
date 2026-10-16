package io.github.unofficialret3.cssim.persistence;
import io.github.unofficialret3.cssim.batch.MatchInputs;
import io.github.unofficialret3.cssim.engine.replay.FullMatchManifest;
import io.github.unofficialret3.cssim.manager.career.CareerReport;
/** Identity of the engine content a savegame was played with: format, map pool contents and every rule catalog revision. A save only loads against the same content. */
public final class ContentFingerprint {
    /** Statics only. */
    private ContentFingerprint() { }
    /** Computes the fingerprint of loaded content.
     * @param inputs loaded engine content
     * @return lowercase SHA-256 hex
     * @throws NullPointerException if inputs is null
     */
    public static String of(MatchInputs inputs) {
        var parts=new StringBuilder(FullMatchManifest.write(inputs.setup()));
        parts.append('|').append(inputs.economy().contentHash()).append('|').append(inputs.veto().contentHash()).append('|').append(inputs.buys().contentHash()).append('|').append(inputs.rating().contentHash())
            .append('|').append(inputs.weapons().revision()).append('|').append(inputs.roles().revision()).append('|').append(inputs.weights().revision());
        return CareerReport.sha(parts.toString());
    }
}
