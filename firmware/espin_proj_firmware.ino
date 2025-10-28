#include <Adafruit_NeoPixel.h>
#if defined(ARDUINO_ARCH_ESP32)
  #include <esp_system.h> // esp_random()
#endif

// --------- ХАРД ---------- //
#define LED_PIN        18           // DATA WS2812B (RMT-дружественный пин)
#define BUTTON_PIN     33           // Кнопка на GND, используем INPUT_PULLUP
#define NUM_LEDS       28           // Поставь своё кол-во "бутылок"
#define COLOR_ORDER    NEO_GRB
#define LED_TYPE_FLAG  NEO_KHZ800

Adafruit_NeoPixel strip(NUM_LEDS, LED_PIN, COLOR_ORDER + LED_TYPE_FLAG);

// --------- НАСТРОЙКИ ---------- //
uint8_t  BRIGHT_IDLE      = 100;    // Базовая яркость
uint8_t  BRIGHT_SPECIAL   = 255;    // Яркость в спецрежиме

// Rainbow
uint8_t  rainbowHueShift  = 2;      // шаг сдвига между диодами
uint16_t rainbowInterval  = 50;     // мс между кадрами радуги

// Spinning
uint8_t  fadeAmt          = 80;     // 0..255: скорость затухания хвоста
uint16_t spinStepInterval = 25;     // мс между шагами бегущего пикселя
uint32_t spinMinMs        = 5000;   // 5 сек
uint32_t spinMaxMs        = 10000;  // 10 сек

// Breathing
uint32_t breatheTotalMs   = 7000;   // ~7 сек
uint16_t breatheInterval  = 20;     // дискрет кадров
uint8_t  breatheMin       = 60;     // нижняя граница яркости
uint8_t  breatheMax       = 255;    // верхняя граница яркости

// Кнопка
const uint16_t DEBOUNCE_MS   = 20;
const uint16_t LONGPRESS_MS  = 700;

// --------- ВНУТРЕННЕЕ СОСТОЯНИЕ ---------- //
enum class Mode : uint8_t { RAINBOW, SPINNING, BREATHING };
Mode mode = Mode::RAINBOW;

uint8_t  hueCounter = 0;
uint32_t lastRainbowMs = 0;

uint32_t spinStartMs = 0;
uint32_t spinRunMs   = 0;
uint32_t lastSpinStepMs = 0;
uint8_t  spinPos = 0;

uint32_t breatheStartMs = 0;
uint32_t lastBreatheMs  = 0;
int      breatheCenter  = 0;

// Кнопка — компактный детектор короткого/длинного
struct ButtonState {
  bool stableLevel = HIGH;     // INPUT_PULLUP: HIGH=отпущено
  bool prevStable  = HIGH;
  uint32_t lastChangeMs = 0;
  uint32_t pressedAtMs  = 0;
  bool shortPressed = false;
  bool longPressed  = false;
} btn;

// --------- УТИЛИТЫ ---------- //
static inline uint8_t scale8(uint8_t v, uint8_t scale){ return (uint16_t(v)*uint16_t(scale))/255; }

void fadeStripBy(uint8_t amt){
  uint8_t scale = 255 - amt;
  for(int i=0;i<strip.numPixels();i++){
    uint32_t c = strip.getPixelColor(i); // 0x00RRGGBB
    uint8_t r = (c >> 16) & 0xFF;
    uint8_t g = (c >>  8) & 0xFF;
    uint8_t b =  c        & 0xFF;
    r = scale8(r, scale);
    g = scale8(g, scale);
    b = scale8(b, scale);
    strip.setPixelColor(i, strip.Color(r,g,b));
  }
}

static inline uint16_t hue8to16(uint8_t h){ return uint16_t(h) * 257; } // 0..255 -> 0..65535

// Синус-«дыхание» [breatheMin..breatheMax]
uint8_t breatheValue(uint32_t elapsedMs, uint32_t totalMs, uint8_t vMin, uint8_t vMax){
  float phase = (float)elapsedMs / (float)totalMs;        // 0..1
  float s = 0.5f * (sinf(phase * 2.0f * 3.1415926f) + 1); // 0..1
  uint8_t val = (uint8_t)(vMin + s * (vMax - vMin));
  return val;
}

// Мини-хук для телеметрии/логов (пока Serial, потом MQTT/HTTP)
void logEvent(const char* name, int value){
  // Пример: Serial.printf("{\"event\":\"%s\",\"val\":%d,\"t\":%lu}\n", name, value, millis());
}

// КНОПКА: вызвать каждый loop()
void updateButton(){
  uint32_t now = millis();
  int raw = digitalRead(BUTTON_PIN);

  if(raw != btn.stableLevel && (now - btn.lastChangeMs) > DEBOUNCE_MS){
    btn.prevStable    = btn.stableLevel;
    btn.stableLevel   = raw;
    btn.lastChangeMs  = now;

    if(btn.prevStable == HIGH && btn.stableLevel == LOW){
      // нажатие
      btn.pressedAtMs = now;
    } else if(btn.prevStable == LOW && btn.stableLevel == HIGH){
      // отпускание
      uint32_t dur = now - btn.pressedAtMs;
      if(dur >= LONGPRESS_MS) btn.longPressed = true;
      else                    btn.shortPressed = true;
    }
  }
}

