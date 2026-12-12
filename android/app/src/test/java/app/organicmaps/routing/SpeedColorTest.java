package app.organicmaps.routing;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class SpeedColorTest
{
  private static final int DARK = 0xFF111111;
  private static final int ORANGE = 0xFFE08A1E;
  private static final int RED = 0xFFE0245E;

  @Test
  public void colourFollowsHowFarOverTheLimit()
  {
    assertEquals(DARK, NavigationController.speedColor(45, 45));
    assertEquals(ORANGE, NavigationController.speedColor(46, 45));
    assertEquals(ORANGE, NavigationController.speedColor(49, 45));
    assertEquals(RED, NavigationController.speedColor(50, 45));
    assertEquals(DARK, NavigationController.speedColor(80, 0)); // unknown limit
  }
}
