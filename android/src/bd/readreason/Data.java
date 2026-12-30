package bd.readreason;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Downloads the published JSON and pictures, and keeps copies for offline reading. */
final class Data {
    private static final String BASE = "https://rifath023.github.io/Read-and-Reason/data/";
    private static final ExecutorService POOL = Executors.newFixedThreadPool(4);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> IMAGES = new LruCache<String, Bitmap>(12 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap b) { return b.getByteCount(); }
    };

    /** text is null if there is neither a connection nor a saved copy. */
    interface Callback { void done(String text, boolean offline); }

    private static File file(Context c, String dir, String name) {
        File d = new File(dir.equals("images") ? c.getCacheDir() : c.getFilesDir(), dir);
        d.mkdirs();
        return new File(d, name);
    }

    static String saved(Context c, String path) {
        try {
            return new String(read(new FileInputStream(file(c, "data", path.replace('/', '_')))), "UTF-8");
        } catch (IOException e) {
            return null;
        }
    }

    static void load(Context context, final String path, final Callback callback) {
        final Context c = context.getApplicationContext();
        POOL.execute(new Runnable() {
            @Override public void run() {
                String text = null;
                boolean offline = false;
                try {
                    byte[] bytes = download(BASE + path + "?t=" + System.currentTimeMillis() / 60000);
                    text = new String(bytes, "UTF-8").trim();
                    if (!text.startsWith("[") && !text.startsWith("{")) throw new IOException("not data");
                    write(file(c, "data", path.replace('/', '_')), bytes);
                } catch (Exception e) {      // any failure must still end the refresh
                    text = saved(c, path);
                    offline = true;
                }
                final String result = text;
                final boolean off = offline;
                MAIN.post(new Runnable() {
                    @Override public void run() { callback.done(result, off); }
                });
            }
        });
    }

    /** Saves articles in the background so they open without a connection. */
    static void keep(Context context, final String path) {
        final Context c = context.getApplicationContext();
        if (file(c, "data", path.replace('/', '_')).exists()) return;
        POOL.execute(new Runnable() {
            @Override public void run() {
                try {
                    write(file(c, "data", path.replace('/', '_')), download(BASE + path));
                } catch (IOException ignored) { }
            }
        });
    }

    static void image(Context context, final String url, final ImageView view, final int width) {
        view.setTag(url);
        view.setImageBitmap(null);
        if (url.length() == 0 || !url.startsWith("https://")) return;
        final String key = url + "@" + width;
        Bitmap hit = IMAGES.get(key);
        if (hit != null) { view.setImageBitmap(hit); return; }
        final Context c = context.getApplicationContext();
        POOL.execute(new Runnable() {
            @Override public void run() {
                try {
                    File f = file(c, "images", Integer.toHexString(url.hashCode()));
                    if (!f.exists()) write(f, download(url));
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inJustDecodeBounds = true;
                    BitmapFactory.decodeFile(f.getPath(), o);
                    o.inSampleSize = 1;
                    while (o.outWidth / (o.inSampleSize * 2) >= width) o.inSampleSize *= 2;
                    o.inJustDecodeBounds = false;
                    final Bitmap b = BitmapFactory.decodeFile(f.getPath(), o);
                    if (b == null) { f.delete(); return; }
                    IMAGES.put(key, b);
                    MAIN.post(new Runnable() {
                        @Override public void run() {
                            if (url.equals(view.getTag())) view.setImageBitmap(b);
                        }
                    });
                } catch (IOException ignored) { }
            }
        });
    }

    private static byte[] download(String url) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(15000);
        h.setReadTimeout(20000);
        h.setUseCaches(false);
        h.setRequestProperty("User-Agent", "ReadAndReasonApp/3.0");
        try {
            if (h.getResponseCode() != 200) throw new IOException("HTTP " + h.getResponseCode());
            return read(h.getInputStream());
        } finally {
            h.disconnect();
        }
    }

    private static byte[] read(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) {
                out.write(buf, 0, n);
                if (out.size() > 8 * 1024 * 1024) throw new IOException("too large");
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    private static void write(File f, byte[] bytes) throws IOException {
        File tmp = File.createTempFile("part", null, f.getParentFile());
        FileOutputStream out = new FileOutputStream(tmp);
        try { out.write(bytes); } finally { out.close(); }
        if (!tmp.renameTo(f)) tmp.delete();
    }
}
