package com.trackhounds.trackhounds.Config;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

/**
 * Application settings under the {@code trackhounds.*} prefix.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "trackhounds")
public class TrackhoundsProperties {

    /**
     * Folder that holds the database, logs and browser profile. Resolved by
     * {@link DataDirectoryEnvironmentPostProcessor}.
     */
    private Path dataDir;

    /**
     * Fixed port for the embedded web server. {@code 0} (default) lets the
     * desktop launcher pick the preferred port or a free one.
     */
    private int port = 0;

    /** Desktop launcher settings. */
    private Desktop desktop = new Desktop();

    /** Database maintenance settings. */
    private Database database = new Database();

    /** Settings for moving a hunt to another computer. */
    private Transfer transfer = new Transfer();

    /** Settings for looking for a new version and installing it. */
    private Update update = new Update();

    /**
     * Settings for the updater. All three are for trying it out and for the
     * tests: an installed copy needs none of them.
     */
    @Getter
    @Setter
    public static class Update {
        /**
         * Where the latest release is asked for, instead of GitHub: an address
         * that answers as GitHub's "latest release" does, or a folder that holds
         * such an answer as {@code latest.json} with the installer beside it.
         */
        private String feed = "";

        /** The version this copy takes itself for, instead of the one it was built as. */
        private String currentVersion = "";

        /**
         * A folder to be taken for the one this copy is installed in, with
         * {@code TrackHounds.exe} in it, although Windows has nothing registered
         * there.
         */
        private Path assumeInstalledAt;
    }

    /**
     * Settings for exporting a hunt to a flash drive and importing one from it.
     */
    @Getter
    @Setter
    public static class Transfer {
        /** Whether the flash drives plugged into the computer are looked for. Off in the tests. */
        private boolean detectDrives = true;

        /**
         * Folders offered as if they were flash drives, for trying the export and
         * import without a drive and for the tests.
         */
        private List<Path> drives = new ArrayList<>();
    }

    /**
     * Settings for the database file and its schema migrations.
     */
    @Getter
    @Setter
    public static class Database {
        /**
         * Drop every table before the migrations run, so each start begins from
         * the migration scripts. For the tests only; never for user data.
         */
        private boolean resetOnStart = false;
    }

    /**
     * Settings for the desktop launcher (tray icon and application window).
     */
    @Getter
    @Setter
    public static class Desktop {
        /** Whether to show the tray icon and open the application window. */
        private boolean enabled = true;

        /**
         * Which window shows the UI: {@code javafx} (a JavaFX WebView owned by
         * this process, the default since iteration 9) or {@code browser}
         * (Microsoft Edge or Google Chrome in app mode, or the default browser).
         * When JavaFX cannot start, the browser window is used automatically.
         */
        private String window = "javafx";

        /** Port tried first before falling back to a random free port. */
        private int preferredPort = 8080;

        /** Initial window width in pixels. */
        private int windowWidth = 1440;

        /** Initial window height in pixels. */
        private int windowHeight = 900;
    }
}
