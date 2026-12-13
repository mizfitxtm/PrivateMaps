package app.organicmaps.car.renderer;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;
import androidx.car.app.CarContext;
import androidx.lifecycle.LifecycleOwner;
import android.view.View;
import app.organicmaps.sdk.MapController;
import app.organicmaps.sdk.MapView;
import app.organicmaps.sdk.display.DisplayManager;
import app.organicmaps.sdk.display.DisplayType;
import app.organicmaps.sdk.location.LocationHelper;
import app.organicmaps.sdk.util.StringUtils;
import app.organicmaps.widget.CurrentSpeedView;

@RequiresApi(23)
class SurfaceRenderer extends Renderer
{
  @NonNull
  private final MapController mMapController;

  @NonNull
  private final SurfaceCallback mSurfaceCallback;
  private int mSpeedLimit = -1;
  private double mSpeedMps = -1;

  public SurfaceRenderer(@NonNull CarContext carContext, @NonNull DisplayManager displayManager,
                         @NonNull LocationHelper locationHelper, @NonNull LifecycleOwner lifecycleOwner)
  {
    super(carContext, displayManager, locationHelper, lifecycleOwner);

    mMapController = new MapController(new MapView(carContext, DisplayType.Car), locationHelper,
                                       getMapRenderingListener(), null, false);
    mLifecycleOwner.getLifecycle().addObserver(mMapController);
    mSurfaceCallback = new SurfaceCallback(mCarContext, mMapController);
    setSurfaceCallback(mSurfaceCallback);
    mMapController.setCarNavigationView(true);
  }

  @Override
  public void enable()
  {
    super.enable();

    mMapController.setCarNavigationView(true);
    mMapController.onStart(mLifecycleOwner);
    mMapController.updateMyPositionRoutingOffset(mSurfaceCallback.routingOffset());
    mSurfaceCallback.startPresenting();
  }

  @Override
  public void disable()
  {
    super.disable();

    mMapController.setCarNavigationView(false);
    mMapController.onPause(mLifecycleOwner);
    mSurfaceCallback.stopPresenting();
    mMapController.onStop(mLifecycleOwner);
  }

  @Override
  public void setSpeedLimit(int speedLimit, boolean speedLimitExceeded)
  {
    mSpeedLimit = speedLimit;
    mSurfaceCallback.getSpeedLimitView().setSpeedLimit(speedLimit, false);
    mSurfaceCallback.updatePillVisibility();
    applySpeedColor();
  }

  // Same colours as the phone's speed card: dark, orange when over, red at 5+ over.
  private void applySpeedColor()
  {
    final CurrentSpeedView view = mSurfaceCallback.getCurrentSpeedView();
    final int speed = mSpeedMps < 0 ? -1 : StringUtils.nativeFormatSpeed(mSpeedMps);
    view.setAlert(false);
    view.setTextColor(app.organicmaps.routing.NavigationController.speedColor(speed, mSpeedLimit));
  }

  @Override
  public void setCurrentSpeed(double speedMps)
  {
    final CurrentSpeedView view = mSurfaceCallback.getCurrentSpeedView();
    mSpeedMps = speedMps;
    view.setCurrentSpeed(speedMps);
    view.setVisibility(View.VISIBLE);
    mSurfaceCallback.updatePillVisibility();
    applySpeedColor();
  }

  @Override
  public void hideCurrentSpeed()
  {
    mSurfaceCallback.getCurrentSpeedView().setVisibility(View.GONE);
    mSurfaceCallback.updatePillVisibility();
  }

  @Override
  public void onDestroy(@NonNull LifecycleOwner owner)
  {
    super.onDestroy(owner);
    mSurfaceCallback.releaseDisplayAndPresentation();
  }
}
