package com.bgsoftware.wildtools;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

/**
 * Sell wand logs. A line is stamped when the sale happens and written by one background thread: a sale never
 * waits for the disk, even when a big chest gives thousands of lines. Safe to call from any thread.
 */
public class SellWandLogger {

    private static final WildToolsPlugin plugin = WildToolsPlugin.getPlugin();
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("'['dd/MM/yy HH:mm:ss']'");
    private static final int MAX_BATCH = 4096;

    /** Marker that ends the writer thread once every line queued before it is written. */
    private static final Object STOP = new Object();

    private static final BlockingQueue<Object> queue = new LinkedBlockingQueue<>();
    private static volatile boolean enabled = false;
    private static volatile boolean groupItems = true;
    private static Thread writerThread;

    /** Sets the logs file, relative to the plugin folder. An empty path disables the logs. */
    public static synchronized void setLogsFile(String logsFilePath) {
        File file = logsFilePath == null || logsFilePath.isEmpty() ? null : new File(plugin.getDataFolder(), logsFilePath);
        enabled = file != null;
        queue.offer(new Target(file));
        if (file != null && (writerThread == null || !writerThread.isAlive())) {
            writerThread = new Thread(SellWandLogger::writeLoop, "WildTools Sell Logs");
            writerThread.setDaemon(true);
            writerThread.start();
        }
    }

    /** true: one line per item type for each sale. false: one line per sold stack. */
    public static void setGroupItems(boolean groupItems) {
        SellWandLogger.groupItems = groupItems;
    }

    public static boolean isGroupItems() {
        return groupItems;
    }

    public static boolean isEnabled() {
        return enabled;
    }

    public static void log(String line) {
        if (enabled)
            queue.offer(LocalDateTime.now().format(DATE_FORMAT) + " " + line);
    }

    /** Writes the lines still waiting and stops the writer thread. */
    public static synchronized void close() {
        enabled = false;
        Thread thread = writerThread;
        writerThread = null;
        if (thread == null || !thread.isAlive())
            return;
        queue.offer(STOP);
        try {
            thread.join(TimeUnit.SECONDS.toMillis(5));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private static void writeLoop() {
        List<Object> batch = new ArrayList<>();
        File file = null;
        Writer out = null;
        boolean failed = false;
        try {
            while (true) {
                batch.add(queue.take());
                queue.drainTo(batch, MAX_BATCH);
                for (Object element : batch) {
                    if (element == STOP)
                        return;

                    if (element instanceof Target) {
                        out = closeQuietly(out);
                        file = ((Target) element).file;
                        failed = false;
                        continue;
                    }

                    if (file == null || failed)
                        continue;

                    try {
                        if (out == null)
                            out = open(file);
                        out.write((String) element);
                        out.write('\n');
                    } catch (IOException ex) {
                        // One warning, then the lines of this file are dropped until the next reload.
                        plugin.getLogger().log(Level.WARNING, "Couldn't write the sell wand logs to " + file, ex);
                        out = closeQuietly(out);
                        failed = true;
                    }
                }
                batch.clear();
                if (out != null) {
                    try {
                        out.flush();
                    } catch (IOException ex) {
                        plugin.getLogger().log(Level.WARNING, "Couldn't write the sell wand logs to " + file, ex);
                        out = closeQuietly(out);
                        failed = true;
                    }
                }
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } finally {
            closeQuietly(out);
        }
    }

    private static Writer open(File file) throws IOException {
        File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs() && !parent.exists())
            throw new IOException("Couldn't create the folder " + parent);
        return new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file, true), StandardCharsets.UTF_8), 1 << 16);
    }

    private static Writer closeQuietly(Writer out) {
        if (out != null) {
            try {
                out.close();
            } catch (IOException ignored) {
            }
        }
        return null;
    }

    private static final class Target {

        private final File file;

        private Target(File file) {
            this.file = file;
        }

    }

}
