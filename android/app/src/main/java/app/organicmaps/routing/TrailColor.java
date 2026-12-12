package app.organicmaps.routing;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.preference.PreferenceManager;
import app.organicmaps.R;
import app.organicmaps.sdk.Framework;

/// Private Maps: user-chosen colour of the route trail, shared by phone navigation and Android Auto.
public final class TrailColor
{
  private TrailColor() {}

  /// 0xRRGGBB from Settings → Navigation → Trail colour (pink by default).
  public static int get(@NonNull Context context)
  {
    final String hex = PreferenceManager.getDefaultSharedPreferences(context).getString(
        context.getString(R.string.pref_pm_trail_color), "FF2E88");
    try
    {
      return Integer.parseInt(hex, 16);
    }
    catch (NumberFormatException e)
    {
      return 0xFF2E88;
    }
  }

  /// Opaque ARGB for views.
  public static int argb(@NonNull Context context)
  {
    return 0xFF000000 | get(context);
  }

  public static void apply(@NonNull Context context)
  {
    Framework.nativeSetRouteColor(get(context));
  }
}
