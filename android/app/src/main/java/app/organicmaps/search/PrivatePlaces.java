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
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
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

  // Minimum PRAGMA user_version per kind of file; older files are replaced on the next region change.
  private static final String BUSINESS = ".db";
  private static final String ADDRESSES = "_addresses.db";
  private static final int BUSINESS_SCHEMA = 2;
  private static final int ADDRESSES_SCHEMA = 1;
  private static final long CHECK_EVERY_MS = 30L * 24 * 60 * 60 * 1000;

  /// Phone and website of offline results, looked up when one is opened.
  static final Map<SearchResult, String[]> EXTRAS = Collections.synchronizedMap(new WeakHashMap<>());

  /// Phone/website of the offline result just opened, shown by the map screen when its place card appears.
  @Nullable
  public static volatile String[] sPendingContact;

  /// Offline listings carry phone/website the map's place card can't show; offer them in a snackbar.
  public static void showContact(@NonNull android.app.Activity activity, @Nullable String[] contact)
  {
    if (contact == null)
      return;
    final String phone = contact[0];
    final String website = contact[1];
    final String text = phone != null ? phone + (website != null ? "  ·  " + website : "") : website;
    final android.content.Context context = activity;
    final com.google.android.material.snackbar.Snackbar bar = com.google.android.material.snackbar.Snackbar.make(
        activity.findViewById(android.R.id.content), text, 8000);
    bar.setAction(phone != null ? R.string.pm_call : R.string.pm_website, v -> {
      final android.net.Uri uri = phone != null ? android.net.Uri.parse("tel:" + phone)
                                                : android.net.Uri.parse(website.startsWith("http") ? website : "https://" + website);
      try
      {
        context.startActivity(new android.content.Intent(phone != null ? android.content.Intent.ACTION_DIAL
                                                                        : android.content.Intent.ACTION_VIEW, uri));
      }
      catch (android.content.ActivityNotFoundException ignored)
      {
        // No dialer or browser installed.
      }
    });
    bar.show();
  }

  /// Release asset and local file share one name; GitHub turns spaces into dots, so use underscores.
  @NonNull
  private static String fileName(@NonNull String state, @NonNull String kind)
  {
    return state.replace(' ', '_') + kind;
  }

  @NonNull
  private static File fileFor(@NonNull Context context, @NonNull String state, @NonNull String kind)
  {
    return new File(new File(context.getFilesDir(), "places"), fileName(state, kind));
  }

  private static int schemaOf(@NonNull File file)
  {
    try (SQLiteDatabase db = SQLiteDatabase.openDatabase(file.getPath(), null, SQLiteDatabase.OPEN_READONLY))
    {
      return db.getVersion();
    }
    catch (Exception e)
    {
      return -1;
    }
  }

  private static int minSchema(@NonNull String kind)
  {
    return kind.equals(BUSINESS) ? BUSINESS_SCHEMA : ADDRESSES_SCHEMA;
  }

  /// Marker whose age says when we last asked GitHub for newer data.
  @NonNull
  private static File checkedMarker(@NonNull File file)
  {
    return new File(file.getPath() + ".checked");
  }

  private static boolean upToDateLocally(@NonNull File file, @NonNull String kind)
  {
    if (!file.exists() || schemaOf(file) < minSchema(kind))
      return false;
    final File marker = checkedMarker(file);
    final long last = marker.exists() ? marker.lastModified() : file.lastModified();
    return System.currentTimeMillis() - last < CHECK_EVERY_MS;
  }

  /// HEAD request: is the published file newer than ours? Network errors count as "no".
  @WorkerThread
  private static boolean remoteIsNewer(@NonNull Context context, @NonNull File file, @NonNull String name)
  {
    try
    {
      final HttpURLConnection conn = (HttpURLConnection) new URL(context.getString(R.string.pm_places_base_url) + name)
                                         .openConnection();
      conn.setRequestMethod("HEAD");
      try
      {
        return conn.getResponseCode() == HttpURLConnection.HTTP_OK && conn.getLastModified() > file.lastModified();
      }
      finally
      {
        conn.disconnect();
      }
    }
    catch (Exception e)
    {
      return false;
    }
  }

  /// Called when the map's current region changes (same signal as the map download prompt).
  /// Queues that state's listings if they are not on the device yet.
  public static void onRegionChanged(@NonNull Context context, @Nullable String countryId)
  {
    final Context app = context.getApplicationContext();
    final String state = stateOf(countryId);
    if (state == null)
      return;
    for (String kind : new String[] {BUSINESS, ADDRESSES})
      queue(app, state, kind);
  }

  private static void queue(@NonNull Context app, @NonNull String state, @NonNull String kind)
  {
    final File file = fileFor(app, state, kind);
    if (upToDateLocally(file, kind))
      return;
    // Same rule as map downloads: Wi-Fi, or mobile data if allowed in settings. Retried on the next region change.
    if (!NetworkPolicy.getCurrentNetworkUsageStatus())
      return;
    final String name = fileName(state, kind);
    if (!sDownloading.add(name))
      return;
    DOWNLOADS.execute(() -> {
      try
      {
        if (file.exists() && schemaOf(file) >= minSchema(kind) && !remoteIsNewer(app, file, name))
        {
          //noinspection ResultOfMethodCallIgnored
          checkedMarker(file).delete();
          //noinspection ResultOfMethodCallIgnored
          checkedMarker(file).createNewFile();
          return;
        }
        download(app, state, name, file);
        //noinspection ResultOfMethodCallIgnored
        checkedMarker(file).delete();
        if (kind.equals(BUSINESS))
          toast(app, app.getString(R.string.pm_places_ready, state));
      }
      catch (Exception e)
      {
        toast(app, app.getString(R.string.pm_places_failed, state));
      }
      finally
      {
        sDownloading.remove(name);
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
  private static void download(@NonNull Context context, @NonNull String state, @NonNull String name,
                               @NonNull File out) throws Exception
  {
    final File part = new File(out.getPath() + ".part");
    //noinspection ResultOfMethodCallIgnored
    out.getParentFile().mkdirs();
    final URL url = new URL(context.getString(R.string.pm_places_base_url) + name);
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
    searchAddresses(context, state, query, lat, lon, hasPosition, results);
    final File file = fileFor(context, state, BUSINESS);
    if (!file.exists())
      return results;

    final double lonScale = Math.cos(Math.toRadians(lat));
    final boolean hasContact = schemaOf(file) >= 2;
    try (SQLiteDatabase db = SQLiteDatabase.openDatabase(file.getPath(), null, SQLiteDatabase.OPEN_READONLY);
         Cursor c = db.rawQuery("SELECT p.name, p.category, p.address, p.lat, p.lon"
                                    + (hasContact ? ", p.phone, p.website" : ", NULL, NULL") + " FROM places_fts f "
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
        final SearchResult result = new SearchResult(c.getString(0), desc, pLat, pLon, new int[] {}, new int[] {},
                                                     Popularity.defaultInstance());
        if (c.getString(5) != null || c.getString(6) != null)
          EXTRAS.put(result, new String[] {c.getString(5), c.getString(6)});
        results.add(result);
      }
    }
    catch (Exception ignored)
    {
      // A broken or half-written file just means no private results.
    }
    return results;
  }

  // Spelled-out street words -> the abbreviations the address data uses.
  private static final Map<String, String> STREET_WORDS = Map.ofEntries(
      Map.entry("street", "st"), Map.entry("avenue", "ave"), Map.entry("road", "rd"), Map.entry("drive", "dr"),
      Map.entry("boulevard", "blvd"), Map.entry("lane", "ln"), Map.entry("court", "ct"), Map.entry("place", "pl"),
      Map.entry("highway", "hwy"), Map.entry("parkway", "pkwy"), Map.entry("circle", "cir"),
      Map.entry("terrace", "ter"), Map.entry("north", "n"), Map.entry("south", "s"), Map.entry("east", "e"),
      Map.entry("west", "w"));

  /// "1234 main street" -> house number 1234 on streets matching "main* st*", nearest first.
  @WorkerThread
  private static void searchAddresses(@NonNull Context context, @NonNull String state, @NonNull String query,
                                      double lat, double lon, boolean hasPosition, @NonNull List<SearchResult> out)
  {
    final java.util.regex.Matcher m = java.util.regex.Pattern.compile("^\\s*(\\d+[a-zA-Z]?)\\s+(.+)$").matcher(query);
    final File file = fileFor(context, state, ADDRESSES);
    if (!m.matches() || !file.exists())
      return;
    final StringBuilder words = new StringBuilder();
    for (String w : m.group(2).toLowerCase().split("[^\\p{L}\\p{N}]+"))
      if (!w.isEmpty())
        words.append(words.length() > 0 ? " " : "").append(STREET_WORDS.getOrDefault(w, w)).append('*');
    if (words.length() == 0)
      return;
    final double lonScale = Math.cos(Math.toRadians(lat));
    try (SQLiteDatabase db = SQLiteDatabase.openDatabase(file.getPath(), null, SQLiteDatabase.OPEN_READONLY);
         Cursor c = db.rawQuery("SELECT s.street, s.city, s.postcode, a.lat / 1e6, a.lon / 1e6 FROM streets_fts f "
                                    + "JOIN streets s ON s.id = f.docid JOIN addr a ON a.street_id = s.id "
                                    + "WHERE streets_fts MATCH ? AND a.number = ? "
                                    + "ORDER BY (a.lat / 1e6 - ?) * (a.lat / 1e6 - ?) + (a.lon / 1e6 - ?) * (a.lon / 1e6 - ?) * ? "
                                    + "LIMIT 5",
                                new String[] {words.toString(), m.group(1).toUpperCase(), s(lat), s(lat), s(lon), s(lon),
                                              s(lonScale * lonScale)}))
    {
      while (c.moveToNext())
      {
        final double pLat = c.getDouble(3);
        final double pLon = c.getDouble(4);
        final String title = m.group(1).toUpperCase() + " " + titleCase(c.getString(0));
        final String where = titleCase(c.getString(1)) + (c.getString(2).isEmpty() ? "" : " " + c.getString(2));
        final SearchResult.Description desc = new SearchResult.Description(
            FeatureId.EMPTY, "Address", where,
            hasPosition ? Framework.nativeGetDistanceAndAzimuthFromLatLon(pLat, pLon, lat, lon, 0).getDistance()
                        : app.organicmaps.sdk.util.Distance.EMPTY,
            "Address", title, "", SearchResult.OPEN_NOW_UNKNOWN, 0, 0, false);
        out.add(new SearchResult(title, desc, pLat, pLon, new int[] {}, new int[] {}, Popularity.defaultInstance()));
      }
    }
    catch (Exception ignored)
    {
      // A broken or half-written file just means no address results.
    }
  }

  static boolean isAddress(@NonNull SearchResult result)
  {
    return result.description != null && "Address".equals(result.description.localizedFeatureType);
  }

  @NonNull
  private static String titleCase(@Nullable String text)
  {
    if (text == null)
      return "";
    final StringBuilder sb = new StringBuilder(text.length());
    boolean start = true;
    for (char ch : text.toCharArray())
    {
      sb.append(start ? Character.toUpperCase(ch) : Character.toLowerCase(ch));
      start = !Character.isLetterOrDigit(ch);
    }
    return sb.toString();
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
