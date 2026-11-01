package io.github.unofficialret3.cssim.manager.world;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import java.util.Objects;
/** Immutable career data frozen separately for each match.
 * @param id career identity
 * @param name display name: the gamertag, which is what tables and messages show
 * @param age age in years
 * @param attributes match skills
 * @param disposition match preferences
 * @param personality career-only traits
 * @param iglProfile caller style
 * @param firstName given name, empty for players created before names existed
 * @param lastName family name, empty for players created before names existed
 */
public record CareerPlayer(CareerPlayerId id,String name,int age,Attributes attributes,Disposition disposition,Personality personality,IglProfile iglProfile,String firstName,String lastName) {
    /** A player known only by his display name.
     * @param id career identity
     * @param name display name
     * @param age age in years
     * @param attributes match skills
     * @param disposition match preferences
     * @param personality career-only traits
     * @param iglProfile caller style
     */
    public CareerPlayer(CareerPlayerId id,String name,int age,Attributes attributes,Disposition disposition,Personality personality,IglProfile iglProfile) { this(id,name,age,attributes,disposition,personality,iglProfile,"",""); }
    /** Validates complete career data.
     * @throws NullPointerException if an input is null
     * @throws IllegalArgumentException if name is blank or age outside [16,100]
     */
    public CareerPlayer { Objects.requireNonNull(firstName);Objects.requireNonNull(lastName);Objects.requireNonNull(id);Objects.requireNonNull(name);Objects.requireNonNull(attributes);Objects.requireNonNull(disposition);Objects.requireNonNull(personality);Objects.requireNonNull(iglProfile);if(name.isBlank()||age<16||age>100)throw new IllegalArgumentException("Invalid career player"); }
    /** The player's whole name as an esports roster shows it: {@code First "Tag" Last}.
     * @return the display name alone if no given or family name is known
     */
    public String fullName() { return firstName.isBlank()&&lastName.isBlank()?name:(firstName+" \""+name+"\" "+lastName).trim(); }
    /** The same player with the given and family name of another record; used where development rebuilds a player with new skills.
     * @param other player whose given and family name are kept
     * @return copy carrying those names
     */
    public CareerPlayer namedLike(CareerPlayer other) { return new CareerPlayer(id,name,age,attributes,disposition,personality,iglProfile,other.firstName,other.lastName); }
}
