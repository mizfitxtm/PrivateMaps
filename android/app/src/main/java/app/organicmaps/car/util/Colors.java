package app.organicmaps.car.util;

import androidx.car.app.model.CarColor;

public final class Colors
{
  public static final CarColor DEFAULT = CarColor.DEFAULT;
  // Private Maps palette: pink accents, navy instruction card.
  private static final CarColor PINK = CarColor.createCustom(0xFFFF2E88, 0xFFFF2E88);
  // Trip estimates only accept standard colours; PRIMARY is pink via the car theme (styles-car.xml).
  public static final CarColor DISTANCE = CarColor.PRIMARY;
  public static final CarColor LOCATION_TINT = PINK;
  public static final CarColor OPENING_HOURS_OPEN = CarColor.GREEN;
  public static final CarColor OPENING_HOURS_CLOSES_SOON = CarColor.YELLOW;
  public static final CarColor OPENING_HOURS_CLOSED = CarColor.RED;
  public static final CarColor START_NAVIGATION = PINK;
  public static final CarColor NAVIGATION_TEMPLATE_BACKGROUND = CarColor.createCustom(0xFF1B2238, 0xFF1B2238);
  public static final CarColor BUTTON_ACCEPT = CarColor.GREEN;

  private Colors() {}
}
