# Üçüncü sprint ortak demosu ve hata listesi (ML-20)

Tarih: 29.11.2026. Bu belge, dört üyenin modüllerinin main üzerinde birlikte çalıştığını gösteren uçtan uca denemenin sonucunu, bulunan hataların sahibini ve çözüm sırasını, son hafta için dondurulan kapsamı kaydeder.

## Ortam

| Parça | Değer |
| --- | --- |
| Kod | main, `a374537` (#55 birleştikten sonra) |
| Backend | main'den derlenen jar, yerel port 8081 |
| Veritabanı | Geçici Docker PostgreSQL 17; açılışta Flyway V1–V6 uygulandı. Ortak Supabase'e test verisi yazılmadı. |
| Fotoğraf klasörü | Deneme için ayrı, geçici bir klasör |
| Mobil | main'den derlenen debug APK, Pixel 6 API 34 emülatörü (`memorylane.apiBaseUrl=http://10.0.2.2:8081/`) |

Her adımın sonucu ekranda görüldü ve gerektiğinde veritabanından ayrıca kontrol edildi.

## Senaryo: kayıt, giriş, oluştur, düzenle, ara, harita, sil, çıkış

| Adım | Ekranda görülen | Ayrıca doğrulanan |
| --- | --- | --- |
| Kayıt | Hesap oluştu, başarı mesajıyla giriş ekranına dönüldü. | `users` tablosunda yeni satır. |
| Giriş | Boş zaman çizelgesi ve "Anı Ekle" düğmesi. | |
| Oluştur | Başlık, Bugün, açıklama, Gezi, Huzurlu, haritadan konum (ML-15) ve galeriden 2 fotoğrafla kaydedildi; kart kapak fotoğrafı ve "2 fotoğraf" ile listede. İkinci anı konumsuz, fotoğrafsız ve Aile kategorisinde eklendi. | Kategori, duygu, koordinatlar ve 2 fotoğraf kaydı doğru; dosyalar diskte. |
| Detay | Fotoğraf galerisi, kategori ve duygu rozetleri, not, konum. | |
| Düzenle | Başlık değiştirildi, detay yeni başlıkla açıldı. | `version` 4: oluşturma 1, iki fotoğraf yüklemesi +2, düzenleme +1 (V5). |
| Ara | "kapadokya" başlıkta, "vadinin" açıklamada buldu; "zzz" için "Arama veya filtreye uygun anı bulunamadı". Aile ve Gezi filtreleri doğru anıyı gösterdi. | |
| Harita | Yalnız konumlu anı pin olarak görüldü ("Haritada kayıtlı 1 anın var"); pine dokununca önizleme kartı açıldı, kart detaya götürdü. | |
| Sil | Silme paneli tam açık başladı; "Vazgeç" hiçbir şeyi silmedi; "Anıyı Sil" sonrası haritaya dönüldü, harita boş durum mesajını gösterdi. | Anı ve 2 fotoğraf kaydı silindi, anahtar `retired_request_keys` tablosuna yazıldı (V6), dosyalar commit sonrası diskten kalktı, temizlik kuyruğunda iş kalmadı. |
| Çıkış | Profil, "Çıkış yap", giriş ekranı; geri tuşu uygulamanın içine dönmedi. | Oturumun `revoked_at` değeri dolu. |

Önceki incelemede bulunan iki hata da main'de düzelmiş olarak görüldü: harita önizleme kartı açılınca "Anı Ekle" düğmesi kartın üstüne çıkıyor ve seçili pin görünür kalıyor (#43), silme paneli tam açık başlıyor ve "Vazgeç" ilk anda görünüyor (#44).

## Hata durumları

| Durum | Ekranda görülen | Sonuç |
| --- | --- | --- |
| Backend kapalı | Harita ve arama: "Anılar yüklenemedi", "Bağlantı kurulamadı…" ve "Tekrar dene". Yeni anı kaydetmede hata formun içinde, yazılanlar korunuyor. | Backend açılınca aynı form tekrar kaydedildi; tek anı oluştu, çift kayıt yok. |
| Veritabanı kapalı, backend açık | Harita: "Sunucu çalışıyor ancak veritabanına şu an ulaşılamıyor." Profil: "Sunucu hazır değil". | Veritabanı açılınca backend kendiliğinden toparlandı. |
| Fotoğraf dosyası diskte yok | Liste kartında kırık görsel simgesi; detayda "Fotoğraf 1 / 1 açılamadı. Tekrar denemek için dokun." Uygulama çökmedi. | Backend uyarı logu yazdı. Dosya geri konunca dokunmak fotoğrafı yeniden yükledi. |

## Hata listesi

Kritik hata bulunmadı: senaryonun hiçbir adımı engellenmedi, veri kaybı ve çökme görülmedi. Bir orta önemde hata demodan sonra tarih kontrolü incelenirken bulundu ve düzeltmesi gönderildi; diğer kusurlar görseldir. Sıra, önce orta önemdeki hata, sonra görsel kusurlar ve ML-21 ile sonraki kartlar olacak şekilde önerilmiştir.

| Sıra | Kusur | Önem | Sahip |
| --- | --- | --- | --- |
| 1 | Türkiye'de 00:00–03:00 arasında bugünün tarihiyle anı oluşturma ve düzenleme "Anı tarihi gelecekte olamaz." ile reddediliyor: backend bugünü sözleşmedeki `Europe/Istanbul` yerine UTC'ye göre hesaplıyor. 29.11.2026 00:23'te main'de canlı olarak görüldü. Düzeltme: `fix/ani-tarihi-istanbul-gunu`. | Orta | K1 Yağmur (anı oluşturma) |
| 2 | Silme panelindeki 64dp kapak fotoğrafı yaprak biçiminde kırpılıyor: liste kartları için yazılmış 40dp köşe yarıçapı, yarısı 32dp olan görünüme uygulanıyor. Haritadaki 72dp önizleme kapağında da aynı durum vardı. Düzeltme: #78 (küçük görseller için 16dp köşeli ayrı şekil). | Düşük | K4 Esma (ML-13 mobil) |
| 3 | Listenin sonundaki "Geçmişin güzellikleri burada korunuyor" yazısı "Anı Ekle" düğmesi ve alt menünün altında kalıyor; listenin altında boşluk yok. | Düşük | K3 Dilan (liste ekranı) |
| 4 | Haritada MapLibre bilgi simgesi logonun üstüne biniyor; yakınlaştırma düğmelerinin ve önizleme kartındaki ok düğmesinin gölgesi köşeli kesiliyor. Düzeltme: #79 (bilgi simgesi logodan önce) ve #80 (düğme gölgelerine yer açıldı). | Düşük | K4 Esma (ML-16) |
| 5 | Veritabanı kapalıyken profil yalnız "Sunucu hazır değil" diyor; liste ve harita aynı durumu daha açık anlatıyor. Düzeltme: #67 (veritabanı kapalıyken "Veritabanına ulaşılamıyor", sunucu kapalıyken "Sunucuya ulaşılamıyor"). | Düşük | K2 Ayşe (profil ekranı) |
| 6 | Aynı tarihteki anılar `id DESC` ile sıralandığı ve kimlikler rastgele UUID olduğu için oluşturulma sırasıyla değil karışık görünüyor. Davranış sözleşmeye uygundur; değişiklik sözleşme kararı gerektirir. | Düşük | K1 Yağmur (sözleşme) |

## Dondurulan kapsam

29.11.2026 itibarıyla kapsam README'deki [Kapsam](../README.md#kapsam) bölümünde dondurulmuştur: kayıt, giriş, çıkış; anı oluşturma, listeleme, detay, düzenleme, silme; fotoğraf yükleme ve görüntüleme; Türkçe arama ve kategori filtresi; harita. Bu özelliklerin hepsi main'dedir ve yukarıdaki senaryoda birlikte çalışmıştır.

Son haftada yeni özellik eklenmez. Yalnız şunlar yapılır: yukarıdaki hata listesi, dördüncü sprint kartları (ML-21 entegrasyon testleri, ML-22 statik analiz ve medya hataları, ML-25, ML-32) ve belge düzeltmeleri.

README'de kapsam dışı sayılanlar (şifre sıfırlama, profil düzenleme, e-posta doğrulama, sosyal giriş, sesli anı, EXIF, yakındakiler, senkronizasyon, dışa aktarma, Tarihte Bugün, gelişmiş filtreler) bu teslimde yapılmaz. Denemede fark edilen ama kapsamda olmayan iki konu da bu kapsama alınmaz: listenin aşağı çekilerek yenilenmesi ve fotoğraf silme ucu (README "Bilinen eksikler").
