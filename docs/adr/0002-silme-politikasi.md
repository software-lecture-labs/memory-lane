# ADR-0002: Silme politikası

- Durum: Kabul edildi
- Tarih: 2026-10-24, güncelleme 2026-11-28 (emekli anahtarlar, V6)
- İlgili kartlar: ML-04 (inceleme notu), ML-13 (anı silme)

## Bağlam

Şemadaki yabancı anahtarlar silme davranışı tanımlamıyordu (PostgreSQL varsayılanı `NO ACTION`). Anı silme ilk sürümün parçasıdır; proje dokümanı bunu ders için transaction örneği olarak tarif eder: sahiplik doğrulanır, anıya bağlı Photo kayıtları, Memory kaydı ve dosya temizleme işleri aynı veritabanı transaction'ında işlenir, fiziksel dosyalar commit sonrasında silinir. Hesap silme ilk sürüm ekranlarında yoktur, ancak KVKK kapsamında bir silme talebinin nasıl karşılanacağı entity'ler yazılmadan önce belirlenmelidir.

Değerlendirilen seçenekler:

1. **Veritabanında cascade (`ON DELETE CASCADE`):** Kod kısalır, ancak fotoğraf satırları sessizce silinir ve dosya temizleme işleri oluşturulmadan diskte sahipsiz dosyalar kalabilir. Silme adımları servis kodunda görünmez, transaction örneği de anlatılamaz hale gelir.
2. **Yumuşak silme (`deleted_at`):** Geri alma kolaylaşır, ancak kişisel veri ve fotoğraflar saklanmaya devam eder. KVKK silme talebi için ayrıca kalıcı silme gerekir. Ayrıca her sorguya filtre eklemeyi gerektirir; unutulan bir filtre başka bir silinmiş kaydı gösterebilir.
3. **Uygulama içinde açık kalıcı silme + veritabanında `RESTRICT`:** Servis bağımlı kayıtları sırayla ve aynı transaction'da siler; veritabanı, bağımlısı kalan bir satırın silinmesini reddeder.

## Karar

Seçenek 3 uygulanır.

- **Yabancı anahtar kuralı:** Şemadaki her yabancı anahtar açıkça `ON DELETE RESTRICT` tanımlanır; mevcut anahtarlar V3 ile böyle yapılmıştır. Yeni migration'larda eklenen yabancı anahtarlar da bu kurala uyar; `CASCADE`, `SET NULL`, `SET DEFAULT` ve varsayılan `NO ACTION` kullanılmaz. Unutulmuş bir bağımlılık sessiz veri kaybına değil, hataya ve rollback'e yol açar. `SchemaRulesTest.everyForeignKeyRestrictsDeletes` bu kuralı veritabanı kataloğundan (`pg_constraint`) denetler. Silme sırası testleri tek başına yeterli değildir, çünkü varsayılan `NO ACTION` da bağımlısı olan satırın silinmesini reddeder ve bu testler V3 olmadan da geçer.
- **Yazılı istisna, `retired_request_keys.owner_id`:** Bu sütun bilinçli olarak yabancı anahtar değildir. Emekli anahtar, anı silindikten sonra da sahibine bağlı kalmalıdır; `users`'a `RESTRICT` bir anahtar, kullanıcının anıları silindikten sonra hesabın silinmesini engellerdi, başka bir silme kuralı ise yukarıdaki kuralla yasaktır. Bu yüzden tablonun temizlenmesi veritabanına değil, aşağıdaki hesap silme adımına bırakılır. Yabancı anahtar olmadığı için `everyForeignKeyRestrictsDeletes` bu sütunu denetlemez; yeni bir istisna ancak bu ADR'ye gerekçesiyle yazılarak eklenir.
- **Anı silme:** `MemoryService.delete` tek transaction içinde sırayla: anı satırını kilitleyerek sahipliği doğrular (ADR-0003); anının fotoğrafları için `file_cleanup_jobs` kayıtları ekler; `photos` satırlarını siler; anının oluşturma anahtarını (`client_request_id`) `retired_request_keys` tablosuna yazar (V6); en son `memories` satırını siler. Fiziksel dosyalar commit sonrasında temizleme işleyicisi tarafından silinir. Herhangi bir adım başarısız olursa hepsi geri alınır: kayıtlar ve dosyalar yerinde kalır, anahtar emekliye ayrılmaz.
- **Silme adımları servis kodunda görünür kalır:** Anahtarı emekliye ayırmak için `memories` üzerinde bir `AFTER DELETE` tetikleyicisi de değerlendirildi (API dışından yapılan silmeyi de kapsardı). Seçilmedi, çünkü Seçenek 1'i reddetme gerekçesiyle aynı soruna yol açar: silme transaction'ının bir adımı servis kodunda görünmez olur ve transaction örneği eksik anlatılır. Bu projede veriyi yalnız uygulama siler.
- **Hesap silme (ileride, KVKK talebi):** Aynı yol kullanıcı düzeyinde uygulanır: tüm anılar yukarıdaki gibi silinir, kullanıcının `retired_request_keys` satırları silinir, `sessions` satırları silinir, en son `users` satırı silinir; hepsi tek transaction'dadır. Emekli anahtar satırları yabancı anahtarla korunmadığı için bu adım unutulursa hata çıkmaz, sahipsiz satır kalır; hesap silme yazılırken bu adımın bir testle doğrulanması gerekir. Kişisel veri saklanmaz, yumuşak silme kullanılmaz.
- Yedeklerdeki kopyaların saklama süresi ayrı bir operasyon kararıdır ve bu ADR'nin kapsamında değildir.

## Sonuçlar

- Silme servisleri bağımlı kayıtları doğru sırayla silmek zorundadır; yanlış sıra `RESTRICT` hatasıyla yakalanır ve testte görünür.
- Rollback testi (proje dokümanındaki kasıtlı hata senaryosu) tüm silme adımlarını kapsayabilir.
- Kalıcı silme, anı ve fotoğrafın tekrar deneme anahtarlarını (`client_request_id`, `client_photo_id`) da siler. API sözleşmesi (ML-03) silinmiş kaynağın anahtarı tekrar gelirse yeni kayıt oluşturmayıp 409 `IDEMPOTENCY_KEY_RETIRED` döndürmeyi ister. Anılar için bu, V6'daki `retired_request_keys` tablosuyla uygulanmıştır: tablo içerik değil yalnız sahip, kapsam (`MEMORY_CREATE`) ve anahtarı saklar; anı oluşturma, emekli bir anahtarla gelen isteği 409 ile reddeder. Fotoğraf silme ucu henüz yoktur; eklendiğinde fotoğraf anahtarları aynı tabloya yeni bir kapsamla yazılır.
- Geri alma (çöp kutusu) özelliği istenirse bu karar yeni bir ADR ile yeniden değerlendirilir.
