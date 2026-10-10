package io.github.unofficialret3.cssim.manager.world;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import java.util.Objects;
/** Immutable career data frozen separately for each match.
 * @param id career identity
 * @param name display name
 * @param age age in years
 * @param attributes match skills
 * @param disposition match preferences
 * @param personality career-only traits
 * @param iglProfile caller style
 */
public record CareerPlayer(CareerPlayerId id,String name,int age,Attributes attributes,Disposition disposition,Personality personality,IglProfile iglProfile) {
    /** Validates complete career data.
     * @throws NullPointerException if an input is null
     * @throws IllegalArgumentException if name is blank or age outside [16,100]
     */
    public CareerPlayer { Objects.requireNonNull(id);Objects.requireNonNull(name);Objects.requireNonNull(attributes);Objects.requireNonNull(disposition);Objects.requireNonNull(personality);Objects.requireNonNull(iglProfile);if(name.isBlank()||age<16||age>100)throw new IllegalArgumentException("Invalid career player"); }
}
