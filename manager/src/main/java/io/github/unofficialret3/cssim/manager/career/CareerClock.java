package io.github.unofficialret3.cssim.manager.career;
/** Season-aware career time; seasons are four local weeks and the transfer window consumes none.
 * @param seasonIndex one-based season
 * @param weekInSeason local week 1-4, used for tournament format and display
 * @param absoluteWeek one-based career week, used for ages, wages, loans and development
 */
public record CareerClock(int seasonIndex,int weekInSeason,int absoluteWeek) {
    /** Local weeks per prototype season. */
    public static final int WEEKS_PER_SEASON=4;
    /** Validates that the three components agree.
     * @throws IllegalArgumentException if a component is out of range or the absolute week disagrees
     */
    public CareerClock {
        boolean legacy=weekInSeason<=WEEKS_PER_SEASON&&absoluteWeek==WEEKS_PER_SEASON*(seasonIndex-1)+weekInSeason;
        boolean large=weekInSeason<=LARGE_WEEKS_PER_SEASON&&absoluteWeek==LARGE_WEEKS_PER_SEASON*(seasonIndex-1)+weekInSeason;
        if(seasonIndex<1||weekInSeason<1||!legacy&&!large)throw new IllegalArgumentException("Inconsistent career clock");
    }
    /** Local weeks per large-world season. */
    public static final int LARGE_WEEKS_PER_SEASON=26;
    /** Builds a clock for a season of a given length.
     * @param seasonIndex one-based season
     * @param weekInSeason local week
     * @param weeksPerSeason 4 for the legacy month, 26 for the large world
     * @return clock
     * @throws IllegalArgumentException if out of range
     */
    public static CareerClock of(int seasonIndex,int weekInSeason,int weeksPerSeason) {
        if(seasonIndex<1||weekInSeason<1||weekInSeason>weeksPerSeason||weeksPerSeason!=WEEKS_PER_SEASON&&weeksPerSeason!=LARGE_WEEKS_PER_SEASON)throw new IllegalArgumentException("Inconsistent career clock");
        return new CareerClock(seasonIndex,weekInSeason,weeksPerSeason*(seasonIndex-1)+weekInSeason);
    }
    /** Builds a clock from season and local week.
     * @param seasonIndex one-based season
     * @param weekInSeason local week 1-4
     * @return clock
     * @throws IllegalArgumentException if out of range
     */
    public static CareerClock of(int seasonIndex,int weekInSeason) {
        if(seasonIndex<1||weekInSeason<1||weekInSeason>WEEKS_PER_SEASON)throw new IllegalArgumentException("Inconsistent career clock");
        return new CareerClock(seasonIndex,weekInSeason,WEEKS_PER_SEASON*(seasonIndex-1)+weekInSeason);
    }
    /** Builds a clock from the absolute career week.
     * @param absoluteWeek one-based career week
     * @return clock
     * @throws IllegalArgumentException if not positive
     */
    public static CareerClock ofAbsolute(int absoluteWeek) {
        if(absoluteWeek<1)throw new IllegalArgumentException("Career weeks start at one");
        return of((absoluteWeek-1)/WEEKS_PER_SEASON+1,(absoluteWeek-1)%WEEKS_PER_SEASON+1);
    }
    /** Returns the first week of the following season.
     * @return clock at local week one of the next season
     */
    public CareerClock nextSeason() { return of(seasonIndex+1,1); }
}
