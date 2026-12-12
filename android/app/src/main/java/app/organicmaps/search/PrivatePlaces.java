package app.organicmaps.search;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import app.organicmaps.downloader.DownloaderNotifier;
import app.organicmaps.sdk.util.NetworkPolicy;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;
import app.organicmaps.R;
import app.organicmaps.sdk.Framework;
import app.organicmaps.sdk.bookmarks.data.FeatureId;
import app.organicmaps.sdk.downloader.MapManager;
import app.organicmaps.sdk.search.Popularity;
import app.organicmaps.sdk.search.SearchResult;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/// Private Maps: offline business listings (Overture Places), one SQLite file per US state.
/// Files are fetched once per state; searches never leave the device.
public final class PrivatePlaces
{
  static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
  private static final Set<String> sDownloading = ConcurrentHashMap.newKeySet();

  private PrivatePlaces() {}

  // One download at a time, in the order regions were entered.
  private static final ExecutorService DOWNLOADS = Executors.newSingleThreadExecutor();

  /// Map region id "US_New York_East" -> "New York"; null outside the US.
  @Nullable
  static String stateOf(@Nullable String countryId)
  {
    if (countryId == null || !countryId.startsWith("US_"))
      return null;
    final String rest = countryId.substring(3);
    final int cut = rest.indexOf('_');
    return cut < 0 ? rest : rest.substring(0, cut);
  }

  @Nullable
  static String stateAt(double lat, double lon)
  {
    return stateOf(MapManager.nativeFindCountry(lat, lon));
  }

  /// Release asset and local file share one name; GitHub turns spaces into dots, so use underscores.
  @NonNull
  private static String fileName(@NonNull String state)
  {
    return state.replace(' ', '_') + ".db";
  }

  @NonNull
  private static File fileFor(@NonNull Context context, @NonNull String state)
  {
    return new File(new File(context.getFilesDir(), "places"), fileName(state));
  }

  /// Called when the map's current region changes (same signal as the map download prompt).
  /// Queues that state's listings if they are not on the device yet.
  public static void onRegionChanged(@NonNull Context context, @Nullable String countryId)
  {
    final Context app = context.getApplicationContext();
    final String state = stateOf(countryId);
    if (state == null || fileFor(app, state).exists())
      return;
    // Same rule as map downloads: Wi-Fi, or mobile data if allowed in settings. Retried on the next region change.
    if (!NetworkPolicy.getCurrentNetworkUsageStatus())
      return;
    if (!sDownloading.add(state))
      return;
    DOWNLOADS.execute(() -> {
      try
      {
        download(app, state);
        toast(app, app.getString(R.string.pm_places_ready, state));
      }
      catch (Exception e)
      {
        toast(app, app.getString(R.string.pm_places_failed, state));
      }
      finally
      {
        sDownloading.remove(state);
        NotificationManagerCompat.from(app).cancel(NOTIFICATION_ID);
      }
    });
  }

  private static final int NOTIFICATION_ID = 4271;

