package io.github.unofficialret3.cssim.manager.contracts;
import io.github.unofficialret3.cssim.manager.training.TrainingAllocation.Category;
import java.util.*;
/** A hireable coach of the prototype catalog; quality values are read only by development.
 * @param id stable identity
 * @param name display name
 * @param quality general quality in [0,100]
 * @param specialty training category the coach is especially good at
 * @param specialtyQuality quality bonus for the specialty in [0,100]
 * @param minimumWeeklyCents lowest acceptable wage per week in cents
 */
public record CoachCandidate(String id,String name,double quality,Category specialty,double specialtyQuality,long minimumWeeklyCents) {
    /** Validates the candidate.
     * @throws NullPointerException if the specialty is null
     * @throws IllegalArgumentException for a blank id, values outside range or a specialty without development effect
     */
    public CoachCandidate {
        Objects.requireNonNull(specialty);
        if(id==null||id.isBlank()||name==null||name.isBlank()||!(quality>=0&&quality<=100)||!(specialtyQuality>=0&&specialtyQuality<=100)||minimumWeeklyCents<=0||specialty==Category.RECOVERY||specialty==Category.TACTICS)throw new IllegalArgumentException("Invalid coach candidate");
    }
    /** Lists the four fixed prototype candidates (review proposal, not approved balance).
     * @return candidates coach-1 to coach-4 in order
     */
    public static List<CoachCandidate> catalog() {
        return List.of(new CoachCandidate("coach-1","Henrik Lindqvist",25,Category.ATTRIBUTE,50,50_000),new CoachCandidate("coach-2","Marco Bellini",50,Category.DISPOSITION,50,75_000),
            new CoachCandidate("coach-3","Dmitri Volkov",75,Category.MAP_KNOWLEDGE,50,100_000),new CoachCandidate("coach-4","Ana Ferreira",100,Category.ATTRIBUTE,50,125_000));
    }
    /** Resolves a catalog id to the coach's display name.
     * @param id catalog candidate id
     * @return the display name, or the id itself when it is not in the catalog
     */
    public static String nameOf(String id) {
        return catalog().stream().filter(c->c.id().equals(id)).map(CoachCandidate::name).findFirst().orElse(id);
    }
}
