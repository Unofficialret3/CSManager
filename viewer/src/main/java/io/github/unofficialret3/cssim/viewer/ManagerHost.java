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