  @SuppressLint("MissingPermission")
  private static void notifyProgress(@NonNull Context context, @NonNull String state, int percent)
  {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
               != PackageManager.PERMISSION_GRANTED)
      return;
    NotificationManagerCompat.from(context).notify(
        NOTIFICATION_ID, new NotificationCompat.Builder(context, DownloaderNotifier.CHANNEL_ID)
                             .setSmallIcon(R.drawable.ic_logo_small)
                             .setContentTitle(context.getString(R.string.pm_places_downloading, state))
                             .setProgress(100, percent, percent < 0)
                             .setOnlyAlertOnce(true)
                             .setOngoing(true)
                             .build());
  }

  @WorkerThread
  private static void download(@NonNull Context context, @NonNull String state) throws Exception
  {
    final File out = fileFor(context, state);
    final File part = new File(out.getPath() + ".part");
    //noinspection ResultOfMethodCallIgnored
    out.getParentFile().mkdirs();
    final URL url = new URL(context.getString(R.string.pm_places_base_url) + fileName(state));
    final HttpURLConnection conn = (HttpURLConnection) url.openConnection();
    try (InputStream in = conn.getInputStream(); FileOutputStream os = new FileOutputStream(part))
    {
      if (conn.getResponseCode() != HttpURLConnection.HTTP_OK)
        throw new IllegalStateException("HTTP " + conn.getResponseCode());
      final long total = conn.getContentLengthLong();
      notifyProgress(context, state, -1);
      final byte[] buf = new byte[64 * 1024];
      long done = 0;
      int shown = -1;
      for (int n; (n = in.read(buf)) > 0;)
      {
        os.write(buf, 0, n);
        done += n;
        final int percent = total > 0 ? (int) (done * 100 / total) : -1;
        if (percent != shown)
        {
          shown = percent;
          notifyProgress(context, state, percent);
        }
      }
    }
    finally
    {
      conn.disconnect();
    }
    // Only a complete file becomes visible to search.
    if (!part.renameTo(out))
      throw new IllegalStateException("rename failed");
  }

  /// Nearest matches for every word of the query (prefix match), closest first.
  @WorkerThread
  @NonNull
  static List<SearchResult> search(@NonNull Context context, @NonNull String query, double lat, double lon,
                                   boolean hasPosition)
  {
    final List<SearchResult> results = new ArrayList<>();
    final String state = stateAt(lat, lon);
    final String match = toMatch(query);
    if (state == null || match.isEmpty())
      return results;
    final File file = fileFor(context, state);
    if (!file.exists())
      return results;

    final double lonScale = Math.cos(Math.toRadians(lat));
    try (SQLiteDatabase db = SQLiteDatabase.openDatabase(file.getPath(), null, SQLiteDatabase.OPEN_READONLY);
         Cursor c = db.rawQuery("SELECT p.name, p.category, p.address, p.lat, p.lon FROM places_fts f "
                                    + "JOIN places p ON p.id = f.docid WHERE places_fts MATCH ? "
                                    + "ORDER BY (p.lat - ?) * (p.lat - ?) + (p.lon - ?) * (p.lon - ?) * ? LIMIT 20",
                                new String[] {match, s(lat), s(lat), s(lon), s(lon), s(lonScale * lonScale)}))
    {
      while (c.moveToNext())
      {
        final double pLat = c.getDouble(3);
        final double pLon = c.getDouble(4);
        final SearchResult.Description desc = new SearchResult.Description(
            FeatureId.EMPTY, c.getString(1), c.getString(2),
            hasPosition ? Framework.nativeGetDistanceAndAzimuthFromLatLon(pLat, pLon, lat, lon, 0).getDistance()
                        : app.organicmaps.sdk.util.Distance.EMPTY,
            capitalize(c.getString(1)), c.getString(0), "", SearchResult.OPEN_NOW_UNKNOWN, 0, 0, false);
        results.add(new SearchResult(c.getString(0), desc, pLat, pLon, new int[] {}, new int[] {},
                                     Popularity.defaultInstance()));
      }
    }
    catch (Exception ignored)
    {
      // A broken or half-written file just means no private results.
    }
    return results;
  }

  /// "joe's di" -> "joe* s* di*"; drops FTS syntax characters from user input.
  @NonNull
  static String toMatch(@NonNull String query)
  {
    final StringBuilder sb = new StringBuilder();
    for (String word : query.toLowerCase().split("[^\\p{L}\\p{N}]+"))
      if (!word.isEmpty())
        sb.append(sb.length() > 0 ? " " : "").append(word).append('*');
    return sb.toString();
  }

  @NonNull
  private static String capitalize(@Nullable String text)
  {
    return text == null || text.isEmpty() ? "" : Character.toUpperCase(text.charAt(0)) + text.substring(1);
  }

  private static String s(double v)
  {
    return Double.toString(v);
  }

  private static void toast(@NonNull Context context, @NonNull String text)
  {
    new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(context, text, Toast.LENGTH_SHORT).show());
  }
}
