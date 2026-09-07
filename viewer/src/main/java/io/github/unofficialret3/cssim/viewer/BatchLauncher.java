package io.github.unofficialret3.cssim.viewer;

import javafx.application.Application;

/** Classpath launcher for the optional batch workbench. */
public final class BatchLauncher {
    private BatchLauncher() { }
    /**
     * Opens the batch workbench without running any simulation automatically.
     * @param args JavaFX arguments
     */
    public static void main(String[] args) { Application.launch(BatchApp.class, args); }
}
