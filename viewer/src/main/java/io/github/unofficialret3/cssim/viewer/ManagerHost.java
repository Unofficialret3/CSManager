package io.github.unofficialret3.cssim.viewer;

/** What the manager panes need from their window: the controller, a refresh signal and visible error handling. */
interface ManagerHost {
    /** Returns the owner of all official state.
     * @return controller
     */
    ManagerController controller();
    /** Re-renders every pane after any accepted or rejected change. */
    void changed();
    /** Runs a UI action; a failure becomes a visible message and never a half-applied change.
     * @param action action to run
     */
    void run(Action action);
    /** Shows a confirmation or result message in the footer until the next action.
     * @param text message
     */
    void notice(String text);
    /** Does what the Continue button does now: moves to the next visible decision point. */
    void advance();
    /** Starts the human club's next series in the given mode and opens the match window.
     * @param mode how the series is consumed
     */
    void playNext(MatchMode mode);
    /** Switches to another page.
     * @param key page key such as {@code finances}
     */
    void goTo(String key);
    /** Opens the profile page of a player: skills, potential, contract, every series with statistics and titles.
     * @param player any career of the world
     */
    void openPlayer(io.github.unofficialret3.cssim.manager.world.CareerPlayerId player);
    /** Opens the match report of a finished series: result, scoreboard and, for the human club's own series, the veto.
     * @param fixture finished series
     */
    void openSeries(io.github.unofficialret3.cssim.manager.tournament.FixtureId fixture);
    /** Checked UI action. */
    @FunctionalInterface interface Action {
        /** Runs the action.
         * @throws Exception on rejection by the controller or coordinator
         */
        void run() throws Exception;
    }
    /** Formats integer cents without floating point, e.g. {@code 3.000.000 → "30.000,00 €"}.
     * @param cents amount in cents
     * @return display text
     */
    static String money(long cents) {
        long abs=Math.abs(cents);var whole=Long.toString(abs/100);var grouped=new StringBuilder();
        for(int i=0;i<whole.length();i++) { if(i>0&&(whole.length()-i)%3==0)grouped.append('.');grouped.append(whole.charAt(i)); }
        return (cents<0?"−":"")+grouped+","+String.format("%02d",abs%100)+" €";
    }
}
