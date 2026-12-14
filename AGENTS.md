---
description: AMOLED StandBy (Android / Jetpack Compose / Samsung S25 FE) performans, pil, OLED koruma ve mimari proje kuralları.
---

# AMOLED StandBy — Proje Mühendislik ve Optimizasyon Kuralları

Bu proje iki modüllü bir **AMOLED StandBy / Oto-AOD** Android projesidir:
- **`:app`** — Ana uygulama (`minSdk 26`, `targetSdk 36`, Jetpack Compose + Material 3; hedef cihaz: Samsung Galaxy S25 FE / 120Hz AMOLED).
- **`:classic`** — Eski cihazlar için Reuse Edition (`minSdk 19`, `targetSdk 36`, saf Kotlin `View`/`Canvas`, sıfır Compose, sıfır `INTERNET` izni).

Yapılan her özellik, refactor ve hata düzeltmesi aşağıdaki kurallara kesin olarak uymalıdır (ayrıca `:app` ve `:classic` değişiklikleri birbirinden bağımsız tutulmalıdır).

---

## 1. Sıfır Boşta Kare Çizimi (Zero Idle Frame & GPU Kuralı)
- **Sonsuz animasyon yasağı:** StandBy ve AOD ekranlarında `rememberInfiniteTransition` veya sürekli frame üreten döngüsel animasyonlar **kullanılmaz**. Saat hareketsizken GPU 0 FPS'e inebilmelidir.
- **Akıllı saat tik aralığı:**
  - `showSeconds == false` veya `isAodDimmed == true` iken saat yalnızca **dakika değişiminde** güncellenir (`60_000L - (epochMs % 60_000L)`).
  - Saniyelik güncelleme yalnızca `showSeconds == true && !isAodDimmed` iken çalışır.
- **Recomposition izolasyonu:** Saat zamanı (`now`) `HorizontalPager` veya tüm ekran kök bileşeninde tutulmaz; sadece saati/tarihi çizen en dar alt bileşende okunur.
- **Layout tetiklemeyen dönüşümler:** Burn-in kaydırması (`shiftX`, `shiftY`) ve AOD karartma opaklığı (`aodContentAlpha`) için `Modifier.offset(dp)` / `Modifier.alpha()` yerine mutlaka **`Modifier.graphicsLayer { translationX = ...; translationY = ...; alpha = ... }`** kullanılır.
- **Düşük yenileme hızı (Refresh Rate Cap):** `MainActivity` ve `StandByDreamService` pencerelerinde desteklenen en düşük yenileme hızı (`<= 60Hz`, örn. `preferredRefreshRate` / en düşük `Display.Mode`) tercih edilir; 120Hz zorlanmaz.

## 2. AMOLED Güç ve Yanma (Burn-In) Koruması
- **Saf siyah kuralı:** Ana zemin her zaman saf `#000000` (`AmoledBlack`) olmalıdır. `isAodDimmed == true` iken kart arka planları da `#000000` olur, çerçeveler minimum kontrastta kalır.
- **Parlaklık sınırları:**
  - `isAodDimmed && nightMode`: pencere parlaklığı `<= 0.05f`.
  - `isAodDimmed`: kullanıcı AOD parlaklığı (`0.015f..0.35f`).
  - Normal `nightMode`: `<= 0.14f`.
  - `MainActivity` ve `StandByDreamService` aynı parlaklık alt sınırını (`0.015f`) kullanır.
- **Burn-in piksel kaydırma:** Varsayılan olarak açık kalır; 60 saniyede bir küçük yarıçapta (`<= 8dp` X, `<= 5dp` Y) GPU katmanında kaydırılır.

