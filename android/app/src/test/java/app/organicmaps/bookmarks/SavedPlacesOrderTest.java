package app.organicmaps.bookmarks;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class SavedPlacesOrderTest
{
  @Test
  public void newPlacesFirstThenSavedOrder()
  {
    final List<String> places = new ArrayList<>(List.of("home", "gym", "new", "work"));
    SavedPlacesFragment.sortByOrder(places, s -> s, List.of("work", "home", "gym", "deleted"));
    assertEquals(List.of("new", "work", "home", "gym"), places);
  }

  @Test
  public void noSavedOrderKeepsListOrder()
  {
    final List<String> places = new ArrayList<>(List.of("b", "a", "c"));
    SavedPlacesFragment.sortByOrder(places, s -> s, List.of());
    assertEquals(List.of("b", "a", "c"), places);
  }
}
