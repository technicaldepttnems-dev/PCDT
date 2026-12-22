#include <TFT_eSPI.h>
#include <BluetoothSerial.h>
#include <ArduinoJson.h>
TFT_eSPI tft; BluetoothSerial bt;
char line[2560]; size_t n = 0; uint32_t last = 0; String c[6];
bool over = false, lit = false; uint32_t blinkAt = 0;

// Font TFT không có dấu tiếng Việt nên chuyển về không dấu
String plain(const char* s) {
  String o;
  while (*s) {
    uint8_t a = *s++; uint32_t u = a;
    if (a >= 0xE0 && s[0] && s[1]) { u = (a & 15) << 12 | (s[0] & 63) << 6 | (s[1] & 63); s += 2; }
    else if (a >= 0xC0 && *s) u = (a & 31) << 6 | (*s++ & 63);
    char r = '?';
    if (u < 128) r = u;
    else if (u >= 0x1EA0 && u <= 0x1EF9) {
      r = u < 0x1EB8 ? 'A' : u < 0x1EC8 ? 'E' : u < 0x1ECC ? 'I' : u < 0x1EE4 ? 'O' : u < 0x1EF2 ? 'U' : 'Y';
      if (u & 1) r += 32;
    } else if (u >= 0xC0 && u <= 0xFF) r = "AAAAAAACEEEEIIIIDNOOOOOxOUUUUYTsaaaaaaaceeeeiiiidnooooo/ouuuuyty"[u - 0xC0];
    else if (u == 0x102) r = 'A'; else if (u == 0x103) r = 'a';
    else if (u == 0x110) r = 'D'; else if (u == 0x111) r = 'd';
    else if (u == 0x128) r = 'I'; else if (u == 0x129) r = 'i';
    else if (u == 0x168 || u == 0x1AF) r = 'U'; else if (u == 0x169 || u == 0x1B0) r = 'u';
    else if (u == 0x1A0) r = 'O'; else if (u == 0x1A1) r = 'o';
    o += r;
  }
  return o;
}
bool changed(int i, const String& v) { if (c[i] == v) return false; c[i] = v; return true; }
void text(const String& s, int x, int y, int f, uint16_t fg, uint16_t bg = TFT_BLACK) {
  tft.setTextColor(fg, bg); tft.drawString(s, x, y, f);
}
void arrow(int t) {
  tft.fillRect(0, 165, 90, 75, TFT_BLACK);
  int a;
  switch (t) {
    case 1: case 19: a = 0; break;
    case 2: case 11: a = -90; break;
    case 3: case 12: a = 90; break;
    case 4: case 13: case 15: a = -45; break;
    case 5: case 14: case 16: a = 45; break;
    case 6: a = -135; break;
    case 7: a = 135; break;
    case 8: case 20: a = 180; break;
    case 10: text("VX", 45, 205, 4, TFT_CYAN); return;
    case 17: text("DEN", 45, 205, 4, TFT_CYAN); return;
    default: return;
  }
  float r = a * DEG_TO_RAD, sx = sin(r), cy = -cos(r);
  int x = 45, y = 205, ex = x + 22 * sx, ey = y + 22 * cy;
  tft.drawWideLine(x, 229, x, y, 8, TFT_CYAN, TFT_BLACK);
  tft.drawWideLine(x, y, ex, ey, 8, TFT_CYAN, TFT_BLACK);
  tft.fillTriangle(ex + 13 * sx, ey + 13 * cy, ex - 11 * cy, ey + 11 * sx, ex + 11 * cy, ey - 11 * sx, TFT_CYAN);
}
// Vẽ icon rẽ 64x64 lấy từ Google Maps
bool icon(const char* h) {
  if (strlen(h) != 1024) return false;
  static uint8_t bmp[512];
  for (int i = 0; i < 1024; i++) {
    uint8_t v = h[i] <= '9' ? h[i] - '0' : h[i] - 'a' + 10;
    bmp[i / 2] = i & 1 ? bmp[i / 2] | v : v << 4;
  }
  tft.fillRect(0, 165, 90, 75, TFT_BLACK);
  tft.drawBitmap(13, 170, bmp, 64, 64, TFT_CYAN);
  return true;
}
void sign(int x, int v) {
  tft.fillCircle(x, 62, 48, TFT_RED); tft.fillCircle(x, 62, 38, TFT_WHITE);
  text(String(v), x, 64, v > 99 ? 4 : 6, TFT_BLACK, TFT_WHITE);
}
// Viền đỏ neon 6 px: sáng ở mép ngoài, mờ dần vào trong
void border(bool on) {
  for (int i = 0; i < 6; i++) {
    uint16_t col = !on ? TFT_BLACK : i < 2 ? tft.color565(255, 70, 110) : i < 4 ? tft.color565(255, 0, 40) : tft.color565(120, 0, 25);
    tft.drawRect(i, i, 320 - 2 * i, 240 - 2 * i, col);
  }
}
void show(JsonDocument& d) {
  int spd = d["spd"] | 0, lim = d["lim"] | 0, trn = d["trn"] | 0, dst = d["dst"] | -1;
  over = lim > 0 && spd > lim;
  int alr = d["alr"] | 0, ad = d["alrD"] | -1, av = d["alrV"] | 0, avg = d["avg"] | 0;
  if (changed(0, String(lim))) { tft.fillRect(0, 0, 105, 120, TFT_BLACK); if (lim) sign(55, lim); }
  if (changed(1, String(d.containsKey("spd")) + spd + "," + (lim && spd > lim))) {
    tft.fillRect(0, 122, 320, 40, TFT_BLACK); tft.fillRect(105, 0, 110, 162, TFT_BLACK);
    text(d.containsKey("spd") ? String(spd) : String("--"), 160, 75, spd > 99 ? 6 : 8, lim && spd > lim ? TFT_RED : TFT_WHITE);
    text("km/h", 160, 140, 4, TFT_DARKGREY);
  }
  String label = plain(d["txt"] | "");
  if (!label.length() && alr) label = "CANH BAO " + String(alr);
  if (!label.length() && avg) label = "CAM VUOT";
  int dist = alr || label.length() ? ad : -1;
  if (avg && !alr) dist = d["avgL"] | ad;
  if (changed(2, label + dist + "," + av)) {
    tft.fillRect(215, 0, 105, 162, TFT_BLACK);
    if (av) sign(265, av);
    else if (label.length()) {
      tft.fillTriangle(265, 14, 218, 104, 312, 104, TFT_YELLOW);
      text("!", 265, 72, 4, TFT_BLACK, TFT_YELLOW);
    }
    text(label.substring(0, 14), 265, 122, 2, TFT_YELLOW);
    if (dist >= 0) text(String(dist) + "m", 265, 145, 4, TFT_WHITE);
  }
  const char* ico = d["ico"] | "";
  if (changed(3, String(trn) + ico) && !icon(ico)) arrow(trn);
  String st = plain(d["st2"] | (d["st"] | ""));
  String eta = plain(d["eta"] | "");
  if (changed(4, String(dst) + st)) {
    c[5] = "?";
    tft.fillRect(90, 165, 230, 75, TFT_BLACK);
    if (dst >= 0) text(String(dst) + " m", 200, 178, 4, TFT_CYAN);
    text(st.substring(0, 15), 205, 222, 4, TFT_WHITE);
  }
  if (changed(5, eta)) {
    tft.fillRect(90, 192, 230, 16, TFT_BLACK);
    text(eta.substring(0, 36), 205, 200, 2, TFT_DARKGREY);
  }
}
void waiting() {
  tft.fillScreen(TFT_BLACK);
  text("CYD-HUD", 160, 100, 4, TFT_CYAN); text("Cho ket noi Bluetooth...", 160, 140, 2, TFT_WHITE);
  for (auto& s : c) s = "?";
  over = lit = false;
}
void setup() {
  tft.init(); tft.setRotation(1); tft.setTextDatum(MC_DATUM);
  pinMode(21, OUTPUT); digitalWrite(21, HIGH);
  waiting(); bt.begin("CYD-HUD");
}
void loop() {
  while (bt.available()) {
    char ch = bt.read();
    if (ch != '\n') { if (n < sizeof(line) - 1) line[n++] = ch; else n = 0; continue; }
    line[n] = 0; n = 0;
    StaticJsonDocument<3072> d;
    if (deserializeJson(d, (const char*)line) || strcmp(d["t"] | "", "s")) continue;
    if (!last) tft.fillScreen(TFT_BLACK);
    last = millis(); show(d);
    if (lit) border(true);
  }
  if (last && millis() - last > 5000) { last = 0; waiting(); }
  if (over && millis() - blinkAt >= 250) { blinkAt = millis(); lit = !lit; border(lit); }
  else if (!over && lit) { lit = false; border(false); }
  delay(5);
}
