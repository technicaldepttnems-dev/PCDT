package vn.hud.cyd;
import android.bluetooth.*;
import org.json.JSONObject;
import java.io.*;
import java.util.UUID;

class Hud {
  static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
  static volatile JSONObject state = new JSONObject();
  static volatile long at, gpsAt;
  static volatile JSONObject map;
  static volatile int gps;
  static volatile String log = "", link = "Chưa nối CYD";
  private static Thread sender, server;
  private static String mac;

  static boolean live() {
    long now = System.currentTimeMillis();
    return now - at < 10000 || map != null || now - gpsAt < 5000;
  }

  // Gộp cảnh báo (GOFA/Waze), chỉ đường (Google Maps) và tốc độ GPS
  static JSONObject merged() {
    long now = System.currentTimeMillis();
    JSONObject o = new JSONObject();
    try {
      o.put("v", 1).put("t", "s");
      for (JSONObject src : new JSONObject[]{now - at < 10000 ? state : null, map}) {
        if (src == null) continue;
        for (java.util.Iterator<String> i = src.keys(); i.hasNext(); ) { String k = i.next(); o.put(k, src.get(k)); }
      }
      if (!o.has("spd") && now - gpsAt < 5000) o.put("spd", gps);
    } catch (Exception e) { }
    return o;
  }

  static void update(JSONObject o) { state = o; at = System.currentTimeMillis(); }

  static synchronized void connect(final BluetoothDevice dev) {
    // Đang nối đúng thiết bị này thì giữ nguyên, tránh ngắt mỗi lần mở lại app
    if (sender != null && sender.isAlive() && dev.getAddress().equals(mac)) return;
    if (sender != null) sender.interrupt();
    mac = dev.getAddress();
    sender = new Thread(() -> {
      while (!Thread.currentThread().isInterrupted()) {
        try (BluetoothSocket s = dev.createRfcommSocketToServiceRecord(SPP)) {
          s.connect(); link = "Đã nối " + dev.getName();
          while (!Thread.currentThread().isInterrupted()) {
            if (live()) s.getOutputStream().write((merged() + "\n").getBytes("UTF-8"));
            Thread.sleep(500);
          }
        } catch (InterruptedException e) { return; }
        catch (Exception e) { link = "Mất kết nối, đang thử lại"; }
        try { Thread.sleep(3000); } catch (InterruptedException e) { return; }
      }
    });
    sender.start();
  }

  static synchronized void disconnect() {
    if (sender != null) sender.interrupt();
    sender = null; link = "Chưa nối CYD";
  }

  // Dùng khi app chạy trên máy thứ hai: WazeMod ở máy chính gửi HLP/1 sang đây
  static synchronized void listen(final BluetoothAdapter a) {
    if (server != null) return;
    server = new Thread(() -> {
      try (BluetoothServerSocket ss = a.listenUsingRfcommWithServiceRecord("HUD", SPP)) {
        while (true) {
          try (BluetoothSocket s = ss.accept()) {
            BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream(), "UTF-8"));
            for (String l; (l = r.readLine()) != null; ) {
              try { JSONObject o = new JSONObject(l); if ("s".equals(o.optString("t"))) update(o); } catch (Exception bad) { }
            }
          } catch (IOException e) { }
        }
      } catch (Exception e) { link = "Không mở được máy chủ Bluetooth"; }
    });
    server.start();
  }
}
