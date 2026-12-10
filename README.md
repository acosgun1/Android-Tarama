# Sade Tarama

Kağıt üzerine konan bir parçanın fotoğrafını, flatbed tarayıcıda taranmış gibi düzelten ve ölçekli çıktı veren Android uygulaması.

## Kullanım

1. **Fotoğraf çek / galeriden seç.** Parça kağıdın ortasında, kağıdın 4 köşesi görünür olmalı. Telefonu tam tepeden ve yüksekten tut; 0.5x geniş açı lensi kullanma.
2. **Köşeler:** 4 turuncu halkayı kağıdın köşelerine sürükle (büyüteç çıkar). İstersen **Otomatik bul** ile köşeleri uygulama bulsun (zemin kağıttan koyu olmalı), sonra ince ayar yap. Kağıt ölçüsünü seç (A4, A5, A3, Letter, özel). *Düzelt* ile perspektif düzeltilir; kağıdın yatay/dikey olduğu otomatik anlaşılır.
3. **Obje çerçevesi (döndür + kırp):** Halkaları objenin köşelerine sürükle; beyaz kesikli çizgi uydurulan dikdörtgeni gösterir. *Hizala* resmi objenin kenarları ekrana paralel olacak şekilde döndürür ve 5 mm payla kırpar (ölçek değişmez). Bu adım isteğe bağlıdır (*Atla*).
4. **İşaretleme:**
   - **Ölçek:** kumpasla ölçtüğün iki noktaya (ör. iki delik merkezi) dokun, gerçek mm değerini gir. Bu, parçanın yüksekliğinden gelen paralaks hatasını düzeltir. Dik yönde ikinci bir ölçek girersen aradaki fark kontrol olarak gösterilir.
   - **Obje ölçüsü:** (hizalandıysa) objenin kumpasla ölçülen eni/boyu girilirse dikdörtgenin kenarları ölçek referansı olur.
   - **Delik:** deliğin kenarında 3 noktaya dokun → çap ve merkez.
   - **Mesafe:** iki deliğe dokun → merkezleri arası mesafe ekranda, özette ve DXF'te (MESAFE katmanı).
   - **Çizgi / Nokta:** ek referanslar.
   - Tüm noktalar sürüklenerek ince ayarlanabilir. *Geri al* son noktayı/öğeyi siler.
5. **Kaydet:** `İndirilenler/Tarama/` klasörüne yazılır:
   - `tarama_….png` – düzeltilmiş resim, çözünürlük (DPI) bilgisi gömülü
   - `tarama_….dxf` – mm cinsinden çizim (katmanlar: DELIK, DELIK_MERKEZ, MESAFE, CIZGI, NOKTA, REFERANS, CERCEVE)
   - `tarama_….svg` – aynı çizim, SVG
   - Ekranda delik çapları, merkez koordinatları ve merkezler arası mesafeler.

DXF'te orijin, obje hizalandıysa **objenin sol-alt köşesi** (PARCA katmanı), hizalanmadıysa resmin sol-alt köşesidir. PNG'yi CAD'de aynı köşeye ve `CERCEVE` boyutuna yerleştirirsen çizimle üst üste oturur.

## Derleme

Her `push` sonrası GitHub Actions APK'yı derler ve **Releases → son-surum** altına `SadeTarama.apk` olarak koyar. Harici kütüphane kullanılmaz; Android 10+ gerekir.
