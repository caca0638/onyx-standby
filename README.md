# AMOLED StandBy

Samsung Galaxy S25 FE (120 Hz AMOLED) için yazılmış, saatlerce açık kalabilen **StandBy / Oto-AOD** ekranı. Jetpack Compose ile yazıldı; saf siyah zemin, düşük parlaklık modu ve sıfır boşta kare çizimi hedeflenir.

> Kişisel kullanım için geliştirilmiş bir projedir. `minSdk 26`, `targetSdk 36`.

## Özellikler

**4 sayfa (yatay kaydırma):**

| Sayfa | İçerik |
| --- | --- |
| Saat + Müzik | Saat/tarih, pil, alarm, mini medya kartı |
| Dev Saat | Ekranı dolduran büyük saat |
| Müzik Sahnesi | Albüm kapağı odaklı tam ekran medya görünümü |
| Odak | Pomodoro sayacı (kapatılabilir) |

**Saat yüzleri (8):** StandBy Dev, İsviçre Analog, Mekanik Flip, Galeri İnce, Dot-Matrix, Neon Kontur, Yörünge, Retro VFD
**Vurgu renkleri (12):** İpek Beyaz, Sıcak Kum, Şampanya, Yumuşak Amber, Terrakota, Yumuşak Mercan, Gül Tozu, Sisli Lavanta, Gökyüzü, Buz Sis, Deniz Köpüğü, Adaçayı — ayrıca ince ayar ton seçici

**Sistem entegrasyonları:**

- Ekran koruyucu (`DreamService`) olarak çalışma
- Hızlı ayarlar kutucuğu (*Oto-AOD*)
- Ekran kapandıktan sonra duruş sensörüyle otomatik açılma (masaüstü modu)
- Medya bilgisi ve albüm kapağı (`NotificationListenerService`)
- Bildirim rozetleri ve hızlı bildirim paneli (rozet listesi, uygulamaya git / sessize alma)
- Pil/şarj durumu ve sonraki alarm

**Ayarlar:** gece modu, 24 saat formatı, saniye gösterimi, burn-in koruması, StandBy ve AOD parlaklığı, varsayılan sayfa, yalnızca şarjda oto-AOD, düşük pil koruması, dik konumda otomatik kapanma, jestler.

## Pil ve AMOLED tasarımı

- Zemin her zaman saf `#000000`; AOD modunda kart zeminleri de siyaha döner.
- Sonsuz animasyon yok: saat saniye göstermiyorsa yalnızca dakika değişiminde güncellenir, hareketsizken GPU 0 FPS'e inebilir.
- Burn-in kaydırması ve karartma `graphicsLayer` ile yapılır (layout tetiklenmez), 60 saniyede bir ≤ 8 dp kaydırma.
- Parlaklık sınırları: AOD `0.015f–0.35f`, gece modu AOD `<= 0.05f`, normal gece modu `<= 0.14f` (pencere alt sınırı `0.015f`).
- Arka plan sensörü sürekli dinlenmez; yalnızca `ACTION_SCREEN_OFF` sonrası kısa bir pencere açılır ve erken çıkışla ~1.2–1.5 sn'de kapanır. Tüm `WakeLock`'lar zaman aşımlıdır.
- Release derlemesi R8 + resource shrinking ile küçültülür (hedef < 2 MB).

## Derleme

Gereksinimler: JDK 17, Android SDK 36.

```powershell
# hata ayıklama derlemesi
.\gradlew assembleDebug

# testler + küçültülmüş release APK
.\gradlew testDebugUnitTest
.\gradlew assembleRelease
```

Release imzası, yan yükleme kolaylığı için debug keystore ile yapılır. Çıktı: `app/build/outputs/apk/release/`.

## Proje yapısı

```
app/src/main/kotlin/com/standby/amoled/
├── MainActivity.kt              # StandBy ön plan ekranı
├── data/StandByPreferences.kt   # Ayar modeli + SharedPreferences
├── dream/StandByDreamService.kt # Ekran koruyucu servisi
├── media/                       # Medya izleme, albüm kapağı, bildirimler
├── system/                      # Sensör tetikleme, pil, alarm, pomodoro, tile
└── ui/standby/                  # Compose ekranlar, saat yüzleri, ayarlar paneli
app/src/test/kotlin/.../StandByLogicTest.kt   # Saf mantık birim testleri
```

## İzinler

`SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE(_SPECIAL_USE)`, `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `POST_NOTIFICATIONS` — hepsi yukarıdaki özellikler için gereklidir. Bildirim erişimi ve ekran koruyucu seçimi kullanıcı tarafından sistem ayarlarından verilir.
