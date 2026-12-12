# Dynamic Island (Android)

Kamera deliğinin etrafında genişleyen ada. Kotlin + Jetpack Compose.

## Özellikler

| Özellik | Nasıl çalışır |
|---|---|
| Müzik | `MediaSessionManager` ile çalan medyayı okur. Kapak, başlık, ilerleme çubuğu, önceki / oynat-duraklat / sonraki. |
| Arama | `CATEGORY_CALL` bildirimlerinden. Gelen aramada otomatik açılır (Cevapla / Reddet), açık aramada süre sayacı ve Kapat. |
| Bildirim önizleme | Yeni bildirimde uygulama ikonu, başlık ve metinle birkaç saniye açılır. Dokununca bildirimi açar, yukarı kaydırınca kapanır. |
| Zamanlayıcı | Geri sayım kronometreli bildirimlerden (saat uygulaması). Dokununca büyür. |
| Şarj animasyonu | Şarj takılınca pil yüzdesiyle kısa süre görünür. |

Öncelik sırası: arama > bildirim > şarj > zamanlayıcı > müzik.

## Kurulum

1. Klasörü Android Studio'da aç (Ladybug veya üstü). Gradle wrapper'ı Android Studio kendisi oluşturur, sync et.
2. Telefonda çalıştır (minSdk 30, yani Android 11+).
3. Uygulamada sırayla izinleri ver:
   - **Diğer uygulamaların üzerinde göster**
   - **Bildirim erişimi**
   - **Erişilebilirlik** (isteğe bağlı, yalnızca video uygulamalarında gizlemek için)
4. **Adayı başlat**'a bas.

Android 13+ üzerinde APK'yı dışarıdan kurduysan bildirim erişimi / erişilebilirlik gri olabilir. Uygulama bilgisi → sağ üst ⋮ → **Kısıtlanmış ayarlara izin ver**.

## Bilinen sınırlar

- Cevapla / Reddet düğmeleri, arama bildirimindeki aksiyonların sırasına göre seçilir (`[Reddet, Cevapla]`). Bazı arama uygulamaları farklı sıralayabilir. `IslandNotificationListener.publishCall` içinden ayarlanır.
- Zamanlayıcı yalnızca geri sayım kronometreli bildirim gönderen uygulamalarda yakalanır. Saat uygulaman farklıysa `isCountdown` kuralını değiştir.
- Adayı gizlemek için: yatay modda otomatik gizlenir. Video uygulamaları için `IslandBus.hideInPackages` listesine paket adı ekle (erişilebilirlik izni gerekir).
- Cihaz yeniden başlayınca ada kendiliğinden açılmaz, uygulamadan tekrar başlat.
- Deliğin konumu `Display.cutout` ile ölçülür. Delik yoksa ekranın üstünde 126 dp genişliğinde sabit bir ada kullanılır.
- Bazı üreticilerde (Xiaomi, Samsung, Oppo) pil optimizasyonu servisi kapatabilir. Uygulamayı "kısıtlama yok" yap.
- `QUERY_ALL_PACKAGES` izni bildirimdeki uygulamanın adını ve ikonunu okumak için kullanılıyor. Play Store'a yüklemeyi düşünürsen bunu kaldırıp başka bir yol seç.
