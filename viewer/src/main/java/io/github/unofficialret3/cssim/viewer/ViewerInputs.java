package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Package-local input choices work from both the repository and installed distributions. */
final class ViewerInputs {
    /** Utility-only resource and file loading stays outside the engine. */
    private ViewerInputs() { }

    /** Internal build-generated index avoids unreliable directory listing inside JAR files. */
    static List<MapChoice> maps() {
        return resource("/maps/index.txt").lines().filter(name -> !name.isBlank())
                .map(name -> new MapChoice(name.substring(0, name.length() - 5), "/maps/" + name, true)).toList();
    }

    /** Internal explicit import preserves loading maps outside the bundled collection. */
    static MapChoice external(Path path) {
        return new MapChoice(path.getFileName().toString(), path.toAbsolutePath().toString(), false);
    }

    /** Internal UTF-8 loader handles resource paths independently of working directory. */
    private static String resource(String name) {
        try (var stream = ViewerInputs.class.getResourceAsStream(name)) {
            if (stream == null) throw new IOException("Missing viewer resource: " + name);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException error) { throw new UncheckedIOException(error); }
    }

    /**
     * A displayed map name and its unambiguous source; filenames need not match mapId.
     * @param name menu label
     * @param location classpath resource or absolute filesystem path
     * @param bundled whether location refers to a resource
     */
    record MapChoice(String name, String location, boolean bundled) {
        /** Internal delayed validation keeps an incomplete editor map from blocking viewer startup. */
        GridMap load() {
            try {
                return GridMapLoader.load(bundled ? resource(location) : Files.readString(Path.of(location)));
            } catch (IOException error) { throw new UncheckedIOException(error); }
        }

        /**
         * Returns the human-readable dropdown label.
         * @return map filename without its bundled extension, or imported filename
         */
        @Override public String toString() { return name; }
    }

    /**
     * Weapon menu label kept separate from its stable simulator ID.
     * @param id catalog weapon ID
     * @param name human-readable weapon name
     */
    record WeaponChoice(String id, String name) {
        /**
         * Returns the readable dropdown label.
         * @return weapon name
         */
        @Override public String toString() { return name; }
    }
}
