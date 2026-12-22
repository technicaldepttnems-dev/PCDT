package vn.hud.cyd;
import android.app.*;
import android.bluetooth.BluetoothAdapter;
import android.content.*;
import android.content.pm.*;
import android.location.*;
import android.os.*;

// Chạy nền: giữ Bluetooth và GPS khi Google Maps đang ở trên màn hình
public class HudService extends Service {
  private final LocationListener gps = new LocationListener() {
    public void onLocationChanged(Location l) { Hud.gps = Math.round(l.getSpeed() * 3.6f); Hud.gpsAt = System.currentTimeMillis(); }
    public void onStatusChanged(String p, int s, Bundle b) { }
    public void onProviderEnabled(String p) { }
    public void onProviderDisabled(String p) { }
  };

  @Override public IBinder onBind(Intent i) { return null; }

  @Override public int onStartCommand(Intent i, int flags, int id) {
    try {
      Notification.Builder b;
      if (Build.VERSION.SDK_INT >= 26) {
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("hud", "HUD", NotificationManager.IMPORTANCE_LOW));
        b = new Notification.Builder(this, "hud");
      } else b = new Notification.Builder(this);
      Notification n = b.setSmallIcon(android.R.drawable.ic_menu_compass).setContentTitle("HUD CYD đang chạy")
        .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE)).build();
      boolean loc = checkSelfPermission("android.permission.ACCESS_FINE_LOCATION") == PackageManager.PERMISSION_GRANTED;
      if (Build.VERSION.SDK_INT >= 29)
        startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE | (loc ? ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION : 0));
      else startForeground(1, n);
      LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
      lm.removeUpdates(gps);
      if (loc) lm.requestLocationUpdates("gps", 1000, 0, gps);
      String mac = getSharedPreferences("hud", 0).getString("mac", null);
      if (mac != null) Hud.connect(BluetoothAdapter.getDefaultAdapter().getRemoteDevice(mac));
    } catch (Exception e) { Hud.link = "Không chạy nền được, kiểm tra quyền"; stopSelf(); }
    return START_STICKY;
  }

  @Override public void onDestroy() {
    ((LocationManager) getSystemService(LOCATION_SERVICE)).removeUpdates(gps);
    Hud.disconnect();
  }
}
