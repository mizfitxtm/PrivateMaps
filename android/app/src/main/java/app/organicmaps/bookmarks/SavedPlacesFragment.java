package app.organicmaps.bookmarks;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import app.organicmaps.MwmActivity;
import app.organicmaps.R;
import app.organicmaps.sdk.bookmarks.data.BookmarkCategory;
import app.organicmaps.sdk.bookmarks.data.BookmarkInfo;
import app.organicmaps.sdk.bookmarks.data.BookmarkManager;
import app.organicmaps.util.Graphics;
import app.organicmaps.util.UiUtils;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

public class SavedPlacesFragment extends Fragment
{
  private static final String PREF_ORDER = "PmPlacesOrder";

  private final List<BookmarkInfo> mPlaces = new ArrayList<>();
  private final PlacesAdapter mAdapter = new PlacesAdapter();
  private ItemTouchHelper mTouchHelper;
  private TextView mEmpty;

  @Nullable
  @Override
  public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                           @Nullable Bundle savedInstanceState)
  {
    return inflater.inflate(R.layout.fragment_pm_places, container, false);
  }

  @Override
  public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState)
  {
    mEmpty = view.findViewById(R.id.pm_places_empty);
    final RecyclerView list = view.findViewById(R.id.pm_places_list);
    list.setLayoutManager(new LinearLayoutManager(requireContext()));
    list.setAdapter(mAdapter);
    mTouchHelper = new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0) {
      @Override
      public boolean onMove(@NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder from,
                            @NonNull RecyclerView.ViewHolder to)
      {
        final int a = from.getBindingAdapterPosition();
        final int b = to.getBindingAdapterPosition();
        Collections.swap(mPlaces, a, b);
        mAdapter.notifyItemMoved(a, b);
        return true;
      }

      @Override
      public void onSwiped(@NonNull RecyclerView.ViewHolder holder, int direction) {}

      @Override
      public void clearView(@NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder holder)
      {
        super.clearView(rv, holder);
        saveOrder();
      }
    });
    mTouchHelper.attachToRecyclerView(list);

    requireActivity().addMenuProvider(new MenuProvider() {
      @Override
      public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater)
      {
        menu.add(Menu.NONE, R.id.pm_places_lists, Menu.NONE, R.string.pm_lists)
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
      }

      @Override
      public boolean onMenuItemSelected(@NonNull MenuItem item)
      {
        if (item.getItemId() != R.id.pm_places_lists)
          return false;
        BookmarkCategoriesActivity.start(requireActivity());
        return true;
      }
    }, getViewLifecycleOwner(), Lifecycle.State.RESUMED);
  }

  @Override
  public void onResume()
  {
    super.onResume();
    reload();
  }

  @SuppressLint("NotifyDataSetChanged")
  private void reload()
  {
    mPlaces.clear();
    // shortcut: nested child lists are skipped, add getChildrenCategories() if they get used.
    for (BookmarkCategory category : BookmarkManager.INSTANCE.getCategories())
    {
      for (int i = 0; i < category.getBookmarksCount(); i++)
      {
        final BookmarkInfo info = BookmarkManager.INSTANCE.getBookmarkInfo(
            BookmarkManager.INSTANCE.getBookmarkIdByPosition(category.getId(), i));
        if (info != null)
          mPlaces.add(info);
      }
    }
    final String saved = prefs().getString(PREF_ORDER, "");
    sortByOrder(mPlaces, SavedPlacesFragment::key, saved.isEmpty() ? List.of() : Arrays.asList(saved.split("\n")));
    mAdapter.notifyDataSetChanged();
    UiUtils.showIf(mPlaces.isEmpty(), mEmpty);
  }

  private void saveOrder()
  {
    final List<String> keys = new ArrayList<>();
    for (BookmarkInfo place : mPlaces)
      keys.add(key(place));
    prefs().edit().putString(PREF_ORDER, TextUtils.join("\n", keys)).apply();
  }

  private SharedPreferences prefs()
  {
    return PreferenceManager.getDefaultSharedPreferences(requireContext());
  }

  // Bookmark ids change between launches, so the order is keyed by name and position.
  static String key(@NonNull BookmarkInfo place)
  {
    return String.format(Locale.US, "%s|%.5f,%.5f", place.getName().replace('\n', ' '), place.getLat(), place.getLon());
  }

  // Places not in the saved order (newly saved) come first; the rest keep the user's order.
  static <T> void sortByOrder(@NonNull List<T> items, @NonNull Function<T, String> key, @NonNull List<String> saved)
  {
    final Map<String, Integer> index = new HashMap<>();
    for (int i = 0; i < saved.size(); i++)
      index.putIfAbsent(saved.get(i), i);
    Collections.sort(items, (a, b) -> Integer.compare(index.getOrDefault(key.apply(a), -1),
                                                      index.getOrDefault(key.apply(b), -1)));
  }

  private void open(@NonNull BookmarkInfo place)
  {
    final Intent i = new Intent(requireActivity(), MwmActivity.class);
    i.putExtra(MwmActivity.EXTRA_CATEGORY_ID, place.getCategoryId());
    i.putExtra(MwmActivity.EXTRA_BOOKMARK_ID, place.getBookmarkId());
    i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
    startActivity(i);
  }

  private class PlacesAdapter extends RecyclerView.Adapter<PlaceHolder>
  {
    @NonNull
    @Override
    public PlaceHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType)
    {
      return new PlaceHolder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_pm_place, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull PlaceHolder holder, int position)
    {
      holder.bind(mPlaces.get(position));
    }

    @Override
    public int getItemCount()
    {
      return mPlaces.size();
    }
  }

  private class PlaceHolder extends RecyclerView.ViewHolder
  {
    private final ImageView mIcon;
    private final TextView mName;
    private final TextView mAddress;

    @SuppressLint("ClickableViewAccessibility")
    PlaceHolder(@NonNull View view)
    {
      super(view);
      mIcon = view.findViewById(R.id.pm_place_icon);
      mName = view.findViewById(R.id.pm_place_name);
      mAddress = view.findViewById(R.id.pm_place_address);
      view.setOnClickListener(v -> {
        final int pos = getBindingAdapterPosition();
        if (pos != RecyclerView.NO_POSITION)
          open(mPlaces.get(pos));
      });
      view.findViewById(R.id.pm_place_drag).setOnTouchListener((v, event) -> {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN)
          mTouchHelper.startDrag(this);
        return false;
      });
    }

    void bind(@NonNull BookmarkInfo place)
    {
      mIcon.setImageDrawable(Graphics.drawCircleAndImage(place.getIcon().argb(), R.dimen.track_circle_size,
                                                         place.getIcon().getResId(), R.dimen.bookmark_icon_size,
                                                         mIcon.getContext()));
      mName.setText(place.getName());
      final String address = TextUtils.isEmpty(place.getAddress()) ? place.getFeatureType() : place.getAddress();
      mAddress.setText(address);
      UiUtils.showIf(!TextUtils.isEmpty(address) && !address.equals(place.getName()), mAddress);
    }
  }
}
