package dev.doubaothemes;

import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.AssetFileDescriptor;
import android.content.res.AssetManager;
import android.content.res.Resources;
import android.content.res.loader.AssetsProvider;
import android.content.res.loader.ResourcesLoader;
import android.content.res.loader.ResourcesProvider;
import android.os.ParcelFileDescriptor;
import android.util.Log;
import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

final class ThemeAssets {
    private final Map<AssetManager, Set<String>> verified = new WeakHashMap<>();
    private final Map<String, File> generated = new ConcurrentHashMap<>();
    private ResourcesLoader loader;
    private AssetManager active;
    private File directory;
    private boolean reportedFailure;

    // Attach before native keyboard initialization. Stock-only sessions need no generated assets.
    synchronized boolean install(Context context) {
        try {
            Resources resources = context.getResources();
            if (loader == null) {
                long hostCode = 0L;
                try {
                    hostCode = context.getPackageManager()
                            .getPackageInfo(context.getPackageName(), 0).getLongVersionCode();
                } catch (PackageManager.NameNotFoundException ignored) {
                    // Fall back to a shared cache bucket if build info is unavailable.
                }
                directory = new File(context.getCodeCacheDir(),
                        "doubaothemes/" + BuildConfig.VERSION_CODE + "/" + hostCode);
                loader = createLoader(generated);
            }
            if (!verified.containsKey(resources.getAssets())) {
                resources.addLoaders(loader);
                verified.put(resources.getAssets(), new HashSet<>());
            }
            active = resources.getAssets();
            return true;
        } catch (RuntimeException error) {
            active = null;
            return fail(error);
        }
    }

    synchronized boolean prepare(KeyboardTheme theme, boolean dark) {
        // Light already includes the base values. Only restore after a custom palette was loaded.
        if (active == null || (theme == KeyboardTheme.ORIGINAL && (!dark || generated.isEmpty()))) {
            return false;
        }
        String path = theme.assetPath(dark);
        Set<String> ready = verified.get(active);
        if (ready.contains(path) && generated.containsKey(path)) {
            return true;
        }
        try {
            File file = new File(directory, new File(path).getName());
            if (file.isFile() && file.length() > 0) {
                generated.put(path, file);
                try {
                    verifyAsset(active, path);
                    ready.add(path);
                    return true;
                } catch (IOException invalid) {
                    generated.remove(path);
                }
            }
            String template = read(active, KeyboardTheme.ASSET_DIRECTORY + (dark ? "dark_colors.xml" : "colors.xml"));
            String colors = theme == KeyboardTheme.ORIGINAL
                    ? PaletteXml.restoreDark(read(active, KeyboardTheme.ASSET_DIRECTORY + "colors.xml"), template)
                    : PaletteXml.apply(template, theme.palette(dark), dark);
            write(file, colors);
            generated.put(path, file);
            verifyAsset(active, path);
            ready.add(path);
            return true;
        } catch (IOException | RuntimeException error) {
            generated.remove(path);
            return fail(error);
        }
    }

    private boolean fail(Exception error) {
        if (!reportedFailure) {
            reportedFailure = true;
            Log.w("DoubaoThemes", "Could not load keyboard theme assets", error);
        }
        return false;
    }

    private static ResourcesLoader createLoader(Map<String, File> generated) {
        ResourcesLoader resourcesLoader = new ResourcesLoader();
        resourcesLoader.addProvider(ResourcesProvider.empty(new AssetsProvider() {
            @Override
            public AssetFileDescriptor loadAssetFd(String path, int accessMode) {
                String key = path.startsWith("assets/") ? path.substring(7) : path;
                File file = generated.get(key);
                if (file == null) {
                    return null;
                }
                try {
                    ParcelFileDescriptor fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
                    return new AssetFileDescriptor(fd, 0, file.length());
                } catch (FileNotFoundException ignored) {
                    generated.remove(key, file);
                    return null;
                }
            }
        }));
        return resourcesLoader;
    }

    private static void verifyAsset(AssetManager assets, String path) throws IOException {
        try (InputStream stream = assets.open(path)) {
            XmlPullParser xml = Xml.newPullParser();
            xml.setInput(stream, StandardCharsets.UTF_8.name());
            if (xml.nextTag() != XmlPullParser.START_TAG || !"resources".equals(xml.getName())) {
                throw new IOException("Invalid theme root: " + path);
            }
            Set<String> names = new HashSet<>();
            while (xml.next() != XmlPullParser.END_DOCUMENT) {
                if (xml.getEventType() == XmlPullParser.START_TAG && xml.getDepth() == 2
                        && "color".equals(xml.getName())) {
                    String name = xml.getAttributeValue(null, "name");
                    if (name != null && !xml.nextText().trim().isEmpty()) {
                        names.add(name);
                    }
                }
            }
            if (!PaletteXml.hasRequiredColors(names)) {
                throw new IOException("Incomplete theme asset: " + path);
            }
        } catch (XmlPullParserException error) {
            throw new IOException("Invalid theme XML: " + path, error);
        }
    }

    private static String read(AssetManager assets, String path) throws IOException {
        try (InputStream stream = assets.open(path); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = stream.read(buffer)) != -1) {
                bytes.write(buffer, 0, count);
            }
            return bytes.toString(StandardCharsets.UTF_8.name());
        }
    }

    private void write(File file, String xml) throws IOException {
        if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) {
            throw new IOException("Could not create theme cache");
        }
        File temp = File.createTempFile("palette", ".tmp", directory);
        try {
            try (FileOutputStream stream = new FileOutputStream(temp)) {
                stream.write(xml.getBytes(StandardCharsets.UTF_8));
            }
            if (!temp.renameTo(file)) {
                throw new IOException("Could not publish theme cache");
            }
        } finally {
            if (temp.exists() && !temp.delete()) {
                Log.w("DoubaoThemes", "Cannot remove temporary palette");
            }
        }
    }
}