// --------- РЕЖИМЫ (FSM) ---------- //
void enterRainbow(){
  strip.setBrightness(BRIGHT_IDLE);
  mode = Mode::RAINBOW;
  lastRainbowMs = 0; // принудительно обновить кадр
}

void updateRainbow(uint32_t nowMs){
  if(nowMs - lastRainbowMs >= rainbowInterval){
    lastRainbowMs = nowMs;
    for(int i=0;i<NUM_LEDS;i++){
      uint8_t hue8 = uint8_t(hueCounter + i * rainbowHueShift);
      uint32_t rgb = strip.ColorHSV(hue8to16(hue8), 255, 255);
      strip.setPixelColor(i, rgb);
    }
    hueCounter++;
    strip.show();
  }
}

// ---
void enterSpinning(uint32_t nowMs){
  mode = Mode::SPINNING;
  strip.setBrightness(BRIGHT_SPECIAL);
  strip.clear();
  strip.show();

  // старт из случайной позиции, длительность спина тоже случайная
  spinPos       = (uint8_t)(esp_random() % NUM_LEDS);
  spinRunMs     = spinMinMs + (esp_random() % (spinMaxMs - spinMinMs + 1));
  spinStartMs   = nowMs;
  lastSpinStepMs= 0;

  logEvent("spin_started", spinPos);
}

void updateSpinning(uint32_t nowMs){
  if(nowMs - lastSpinStepMs >= spinStepInterval){
    lastSpinStepMs = nowMs;

    fadeStripBy(fadeAmt);
    strip.setPixelColor(spinPos, strip.Color(255,255,255));
    strip.show();

    spinPos = (spinPos + 1) % NUM_LEDS;
  }

  if(nowMs - spinStartMs >= spinRunMs){
    // Переход в «дыхание»
    breatheCenter = spinPos;
    logEvent("bottle_selected", breatheCenter);
    enterBreathing(nowMs);
  }
}

// ---
void enterBreathing(uint32_t nowMs){
  mode = Mode::BREATHING;
  breatheStartMs = nowMs;
  lastBreatheMs  = 0;
  strip.clear();
  strip.show();
}

void updateBreathing(uint32_t nowMs){
  uint32_t elapsed = nowMs - breatheStartMs;
  if(elapsed >= breatheTotalMs){
    // Конец спецрежима
    strip.setBrightness(BRIGHT_IDLE);
    strip.clear();
    strip.show();
    logEvent("spin_done", breatheCenter);
    enterRainbow();
    return;
  }

  if(nowMs - lastBreatheMs >= breatheInterval){
    lastBreatheMs = nowMs;

    uint8_t v = breatheValue(elapsed, breatheTotalMs, breatheMin, breatheMax);
    strip.clear();
    strip.setPixelColor(breatheCenter, strip.Color(v, v, v));

    // Ореол (мягкий)
    // int L = (breatheCenter - 1 + NUM_LEDS) % NUM_LEDS;
    // int R = (breatheCenter + 1) % NUM_LEDS;
    // uint8_t v2 = scale8(v, 160); // чуть слабее
    // strip.setPixelColor(L, strip.Color(v2, v2, v2));
    // strip.setPixelColor(R, strip.Color(v2, v2, v2));

    strip.show();
  }
}

// --------- SETUP / LOOP ---------- //
void setup(){
  Serial.begin(115200);
  strip.begin();
  strip.setBrightness(BRIGHT_IDLE);
  strip.clear();
  strip.show();

  pinMode(BUTTON_PIN, INPUT_PULLUP);

  #if defined(ARDUINO_ARCH_ESP32)
    randomSeed((uint32_t)esp_random());
  #else
    randomSeed(analogRead(A0));
  #endif

  enterRainbow();
}

void loop(){
  uint32_t now = millis();

  // Кнопка
  updateButton();

  // Обработка событий кнопки
  if(btn.shortPressed){
    btn.shortPressed = false;
    // Короткое нажатие — запуск спецрежима из любого состояния
    enterSpinning(now);
  }
  if(btn.longPressed){
    btn.longPressed = false;
    // Длинное — пример: переключение яркости (админ-джест)
    // BRIGHT_IDLE = (BRIGHT_IDLE == 100) ? 40 : 100;
    // enterRainbow();
  }

  // Обновление анимации по текущему режиму
  switch(mode){
    case Mode::RAINBOW:   updateRainbow(now);   break;
    case Mode::SPINNING:  updateSpinning(now);  break;
    case Mode::BREATHING: updateBreathing(now); break;
  }
}
