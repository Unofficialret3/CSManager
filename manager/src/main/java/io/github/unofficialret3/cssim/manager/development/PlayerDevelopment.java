package io.github.unofficialret3.cssim.manager.development;
import io.github.unofficialret3.cssim.manager.world.CareerPlayerId;
import java.util.*;
/** Immutable manager-only development references; target values are not guaranteed abilities.
 * @param id stable career identity
 * @param startAge age at generation
 * @param startWeek absolute generation week
 * @param targets ten soft targets in canonical attribute order
 * @param mapKnowledge seven values in pool order
 * @param load training load in [0,100]
 * @param morale morale in [0,100]
 */
public record PlayerDevelopment(CareerPlayerId id,int startAge,int startWeek,List<Double> targets,List<Double> mapKnowledge,double load,double morale) {
    /** Copies values and validates the complete player state.
     * @throws NullPointerException if identity, lists or a list element is null
     * @throws IllegalArgumentException if ages, counts or bounded values are invalid
     */
    public PlayerDevelopment {
        Objects.requireNonNull(id);targets=List.copyOf(targets);mapKnowledge=List.copyOf(mapKnowledge);
        if(startAge<16||startAge>100||startWeek<1||targets.size()!=10||mapKnowledge.size()!=7)throw new IllegalArgumentException("Invalid development dimensions");
        for(double value:targets)bounded(value);for(double value:mapKnowledge)bounded(value);bounded(load);bounded(morale);
    }
    /** Calculates age using a birthday every 52 elapsed career weeks.
     * @param absoluteWeek current absolute career week
     * @return age in full years
     * @throws IllegalArgumentException if week precedes generation
     */
    public int ageAt(int absoluteWeek) {
        if(absoluteWeek<startWeek)throw new IllegalArgumentException("Week precedes generation");return startAge+(absoluteWeek-startWeek)/52;
    }
    /** Internal validation shares bounds for all development values. */
    private static void bounded(double value) { if(!Double.isFinite(value)||value<0||value>100)throw new IllegalArgumentException("Development value outside [0,100]"); }
}
