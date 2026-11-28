# ADR-0002: Silme politikası

- Durum: Kabul edildi
- Tarih: 2026-10-24
- İlgili kart: ML-04 (inceleme notu), entity ve silme servisleri yazılmadan önce

## Bağlam

Şemadaki yabancı anahtarlar silme davranışı tanımlamıyordu (PostgreSQL varsayılanı `NO ACTION`). Anı silme ilk sürümün parçasıdır; proje dokümanı bunu ders için transaction örneği olarak tarif eder: sahiplik doğrulanır, anıya bağlı Photo kayıtları, Memory kaydı ve dosya temizleme işleri aynı veritabanı transaction'ında işlenir, fiziksel dosyalar commit sonrasında silinir. Hesap silme ilk sürüm ekranlarında yoktur, ancak KVKK kapsamında bir silme talebinin nasıl karşılanacağı entity'ler yazılmadan önce belirlenmelidir.

Değerlendirilen seçenekler:

1. **Veritabanında cascade (`ON DELETE CASCADE`):** Kod kısalır, ancak fotoğraf satırları sessizce silinir ve dosya temizleme işleri oluşturulmadan diskte sahipsiz dosyalar kalabilir. Silme adımları servis kodunda görünmez, transaction örneği de anlatılamaz hale gelir.
2. **Yumuşak silme (`deleted_at`):** Geri alma kolaylaşır, ancak kişisel veri ve fotoğraflar saklanmaya devam eder. KVKK silme talebi için ayrıca kalıcı silme gerekir. Ayrıca her sorguya filtre eklemeyi gerektirir; unutulan bir filtre başka bir silinmiş kaydı gösterebilir.
3. **Uygulama içinde açık kalıcı silme + veritabanında `RESTRICT`:** Servis bağımlı kayıtları sırayla ve aynı transaction'da siler; veritabanı, bağımlısı kalan bir satırın silinmesini reddeder.

## Karar

Seçenek 3 uygulanır.

- **Yabancı anahtar kuralı:** Şemadaki her yabancı anahtar açıkça `ON DELETE RESTRICT` tanımlanır; mevcut anahtarlar V3 ile böyle yapılmıştır. Yeni migration'larda eklenen yabancı anahtarlar da bu kurala uyar; `CASCADE`, `SET NULL`, `SET DEFAULT` ve varsayılan `NO ACTION` kullanılmaz. Unutulmuş bir bağımlılık sessiz veri kaybına değil, hataya ve rollback'e yol açar. Tek bilinçli istisna `retired_request_keys.owner_id` sütunudur (V6): yabancı anahtar yoktur, çünkü `RESTRICT` bir anahtar, anılar silindikten sonra emekli anahtarlar kaldığı için kullanıcı silmeyi engellerdi. Bu satırların temizliği hesap silme adımlarında açıkça yazılıdır. `SchemaRulesTest.everyForeignKeyRestrictsDeletes` bu kuralı veritabanı kataloğundan (`pg_constraint`) denetler. Silme sırası testleri tek başına yeterli değildir, çünkü varsayılan `NO ACTION` da bağımlısı olan satırın silinmesini reddeder ve bu testler V3 olmadan da geçer.
- **Anı silme:** Servis sahipliği doğrular; anının fotoğrafları için `file_cleanup_jobs` kayıtları ekler, `photos` satırlarını siler, anının tekrar deneme anahtarını `retired_request_keys` tablosuna yazar (V6) ve ardından `memories` satırını siler. Hepsi tek transaction'dadır. Anahtar tetikleyiciyle değil serviste açıkça yazılır; böylece seçenek 1'i reddetme gerekçesi burada da geçerli kalır ve silme adımlarının hepsi servis kodunda görünür. Fiziksel dosyalar commit sonrasında temizleme işleyicisi tarafından silinir.
- **Hesap silme (ileride, KVKK talebi):** Aynı yol kullanıcı düzeyinde uygulanır: tüm anılar yukarıdaki gibi silinir, `sessions` satırları ve kullanıcının `retired_request_keys` satırları silinir, en son `users` satırı silinir; hepsi tek transaction'dadır. Kişisel veri saklanmaz, yumuşak silme kullanılmaz.
- Yedeklerdeki kopyaların saklama süresi ayrı bir operasyon kararıdır ve bu ADR'nin kapsamında değildir.

## Sonuçlar

- Silme servisleri bağımlı kayıtları doğru sırayla silmek zorundadır; yanlış sıra `RESTRICT` hatasıyla yakalanır ve testte görünür.
- Rollback testi (proje dokümanındaki kasıtlı hata senaryosu) tüm silme adımlarını kapsayabilir.
- Kalıcı silme, anı ve fotoğrafın tekrar deneme anahtarlarını (`client_request_id`, `client_photo_id`) da siler. API sözleşmesi (ML-03) silinmiş kaynağın anahtarı tekrar gelirse yeni kayıt oluşturmayıp 409 `IDEMPOTENCY_KEY_RETIRED` döndürmeyi istediği için, emekli anahtarlar ayrı bir tabloda (`retired_request_keys`, V6) tutulur. Bu tablo içerik değil yalnızca kullanıcı kimliği, kapsam ve anahtarı saklar; hesap silmede kullanıcının diğer kayıtlarıyla aynı transaction'da silinir.
- Geri alma (çöp kutusu) özelliği istenirse bu karar yeni bir ADR ile yeniden değerlendirilir.
