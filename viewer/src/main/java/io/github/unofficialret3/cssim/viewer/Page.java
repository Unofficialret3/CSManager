package io.github.unofficialret3.cssim.viewer;

import javafx.scene.Node;

/** One screen of the manager shell: a title for the navigation, a node and a refresh that re-renders it from the controller. */
interface Page {
    /** Stable key used by the shell and by code that wants to jump to a page.
     * @return key such as {@code dashboard}
     */
    String key();
    /** Navigation label.
     * @return title
     */
    String title();
    /** The page content.
     * @return node, built once
     */
    Node node();
    /** Re-renders from the controller. */
    void refresh();
    /** Number shown as a badge next to the navigation entry, 0 for none.
     * @return count of things that need attention
     */
    default int attention() { return 0; }
    /** Wraps an existing pane as a page.
     * @param key page key
     * @param title navigation label
     * @param node content
     * @param refresh refresh action
     * @return page
     */
    static Page of(String key,String title,Node node,Runnable refresh) {
        return new Page() {
            @Override public String key() { return key; }
            @Override public String title() { return title; }
            @Override public Node node() { return node; }
            @Override public void refresh() { refresh.run(); }
        };
    }
}
