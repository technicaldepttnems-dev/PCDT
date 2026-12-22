package vn.hud.cyd;
import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.View;
import android.widget.*;
import org.json.JSONObject;
import java.util.*;

public class MainActivity extends Activity {
  @Override protected void onCreate(Bundle saved) {
    super.onCreate(saved);
    if (Build.VERSION.SDK_INT >= 31) requestPermissions(new String[]{"android.permission.BLUETOOTH_CONNECT", "android.permission.ACCESS_FINE_LOCATION", "android.permission.ACCESS_COARSE_LOCATION"}, 1);
    else requestPermissions(new String[]{"android.permission.ACCESS_FINE_LOCATION", "android.permission.ACCESS_COARSE_LOCATION"}, 1);
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setFitsSystemWindows(true);
    root.setKeepScreenOn(true);
    button(root, "Cho phép đọc thông báo", () -> startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")));
    button(root, "Chọn CYD (ghép đôi trước)", this::pick);
    button(root, "Dừng chạy nền", () -> {
      getSharedPreferences("hud", 0).edit().remove("mac").apply();
      stopService(new Intent(this, HudService.class));
    });
    button(root, "Nhận WazeMod từ máy khác", () -> {
      try { Hud.listen(BluetoothAdapter.getDefaultAdapter()); toast("Đang chờ kết nối"); } catch (SecurityException e) { toast("Thiếu quyền Bluetooth"); }
    });
    button(root, "Xem thông báo thô", () -> new AlertDialog.Builder(this).setMessage(Hud.log.isEmpty() ? "Chưa có" : Hud.log)
      .setPositiveButton("Chép", (d, w) -> ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("log", Hud.log))).show());
    HudView hud = new HudView(this);
    hud.light = getPreferences(0).getBoolean("light", false);
    button(root, "Đổi giao diện HUD", () -> {
      hud.light = !hud.light; getPreferences(0).edit().putBoolean("light", hud.light).apply(); hud.invalidate();
    });
    button(root, "Mở Google Maps", () -> {
      try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("geo:0,0?q=")).setPackage("com.google.android.apps.maps")); }
      catch (Exception e) { toast("Máy chưa có Google Maps"); }
    });
    root.addView(hud, new LinearLayout.LayoutParams(-1, 0, 1));
    setContentView(root);
  }
  @Override protected void onResume() {
    super.onResume();
    if (getSharedPreferences("hud", 0).contains("mac")) start();
  }
  @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
    if (getSharedPreferences("hud", 0).contains("mac")) start();
  }
  void start() {
    try {
      Intent i = new Intent(this, HudService.class);
      if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
    } catch (Exception e) { toast("Không chạy nền được"); }
  }
  void button(LinearLayout l, String t, Runnable r) { Button b = new Button(this); b.setText(t); b.setOnClickListener(v -> r.run()); l.addView(b); }
  void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
  void pick() {
    try {
      List<BluetoothDevice> list = new ArrayList<>(BluetoothAdapter.getDefaultAdapter().getBondedDevices());
      String[] names = new String[list.size()];
      for (int i = 0; i < names.length; i++) names[i] = list.get(i).getName();
      new AlertDialog.Builder(this).setItems(names, (d, i) -> {
        getSharedPreferences("hud", 0).edit().putString("mac", list.get(i).getAddress()).apply();
        start();
      }).show();
    } catch (Exception e) { toast("Bật Bluetooth và cấp quyền trước"); }
  }

  static class HudView extends View {
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    boolean light;
    HudView(Context c) { super(c); setBackgroundColor(Color.BLACK); p.setTextAlign(Paint.Align.CENTER); p.setTypeface(Typeface.DEFAULT_BOLD); }
    void text(Canvas c, String s, float x, float y, float size, int color) { p.setColor(color); p.setTextSize(size); c.drawText(s, x, y, p); }
    void sign(Canvas c, float x, float y, float r, int v) {
      p.setColor(Color.RED); c.drawCircle(x, y, r, p);
      p.setColor(Color.WHITE); c.drawCircle(x, y, r * .78f, p);
      text(c, "" + v, x, y + r * .3f, r * .85f, Color.BLACK);
    }
    void line(Canvas c, float x1, float y1, float x2, float y2, float wide, int color) {
      p.setColor(color); p.setStrokeWidth(wide); p.setStrokeCap(Paint.Cap.ROUND); c.drawLine(x1, y1, x2, y2, p);
    }
    void box(Canvas c, float x, float y, float hw, float hh, int color) { p.setColor(color); c.drawRoundRect(x - hw, y - hh, x + hw, y + hh, hw * .4f, hw * .4f, p); }
    void drawLight(Canvas c, JSONObject s, float w, float h, float u) {
      int lim = s.optInt("lim"), spd = s.optInt("spd"), dst = s.optInt("dst", -1), t = s.optInt("trn"), ad = s.optInt("alrD", -1);
      text(c, "HUD CYD  " + android.text.format.DateFormat.format("HH:mm", System.currentTimeMillis()), w / 2, h * .08f, u * .7f, 0xFF008A50);
      float x = w * .27f, y = h * .25f;
      if (lim > 0) sign(c, x, y, u * 1.6f, lim);
      else { p.setColor(0xFFDC2626); c.drawCircle(x, y, u * 1.6f, p); text(c, "--", x, y + u * .4f, u * 1.4f, Color.WHITE); }
      text(c, s.has("spd") ? "" + spd : "--", w * .7f, y + u * .5f, u * 2.6f, lim > 0 && spd > lim ? Color.RED : 0xFF0F172A);
      text(c, "km/h", w * .7f, y + u * 1.4f, u * .7f, 0xFF475569);
      String label = s.optString("txt");
      if (label.isEmpty() && s.optInt("alr") > 0) label = "Cảnh báo " + s.optInt("alr");
      if (!label.isEmpty()) text(c, label + (ad >= 0 ? " " + ad + "m" : ""), w / 2, h * .44f, u * .65f, 0xFFD97706);
      line(c, w * .35f, h * .48f, w * .08f, h * .86f, u * .2f, 0xFF38BDF8);
      line(c, w * .65f, h * .48f, w * .92f, h * .86f, u * .2f, 0xFF38BDF8);
      float m = w / 2, b = h * .7f;
      box(c, m, b + u * 1.1f, u * .25f, u * .7f, 0xFF222222);
      box(c, m, b, u * .9f, u * .8f, 0xFFD6D3D1);
      box(c, m, b - u * .5f, u * .55f, u * .7f, 0xFF27272A);
      box(c, m, b + u * .1f, u * .45f, u * .15f, 0xFFDC2626);
      line(c, m - u * 1.2f, b - u * 1.1f, m + u * 1.2f, b - u * 1.1f, u * .2f, 0xFF27272A);
      box(c, m - u * 1.3f, b - u * 1.6f, u * .3f, u * .2f, 0xFF52525B);
      box(c, m + u * 1.3f, b - u * 1.6f, u * .3f, u * .2f, 0xFF52525B);
      String turn = t == 2 ? "← " : t == 3 ? "→ " : t == 4 ? "↖ " : t == 5 ? "↗ " : t == 1 ? "↑ " : t == 8 ? "↶ " : "";
      text(c, turn + (dst >= 0 ? dst + " m" : ""), m, h * .9f, u * .8f, 0xFF008A50);
      text(c, s.optString("st2", s.optString("st")), m, h * .94f, u * .55f, 0xFF475569);
      text(c, Hud.link, m, h * .98f, u * .4f, Color.GRAY);
    }

    @Override protected void onDraw(Canvas c) {
      float w = getWidth(), h = getHeight(), u = Math.min(w, h) / 10;
      JSONObject s = Hud.merged();
      setBackgroundColor(light ? Color.WHITE : Color.BLACK);
      int lim = s.optInt("lim"), av = s.optInt("alrV"), ad = s.optInt("alrD", -1), dst = s.optInt("dst", -1), spd = s.optInt("spd");
      if (light) { drawLight(c, s, w, h, u); postInvalidateDelayed(500); return; }
      if (lim > 0) sign(c, w * .27f, u * 1.6f, u * 1.3f, lim);
      if (av > 0) sign(c, w * .73f, u * 1.6f, u * 1.3f, av);
      String label = s.optString("txt");
      if (label.isEmpty() && s.optInt("alr") > 0) label = "Cảnh báo " + s.optInt("alr");
      if (label.isEmpty() && s.optInt("avg") > 0) label = "Cấm vượt";
      text(c, label + (ad >= 0 ? " " + ad + "m" : ""), w / 2, h * .38f, u * .7f, Color.YELLOW);
      text(c, s.has("spd") ? "" + spd : "--", w / 2, h * .65f, u * 3.5f, lim > 0 && spd > lim ? Color.RED : Color.WHITE);
      int t = s.optInt("trn");
      String turn = t == 2 ? "← " : t == 3 ? "→ " : t == 4 ? "↖ " : t == 5 ? "↗ " : t == 1 ? "↑ " : t == 8 ? "↶ " : "";
      text(c, turn + (dst >= 0 ? dst + " m" : ""), w / 2, h * .78f, u, Color.CYAN);
      text(c, s.optString("st2", s.optString("st")), w / 2, h * .87f, u * .7f, Color.WHITE);
      text(c, Hud.link, w / 2, h * .97f, u * .45f, Color.GRAY);
      postInvalidateDelayed(500);
    }
  }
}
