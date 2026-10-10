package io.github.unofficialret3.cssim.manager.world;
/** Career traits that the match engine never reads.
 * @param determination training persistence in [0,100]
 * @param professionalism career discipline in [0,100]
 * @param ambition career ambition in [0,100]
 */
public record Personality(double determination,double professionalism,double ambition) {
    /** Validates career traits.
     * @throws IllegalArgumentException if a trait is nonfinite or outside [0,100]
     */
    public Personality { for(double v:new double[]{determination,professionalism,ambition}) if(!Double.isFinite(v)||v<0||v>100) throw new IllegalArgumentException("Invalid personality"); }
}
