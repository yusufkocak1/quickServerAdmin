# QuickServerAdmin

VDS / VPS sunucularını telefondan yönetmek için Android uygulaması.

## Özellikler

- **Biyometrik kilit**: Açılışta parmak izi / yüz tanıma (yoksa cihaz PIN'i). Uygulama 30 saniyeden uzun arka planda kalırsa tekrar kilitlenir.
- **Sunucu tanımlama**: Ad, adres, port, kullanıcı; parola veya özel anahtar (OpenSSH / PEM, ed25519 / RSA / ECDSA, parolalı anahtar desteği).
- **Güvenli saklama**: Sunucu bilgileri Android Keystore'daki AES-256-GCM anahtarıyla şifrelenir, yedeklemeye dahil edilmez.
- **Sunucu anahtarı doğrulama**: İlk bağlantıda sunucunun SHA256 parmak izi kaydedilir, sonradan değişirse bağlantı reddedilir.
- **Sunucu paneli**: Sunucu açılınca otomatik bağlanmaz; panelde erişilebilirlik (ping süresi), istenirse CPU yükü, bellek, disk, açık kalma süresi ve çalışan Docker konteyner sayısı, uygulama kısayolları. SSH sadece Terminal/Dosyalar açılınca, durum istenince veya tünelli bir kısayol açılınca bağlanır.
- **SSH Terminal**: xterm-256color uyumlu terminal emülatörü (renkler, alternatif ekran, `htop`, `nano`, `vim` vb.), ESC/TAB/CTRL/ALT/ok tuşları çubuğu, yapıştırma, yazı boyutu ayarı, kaydırma geçmişi.
- **SFTP**: Klasörlerde gezinme, dosya indirme/yükleme (ilerleme ve iptal), klasör oluşturma, yeniden adlandırma, silme.
- **Anahtar oluşturma**: Uygulama içinde ed25519 anahtar üretir, sunucuya eklenecek komutu kopyala/paylaş ile verir.
- **Uygulama kısayolları**: Portainer, Jenkins, Grafana, Uptime Kuma, Nginx Proxy Manager veya herhangi bir web paneli için kısayol. Uygulama içi tarayıcıda açılır, kaydedilen bilgilerle otomatik giriş yapar. Dışarıya kapalı paneller SSH tüneli üzerinden açılabilir.
- **Portainer (yerel)**: Portainer kısayolları API ile uygulama içinde açılır: ortamlar, stack'e göre gruplanmış konteynerler, başlat/durdur/yeniden başlat, canlı loglar, konteyner içinde terminal (exec), stack başlat/durdur (Portainer dışında docker compose ile kurulanlar dahil). Kullanıcı adı + parola veya API anahtarı (ptr_…) ile.
- **Grafana / Uptime Kuma / Nginx Proxy Manager (yerel)**: Grafana sağlık durumu, uyarılar ve panolar; Uptime Kuma monitörleri, yanıt süreleri ve SSL süreleri; NPM proxy hostları, SSL durumu ve aç/kapa.
- **Sistem monitörü**: Paneldeki kaynak kartına dokununca açılır; CPU ve bellek kullanımını konteyner, servis veya tek tek işlem bazında canlı gösterir, sıralama ve arama içerir.
- **Servisler (systemd)**: Servis listesi, durum, başlat/durdur/yeniden başlat, açılışta etkinleştirme ve journal logları (gerekirse sudo).
- **İzleme ve bildirimler**: 15 dakikada bir erişim, disk, konteyner ve Jenkins kontrolü; durum değişince bildirim; ana ekran widget'ı.
- **Hazır komutlar, çoklu terminal sekmesi, dosya düzenleyici, port yönlendirme, şifreli yedekleme** ve üç tema (Canlı, Material You, Kurumsal).
- **Jenkins (yerel)**: Jenkins kısayolları REST API ile uygulama içinde açılır: iş listesi (klasör desteği), build geçmişi, parametreli build başlatma, canlı konsol çıktısı, build durdurma. İstenirse web arayüzüne geçilebilir.

## Derleme

```bash
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Her push'ta GitHub Actions debug APK'yı derleyip `app-debug` artifact'ı olarak yükler.

## Testler

```bash
./gradlew testDebugUnitTest
```

SSH entegrasyon testleri sadece şu ortam değişkenleri verildiğinde çalışır (aksi halde atlanır):
`QSA_TEST_SSH_PORT`, `QSA_TEST_SSH_FINGERPRINT`, `QSA_TEST_SSH_KEYS` (127.0.0.1 üzerinde `qsatest` kullanıcısı ile).
Portainer testleri için `QSA_TEST_PORTAINER_URL` ve `QSA_TEST_PORTAINER_KEY` (`admin` / `PortainerPass123`; `local` ortamı, `webapp` stack'i ve `lonely-tty` konteyneri beklenir).
Jenkins testleri için `QSA_TEST_JENKINS_URL` ve `QSA_TEST_JENKINS_TOKEN` (`admin` kullanıcısı; `hello-world`, `slow job`, `broken` işleri beklenir).

