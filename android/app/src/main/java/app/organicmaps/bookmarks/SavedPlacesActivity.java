package app.organicmaps.bookmarks;

import android.app.Activity;
import android.content.Intent;
import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import app.organicmaps.R;
import app.organicmaps.base.BaseToolbarActivity;

// Private Maps: one tap from the star button to every saved place; lists stay one tap further.
public class SavedPlacesActivity extends BaseToolbarActivity
{
  @Override
  protected int getToolbarTitle()
  {
    return R.string.bookmarks_and_tracks;
  }

  @Override
  protected Class<? extends Fragment> getFragmentClass()
  {
    return SavedPlacesFragment.class;
  }

  public static void start(@NonNull Activity context)
  {
    context.startActivity(new Intent(context, SavedPlacesActivity.class));
  }
}