## 3. Sensör, WakeLock ve Arka Plan Pil Disiplini
- **Sürekli arka plan sensörü yasağı:** `StandByAutoTriggerService` boşta iken hiçbir sensör dinlemez; yalnızca `ACTION_SCREEN_OFF` sonrası kısa süreli sensör penceresi açar.
- **Zorunlu erken çıkış (Early-Exit):** `ACTION_SCREEN_OFF` sonrası cihaz sabit biçimde `PORTRAIT`, `FACE_DOWN`, `FLAT_UP` veya `isProximityNear == true` (cep/masa/dik) olarak algılandığında tam timeout (`6.5s`) beklenmeden en geç ~1.2–1.5 saniyede sensör ve `PARTIAL_WAKE_LOCK` kapatılır.
- **Koşullu ön plan sensörü:** `MainActivity` içindeki duruş/yakınlık sensörü **yalnızca** `isAodSession && settings.autoCloseOnPortrait && !isSettingsOpen` iken kayıtlı kalır. Ayar kapatıldığında veya Ayarlar paneli açıldığında sensör anında `unregisterListener` ile serbest bırakılır.
- **Sensör örnekleme & donanım batching:** Ön plan duruş takibinde yüksek frekanslı örnekleme yapılmaz; kaba periyot (`>= 400–500 ms`) ve donanım FIFO batching (`maxReportLatencyUs`) kullanılır.
- **Zaman aşımı garantili WakeLock:** Hiçbir `WakeLock` süresiz `acquire()` ile alınmaz; her `acquire(timeoutMs)` sonlu süre taşır ve `stop*` / `onDestroy` içinde güvenli şekilde `release()` edilir.

## 4. Ana Thread, Medya ve Bellek Verimliliği
- **Main Thread bloklama yasağı:** `Bitmap.createScaledBitmap` veya benzeri görüntü işlemleri Main Thread'de yapılmaz (`Dispatchers.Default` üzerinde yürütülür).
- **Albüm kapağı ve paket adı önbelleği:**
  - `MediaPlaybackMonitor`, `PackageManager.getApplicationInfo` sonuçlarını `packageName` bazında önbellekler.
  - `onPlaybackStateChanged` (oynat/duraklat/seek) olaylarında parça ve kapak değişmemişse albüm kapağı yeniden ölçeklenmez ve yeni `Bitmap` kopyası üretilmez.
  - Albüm kapakları en fazla `512px` boyutuna indirgenir.
- **Compose Stability:** UI state sınıfları (`StandBySettings`, `StandByPalette`, `BatteryState`, `MediaPlaybackUiState`) `@Immutable` olarak tasarlanır; ham `Bitmap` yerine önbellekli `ImageBitmap` (veya kararlı wrapper) taşınır.
- **Disk I/O tasarrufu:** `StandByPreferences.update()` içinde eski ve yeni `StandBySettings` eşitse `SharedPreferences` yazımı yapılmaz.
- **AOD medya ilerleme çubuğu:** `MediaProgressBar` yalnızca aktif oynatma sırasında çalışır; `isAodDimmed` modunda güncelleme sıklığı düşürülür (örn. 5 sn'de bir) veya sadece görünür sayfada aktif edilir.

## 5. Derleme, APK Boyutu ve İzin Minimalizmi
- **Küçük release APK hedefi:** `release` derlemesinde `isMinifyEnabled = true`, `isShrinkResources = true` korunur; kullanılmayan `buildFeatures` (`aidl`, `buildConfig`, `shaders`) kapalı kalır.
- **Bağımlılık disiplini:** Ağır üçüncü parti kütüphaneler (Coil/Glide, Gson/Moshi vb.) gerçek ihtiyaç kanıtlanmadan eklenmez. Hedef release APK boyutu `:app` için **`< 2.0 MB`** (mevcut referans: `~1.5 MB`), `:classic` için **`< 1.0 MB`** (mevcut referans: `~364 KB`).
- **İzin disiplini:** `AndroidManifest.xml` içine yalnızca aktif bir kullanıcı özelliğinin gerektirdiği izinler eklenir; arka planda gereksiz servis/receiver bırakılmaz.

## 6. Zorunlu Doğrulama ve Test Kapısı
Her kod değişikliğinde iş bitti sayılmadan önce aşağıdakiler çalıştırılır:
1. Saf mantık kuralları için [StandByLogicTest.kt](app/src/test/kotlin/com/standby/amoled/StandByLogicTest.kt) (`:app`) ve [ClassicLogicTest.kt](classic/src/test/kotlin/com/standby/amoled/classic/ClassicLogicTest.kt) (`:classic`) birim testleri güncel tutulur.
2. `./gradlew testDebugUnitTest :classic:lintVitalRelease` — tüm birim testleri ve API 19 lint kontrolleri hatasız geçmelidir.
3. `./gradlew assembleRelease` — R8 + resource shrinking ile temiz derlenmeli ve `:app` / `:classic` APK boyutları kontrol edilmelidir.
4. Sensör, WakeLock veya animasyon değişikliği yapıldığında emülatörde/cihazda boşta GPU çizimi ve aktif sensör/wakelock sızıntısı olmadığı doğrulanır.
