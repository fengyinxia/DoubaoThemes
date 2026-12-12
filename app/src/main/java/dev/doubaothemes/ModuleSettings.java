package dev.doubaothemes;

import android.content.Context;
import android.os.FileObserver;
import android.os.Handler;
import android.os.Looper;
import android.system.ErrnoException;
import android.system.Os;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

// Settings and the keyboard share the file. Watch its directory because atomic rename replaces the inode.
final class ModuleSettings {
    private static final String NAME = "doubaothemes-selection";
    private static final String TAG = "DoubaoThemes";
    private static final State DEFAULT = new State(KeyboardTheme.ORIGINAL, true, 0);
    private static ModuleSettings instance;

    record State(KeyboardTheme theme, boolean autoWrite, long generation) {
        boolean acceptsClipboard(long receivedGeneration) {
            return autoWrite && generation == receivedGeneration;
        }
    }

    private final File file;
    private final FileObserver observer;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Executor writer = new ThreadPoolExecutor(0, 1, 15, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(), task -> new Thread(task, "DoubaoThemes-settings"));
    private volatile State current;
    private int pending;

    static synchronized ModuleSettings get(Context context) {
        if (instance == null) {
            instance = new ModuleSettings(context.getNoBackupFilesDir());
        }
        return instance;
    }

    ModuleSettings(File directory) {
        file = new File(directory, NAME);
        observer = new FileObserver(directory, FileObserver.MOVED_TO | FileObserver.MOVED_FROM
                | FileObserver.CLOSE_WRITE | FileObserver.DELETE) {
            @Override
            public void onEvent(int event, String path) {
                if (NAME.equals(path)) {
                    reload();
                }
            }
        };
        observer.startWatching();
        reload();
    }

    State state() {
        return current;
    }

    private synchronized void reload() {
        if (pending != 0) {
            return;
        }
        try {
            current = readState();
        } catch (IOException | SecurityException | NumberFormatException error) {
            Log.w(TAG, "Cannot read module settings", error);
            if (current == null) {
                current = new State(KeyboardTheme.ORIGINAL, false, 0);
            }
        }
    }

    private State readState() throws IOException {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new FileInputStream(file), StandardCharsets.UTF_8))) {
            // 0.4.0 and build 9 stored just the first line.
            KeyboardTheme theme = KeyboardTheme.fromId(reader.readLine());
            boolean enabled = !"off".equals(reader.readLine());
            // FileObserver can coalesce an off/on pair. Persist the generation with the switch.
            String generation = reader.readLine();
            return new State(theme, enabled, generation == null ? 0 : Long.parseLong(generation));
        } catch (FileNotFoundException missing) {
            if (file.exists()) {
                throw missing;
            }
            return DEFAULT;
        }
    }

    synchronized void select(KeyboardTheme theme, Consumer<Boolean> done) {
        save(new State(theme, current.autoWrite, current.generation), true, done);
    }

    synchronized void setAutoWrite(boolean enabled, Consumer<Boolean> done) {
        save(new State(current.theme, enabled, current.generation + 1), false, done);
    }

    private void save(State next, boolean themeChange, Consumer<Boolean> done) {
        current = next;
        pending++;
        writer.execute(() -> {
            boolean saved = mergeAndWrite(next, themeChange);
            synchronized (this) {
                pending--;
                if (pending == 0) {
                    reload();
                }
            }
            main.post(() -> done.accept(saved));
        });
    }

    // The other process may have changed the untouched setting while this write was queued.
    // Lock a separate, stable inode and merge with the latest committed state on the worker.
    private boolean mergeAndWrite(State next, boolean themeChange) {
        File lockFile = new File(file.getParentFile(), NAME + ".lock");
        try (FileOutputStream stream = new FileOutputStream(lockFile, true);
             FileLock ignored = stream.getChannel().lock()) {
            State latest = readState();
            return write(themeChange ? new State(next.theme, latest.autoWrite, latest.generation)
                    : new State(latest.theme, next.autoWrite, latest.generation + 1));
        } catch (IOException | RuntimeException error) {
            Log.w(TAG, "Cannot merge module settings", error);
            return false;
        }
    }

    private boolean write(State next) {
        File temp = null;
        try {
            temp = File.createTempFile(NAME, ".tmp", file.getParentFile());
            try (FileOutputStream stream = new FileOutputStream(temp)) {
                String value = next.theme.id + "\n" + (next.autoWrite ? "on" : "off")
                        + "\n" + next.generation + "\n";
                stream.write(value.getBytes(StandardCharsets.UTF_8));
                stream.getFD().sync();
            }
            Os.rename(temp.getAbsolutePath(), file.getAbsolutePath());
            return true;
        } catch (IOException | ErrnoException | SecurityException error) {
            Log.w(TAG, "Cannot save module settings", error);
            return false;
        } finally {
            if (temp != null && temp.exists() && !temp.delete()) {
                Log.w(TAG, "Cannot remove temporary module settings");
            }
        }
    }
}
