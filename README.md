# Memory Lane

Memory Lane, kişisel bir anı defteridir. Kullanıcı hesap açar; anılarını başlık, tarih, kategori, duygu, isteğe bağlı konum ve en fazla beş fotoğrafla kaydeder; zaman çizelgesinde, haritada ve aramayla geri bulur. Her hesabın verisi yalnızca kendisine görünür.

Repo iki uygulamadan oluşur: Java + XML ile yazılmış bir **Android uygulaması** ve Java **Spring Boot REST API**. Veriler **PostgreSQL**'de tutulur. Proje bir ders kapsamında geliştirilmiştir.

**İçindekiler:** [Amaç](#projenin-amacı) · [Ekip](#ekip) · [Ekran görüntüleri](#ekran-görüntüleri) · [Proje yapısı](#proje-yapısı) · [Kapsam](#kapsam) · [Önkoşullar](#önkoşullar) · [Yapılandırma](#yapılandırma) · [Kurulum](#kurulum) · [Sunucu adresi](#mobil-uygulama-ve-sunucu-adresi) · [HTTPS](#https-ile-çalıştırma-ml-32) · [İlk deneme](#i̇lk-deneme) · [Testler ve kalite](#testler-ve-kalite) · [Mimari özeti](#mimari-özeti) · [Güvenlik](#güvenlik-hesap-oturum-ve-sahiplik) · [API özeti](#api-özeti) · [Bilinen eksikler](#bilinen-eksikler) · [Ortak Supabase](#ortak-postgresql--supabase)

## Projenin amacı

- **Kullanıcı için:** Anıları tek bir yerde, fotoğrafı, duygusu ve yeriyle saklamak; sonra zaman çizelgesinden, haritadan, takvimden ya da aramayla kolayca geri bulmak. "Tarihte Bugün" kartı, önceki yıllarda bugün yaşananları kendiliğinden hatırlatır.
- **Güvenlik için:** Her hesabın anıları ve fotoğrafları yalnız o hesaba görünür; başka bir hesabın verisi okunamaz, değiştirilemez ve silinemez.
- **Ders için:** Gerçek bir ekip yazılım sürecini uçtan uca uygulamak: katmanlı mimari ve SOLID, transaction ve gerçek veritabanıyla testler, her PR'da CI, kod incelemesi ve statik analiz.

## Ekip

Memory Lane dört kişilik bir ekibin ortak çalışmasıdır. Her iş bir Trello kartıyla başladı, ayrı bir dalda geliştirildi ve bir PR ile geldi; CI kurulduktan sonra main'e her birleşme CI'dan geçti ve incelemeyle onaylandı. Ekip birbirinin PR'larını satır satır okudu, bulguları yorumlarla düzeltti ve ortak demolarda hataları birlikte listeledi.

## Ekran görüntüleri

<table>
  <tr>
    <td align="center" width="33%"><img src="docs/images/ekranlar/01-giris.jpg" width="220" alt="Giriş ekranı"><br><b>Giriş</b></td>
    <td align="center" width="33%"><img src="docs/images/ekranlar/09-kayit.jpg" width="220" alt="Kayıt ekranı"><br><b>Kayıt</b></td>
    <td align="center" width="33%"><img src="docs/images/ekranlar/02-anilar.jpg" width="220" alt="Anılar ekranı ve Tarihte Bugün kartı"><br><b>Anılar ve Tarihte Bugün</b></td>
  </tr>
  <tr>
    <td valign="top">E-posta ve şifreyle giriş, şifreyi göster/gizle, kayıt ekranına geçiş. Oturum tokenı yalnız bellekte tutulur.</td>
    <td valign="top">E-posta, 15–128 karakterlik şifre ve şifre tekrarıyla hesap açma; kurallar ve hatalar alanların altında gösterilir.</td>
    <td valign="top">Yıl gruplu zaman çizelgesi, kategori filtreleri ve 20'şerli sayfalama. Üstteki kart önceki yıllarda bugüne ait anıları gösterir.</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/ekranlar/08-arama.jpg" width="220" alt="Arama sonuçları"><br><b>Arama</b></td>
    <td align="center"><img src="docs/images/ekranlar/03-detay.jpg" width="220" alt="Anı detayı"><br><b>Anı detayı</b></td>
    <td align="center"><img src="docs/images/ekranlar/07-ani-ekle.jpg" width="220" alt="Yeni anı formu"><br><b>Yeni anı</b></td>
  </tr>
  <tr>
    <td valign="top">Başlık ve açıklamada Türkçe karakterlere duyarlı arama; kategori filtresiyle birlikte çalışır.</td>
    <td valign="top">Fotoğraf galerisi ve tam ekran görüntüleme, kategori ve duygu rozetleri, günlük notu, konum; anıyı düzenleme ve silme.</td>
    <td valign="top">Başlık, tarih, not, kategori, duygu, haritadan konum ve en fazla 5 fotoğraf. Bağlantı koparsa yazılanlar korunur, tekrar denemek çift kayıt oluşturmaz.</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/ekranlar/04-harita.jpg" width="220" alt="Anı haritası"><br><b>Harita</b></td>
    <td align="center"><img src="docs/images/ekranlar/06-takvim.jpg" width="220" alt="Anı takvimi"><br><b>Anı takvimi</b></td>
    <td align="center"><img src="docs/images/ekranlar/05-profil.jpg" width="220" alt="Profil ekranı"><br><b>Profil</b></td>
  </tr>
  <tr>
    <td valign="top">MapLibre ve OpenStreetMap ile konumlu anılar. Bir noktaya dokununca fotoğraflı önizleme kartı açılır, kart detaya götürür.</td>
    <td valign="top">Aylık takvimde anılı günler işaretlenir; bir güne dokununca o günün anıları açılır, aylar arasında oklarla geçilir.</td>
    <td valign="top">Hesap kartı, anı sayısı ve ilk anının tarihi, oturum bilgisi, sunucu ve veritabanı durumu, çıkış.</td>
  </tr>
</table>

Görüntülerdeki hesap ve anılar sunum için oluşturulmuş örnek verilerdir; fotoğraflar çizimdir.

## Proje yapısı

| Klasör | İçerik |
|---|---|
| `backend/` | Java 17, Spring Boot 4.1.1 (Spring Web MVC, Spring Data JPA, JdbcClient), gömülü Tomcat, Flyway migration'ları, entegrasyon testleri |
| `mobile/` | Java 17, Android SDK 35, AGP 8.7.3; özellik bazlı paketler (`feature/<özellik>/data`, `feature/<özellik>/ui`) ve ortak altyapı (`core/`) |
| `docs/` | [Mimari](docs/architecture.md), [API sözleşmesi](docs/api-contract.md), [Git çalışma biçimi](docs/git-workflow.md) ve mimari karar kayıtları (`docs/adr/`) |
| `.github/` | CI iş akışı (Verify: backend ve mobil derleme, lint, test), PR şablonu, CODEOWNERS |

Mimari karar kayıtları (ADR):

- [ADR-0001](docs/adr/0001-spring-boot-uygulama-calisma-ortami.md): Payara Micro yerine Spring Boot ve gömülü Tomcat
- [ADR-0002](docs/adr/0002-silme-politikasi.md): Silme politikası ve fotoğraf sırası
- [ADR-0003](docs/adr/0003-sahiplik-denetimi.md): Oturum ve sahiplik denetimi
- [ADR-0004](docs/adr/0004-harita-kutuphanesi.md): Harita için MapLibre ve OpenStreetMap

## Kapsam

Proje kontrollü bir ders demosu olarak geliştirilir; mağaza yayını ve herkese açık hizmet planlanmaz.

Temel kapsam: kayıt, giriş, çıkış ve 24 saatlik iptal edilebilir oturum; anı oluşturma, listeleme (yıl gruplu zaman çizelgesi), detay, düzenleme ve silme; fotoğraf yükleme ve görüntüleme; Türkçe arama ve kategori filtresi; harita. Anılar ve fotoğraflar oturum sahibine bağlıdır; bir hesabın başka bir hesabın verisini okuyamaması, değiştirememesi ve silememesi ML-29 ile uygulanmıştır ve ML-31'in iki hesaplı testleriyle doğrulanır.

Kapsam dışı: şifre sıfırlama, profil düzenleme, e-posta doğrulama, sosyal giriş, sesli anı, EXIF, yakındakiler, senkronizasyon ve dışa aktarma. Temel teslimden sonra Tarihte Bugün (ML-26) ve aylık anı takvimi de eklendi; gelişmiş filtreler kapsam dışında kaldı.

Görev dağılımı: K1 hesap API'si ve anı oluşturma; K2 kayıt/giriş mobil ekranları ve fotoğraflar; K3 mobil oturum, liste, detay, düzenleme ve arama; K4 veritabanı altyapısı, sahiplik, harita, silme ve transaction.

## Önkoşullar

| Araç | Sürüm | Ne için |
|---|---|---|
| JDK | **17** (ör. Eclipse Temurin 17) | Backend ve mobil derleme. Gradle 8.14.3 JDK 25 ile çalışmaz; `JAVA_HOME` JDK 17'yi göstermelidir. |
| Android Studio + Android SDK Platform 35 | Güncel Android Studio | Yalnız mobil uygulama için; emülatör de buradan kurulur. |
| Docker Desktop | Güncel | Yerel PostgreSQL 17 ve backend entegrasyon testleri. Docker yoksa ortak Supabase veritabanı kullanılabilir; entegrasyon testleri yerelde atlanır, CI'da çalışır. |
| Git | Güncel | Repo. |

Gradle ayrıca kurulmaz: backend wrapper Gradle 8.14.3, mobil wrapper Gradle 8.9 indirir ve SHA-256 ile doğrular. Backend ve mobil build'leri bağımsızdır; yalnız çalıştırdığınız tarafın araçları gerekir.

## Yapılandırma

Kişiye özel ayarlar ve parolalar repoya girmez. `backend/.env`, `mobile/local.properties`, `backend/config/application-local.properties`, imzalama anahtarları ve SDK yolları `.gitignore` ile dışarıdadır; repoda yalnız parolasız örnekleri (`*.example`) vardır.

**Backend** (`backend/.env` dosyası veya gerçek ortam değişkenleri; ortam değişkenleri `.env` değerlerinin önüne geçer):

| Değişken | Varsayılan | Açıklama |
|---|---|---|
| `DB_PASSWORD` | *(yok, zorunlu)* | PostgreSQL parolası. Varsayılanı yoktur. |
| `DB_HOST`, `DB_PORT` | `127.0.0.1`, `5432` | Veritabanı adresi. |
| `DB_NAME`, `DB_USER` | `memory_lane`, `memory_lane` | Veritabanı ve kullanıcı adı. |
| `SPRING_DATASOURCE_URL`, `..._USERNAME`, `..._PASSWORD` | *(yukarıdakilerden oluşur)* | Tam JDBC adresi gerektiğinde (ör. Supabase, TLS parametreleriyle). |
| `SERVER_PORT` | `8080` | API portu. |
| `SPRING_FLYWAY_ENABLED` | `true` | Açılışta migration uygulanması. Ortak Supabase bağlantısında `false`'tur (aşağıda). |
| `SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE` | `10` | Bağlantı havuzu boyutu. |
| `MEMORYLANE_PHOTOS_DIRECTORY` | `storage/photos` | Fotoğraf dosyalarının klasörü (backend dizinine göre). |
| `SPRING_PROFILES_ACTIVE` | *(boş)* | `local` verilirse `backend/config/application-local.properties` okunur. |

Fotoğraf temizliğinin zamanlamaları (`MEMORYLANE_PHOTOS_CLEANUP_RETRY_DELAY`, `..._ORPHAN_SWEEP_DELAY`, `..._QUARANTINE_LIFETIME`) ve auth ayarları da değiştirilebilir; varsayılanlar `backend/src/main/resources/application.properties` içindedir.

**Mobil** (`mobile/local.properties`, `mobile/local.properties.example` dosyasından kopyalanır):

| Anahtar | Varsayılan | Açıklama |
|---|---|---|
| `sdk.dir` | — | Android SDK klasörü (`ANDROID_HOME` tanımlıysa gerekmez). |
| `memorylane.apiBaseUrl` | `http://10.0.2.2:8080/` | Backend adresi; `/` ile bitmelidir. Emülatör ve telefon için aşağıdaki [adres tablosuna](#mobil-uygulama-ve-sunucu-adresi) bakın. |

## Kurulum

Komutlar Windows PowerShell içindir; macOS/Linux'ta `.\gradlew.bat` yerine `./gradlew`, `copy` yerine `cp` kullanın.

**1. Repoyu klonlayın ve JDK'yı kontrol edin**

```powershell
git clone https://github.com/software-lecture-labs/memory-lane.git
cd memory-lane
java -version   # 17 olmalı
```

**2. Veritabanını hazırlayın** (iki seçenekten biri)

*A) Yerel PostgreSQL (Docker):*

```powershell
cd backend
copy .env.example .env      # .env içinde DB_PASSWORD değerini değiştirin
docker compose up -d
docker compose ps           # db servisi (healthy) görünmeli
```

Docker Compose ve uygulama aynı `backend/.env` dosyasını okur; parola tek yerde tutulur. Veriler `memorylane-db-data` volume'ünde kalır.

*B) Ortak Supabase veritabanı (Docker yoksa):* [Ortak PostgreSQL — Supabase](#ortak-postgresql--supabase) bölümündeki adımları izleyin.

**3. Backend'i başlatın** (`backend` dizininden)

```powershell
.\gradlew.bat bootRun
```

Açılışta Flyway bekleyen migration'ları uygular; boş veritabanı bu şekilde kurulur. Sunucu `http://localhost:8080` adresinde açılır. Kontrol:

```powershell
curl.exe http://localhost:8080/api/health    # {"status":"UP","database":"UP"}
```

Veritabanına ulaşılamazsa uygulama açılmaz ve ne yapılacağını yazar; açıkken veritabanı düşerse `/api/health` 503 döner. Yerel ayarlarla çalıştırmak için `backend/config/application-local.properties.example` dosyasını aynı klasörde `application-local.properties` olarak kopyalayıp `$env:SPRING_PROFILES_ACTIVE = 'local'` ile başlatın.

**4. Mobil uygulamayı çalıştırın**

```powershell
cd mobile
copy local.properties.example local.properties   # sdk.dir ve gerekirse memorylane.apiBaseUrl
.\gradlew.bat installDebug                        # açık emülatöre veya bağlı telefona kurar
```

Android Studio'da `mobile` klasörünü açıp **Run** ile de çalıştırabilirsiniz.

**Emülatörde yavaş açılış:** `installDebug` veya `adb install` ile kurulan debug sürüm önceden hazırlanmaz (`adb shell dumpsys package dexopt` çıktısında `status=run-from-apk`). Android her sınıfı ilk kullanıldığında doğruladığı için ilk açılış ve her ekranın ilk açılışı takılır; log'da "Skipped … frames" görünür. Bu kodla ilgili değildir; mağazadan veya release sürümle kurulan uygulamada doğrulama kurulumda yapılır. Kurulumdan sonra sınıfları bir kez önceden doğrulatmak yeterlidir (her yeni kurulumdan sonra tekrarlanır):

```powershell
adb shell cmd package compile -m verify -f com.memorylane
# adb PATH'te değilse tam yoluyla:
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" shell cmd package compile -m verify -f com.memorylane
```

Pixel 7 API 34 emülatöründe aynı APK'nın soğuk açılışı (`adb shell am start -W`, `TotalTime`) bu komuttan önce 3,2–5,8 sn, sonra 1,6–2,8 sn ölçüldü. Emülatör grafikleri yazılımla çizdiği için açılış gerçek telefondan yine yavaştır.

## Mobil uygulama ve sunucu adresi

| Cihaz | `memorylane.apiBaseUrl` | Not |
|---|---|---|
| Android emülatörü | `http://10.0.2.2:8080/` (varsayılan) | `10.0.2.2`, emülatörün içinden bilgisayarın `localhost`'udur; ayar gerekmez. |
| Gerçek telefon | `http://<bilgisayarın yerel IP adresi>:8080/` | Telefon ve bilgisayar aynı Wi-Fi'de olmalı; IP'yi `ipconfig` ile bulun. Windows Güvenlik Duvarı 8080 portuna gelen bağlantıya izin vermelidir. |

Düz `http` yalnız debug sürümde açıktır (`mobile/app/src/debug/res/xml/network_security_config.xml`). Release sürüm `https://` adres ister; adres `http://` ise release build bilerek durur ve release ağ ayarı düz HTTP'yi reddeder.

## HTTPS ile çalıştırma (ML-32)

Varsayılan geliştirme düzeni düz HTTP'dir. Kimlik bilgilerinin şifreli gitmesi istendiğinde (sunum, telefonla deneme) backend HTTPS ile açılır. Sertifika doğrulaması hiçbir aşamada kapatılmaz: bunun yerine bir **yerel sertifika otoritesi (CA)** üretilir ve yalnız geliştirme cihazına kurulur.

**1. Sertifikaları üretin** (Git Bash, `backend` klasöründe; telefon için bilgisayarın yerel IP'sini ekleyin):

```bash
sh scripts/yerel-tls.sh 192.168.1.34
```

Dosyalar Git dışındaki `backend/storage/tls` klasörüne yazılır. `ca.crt` cihaza kurulacak sertifikadır. `ca.key` yalnız sizde kalır; paylaşmayın, repoya koymayın. Sertifika `localhost`, `127.0.0.1`, `10.0.2.2` ve verdiğiniz IP'ler için geçerlidir; başka bir adresle bağlanan istemci bağlantıyı reddeder.

**2. Backend'i HTTPS ile açın.** Betiğin yazdığı satırları `backend/.env` dosyasına ekleyin:

```properties
SERVER_PORT=8443
server.ssl.bundle=memorylane
spring.ssl.bundle.pem.memorylane.keystore.certificate=file:storage/tls/server.crt
spring.ssl.bundle.pem.memorylane.keystore.private-key=file:storage/tls/server.key
```

Açılışta logda `Tomcat started on port 8443 (https)` görünür. Kontrol: `curl --cacert storage/tls/ca.crt https://localhost:8443/api/health`. Windows'un `curl`'ü yerel CA için iptal listesi arayıp bulamadığında reddeder; `--ssl-no-revoke` ekleyin. Bu yalnız iptal listesi aramasını kapatır, sertifika ve adres doğrulaması sürer.

**3. CA'yı cihaza kurun.** `ca.crt` dosyasını cihaza kopyalayın (emülatör için `adb push storage/tls/ca.crt /sdcard/Download/memorylane-ca.crt`). Ardından cihazın ayarlarında **Settings → Security & privacy → More security & privacy → Encryption & credentials → Install a certificate → CA certificate** yolunu izleyin (Android 14 emülatöründeki adlar; dil ve üreticiye göre değişebilir), uyarıda **Install anyway** deyip dosyayı seçin. Android'in uyarısı yerindedir: bir CA'yı kuran cihaz, o CA'nın imzaladığı her sertifikaya güvenir. Bu yüzden yerel CA'yı yalnız geliştirme ve sunum cihazına kurun; işiniz bitince **Encryption & credentials → Trusted credentials → User** sekmesinden kaldırın.

**4. Uygulamayı HTTPS adresiyle derleyin.** `mobile/local.properties` içinde `memorylane.apiBaseUrl=https://10.0.2.2:8443/` (emülatör) veya `https://<yerel IP>:8443/` (telefon).

**Güven zinciri:** Debug sürümü sistemin CA'larına ve cihaza kullanıcının kurduğu CA'lara güvenir (`debug-overrides`); release sürümü yalnız sistemin CA'larına güvenir ve düz HTTP'yi reddeder (`mobile/app/src/main/res/xml/network_security_config.xml`). Uygulama kodu sertifika veya ad doğrulamasına müdahale etmez; bunu `NetworkSecurityConfigTest` denetler. Gerçek bir yayında backend, genel bir CA'nın (örneğin Let's Encrypt) imzaladığı sertifikayla çalışır ve cihaza bir şey kurulmaz.

## İlk deneme

1. Uygulamada **Kayıt ol** ile iki hesap (A ve B) açın; şifre 15–128 karakterdir. Kayıt oturum açmaz, ardından giriş ekranına dönülür.
2. A ile giriş yapın. **Anı Ekle** ile başlık, tarih ve isterseniz kategori, duygu, konum ve en fazla 5 fotoğrafla bir anı kaydedin; anı zaman çizelgesinde kendi yılının altında görünür.
3. Anıya dokunup detayını, galerisini ve tam ekran fotoğrafı açın; **Anıyı Düzenle** ile değiştirin.
4. Uygulamayı kapatıp açın: token yalnız bellekte tutulduğu için yeniden giriş istenir.
5. **Profil → Çıkış yap** ile çıkıp B ile girin: B'nin listesinde, aramasında ve haritasında A'nın anısı görünmez.

### Demo hesapları

Sunum için iki hesabı ve örnek anılarını API üzerinden tek komutla oluşturabilirsiniz (Git Bash, repo kökünde, backend açıkken). Parolalar repoda tutulmaz, ortam değişkeninden okunur:

```bash
DEMO_A_PASSWORD='<15+ karakter>' DEMO_B_PASSWORD='<15+ karakter>' bash backend/scripts/demo-hesaplari.sh
```

Betik `demo-a@example.test` hesabına 3, `demo-b@example.test` hesabına 2 anı ekler ve sonunda iki hesabın birbirinin anılarını listede göremediğini, kimlikle de açamadığını (404) doğrular. Tekrar çalıştırmak güvenlidir; anılar sabit anahtarla gönderildiği için çift kayıt oluşmaz, uygulamada silinmiş bir demo anısı geri getirilmez. Varsayılan adres `http://localhost:8080`'dir ve betik yalnız yerel adrese yazar; ortak Supabase'e bağlı bir backend'e yanlışlıkla demo verisi yazılmasın diye uzak adres için `DEMO_ALLOW_REMOTE=1` gerekir. HTTPS için `DEMO_API_URL=https://localhost:8443 DEMO_CA_CERT=backend/storage/tls/ca.crt` ekleyin.

## Testler ve kalite

```powershell
cd backend
.\gradlew.bat test bootJar          # birim + entegrasyon testleri ve çalıştırılabilir JAR

cd ..\mobile
.\gradlew.bat assembleDebug lintDebug testDebugUnitTest
```

- **Backend entegrasyon testleri** gerçek PostgreSQL 17 üzerinde çalışır: Testcontainers tek bir geçici container açar, her test sınıfı Flyway ile kurulmuş şemayı kullanır. Docker yoksa bu testler yalnız yerelde atlanır (`@RequiresDocker`); CI'da (`CI` ortam değişkeni varken) hiçbir zaman atlanmaz, Docker yoksa build başarısız olur. Testlerde bağlantı havuzu küçültülmüştür (`backend/src/test/resources/config/application.properties`); her test sınıfının kendi uygulama bağlamı ortak test veritabanının bağlantı sınırını aşmasın diye.
- **Öne çıkan testler:** transaction ve rollback (`MemoryDeleteIntegrationTest`: ara hatada anı ve fotoğraflar korunur), sahiplik ve iki hesap (`OwnershipIntegrationTest`, `TwoAccountAccessIntegrationTest`), auth (`AuthIntegrationTest`: süresi dolan ve iptal edilen token, eşzamanlı kayıt), şema kuralları (`SchemaRulesTest`), dosya temizliği (`PhotoFileCleanupIntegrationTest`).
- **Mobil:** ViewModel, repository (MockWebServer) ve kural testleri JVM'de çalışır; Android lint uyarıları hata sayılır (`warningsAsErrors`).
- **CI:** Her PR'da GitHub Actions *Verify* iş akışı backend ve mobil için yukarıdaki komutları çalıştırır; merge için ikisinin de geçmesi ve en az bir onay gerekir.
- **Statik analiz:** Ders "A" notu bekler. Proje yerelde SonarQube Community 26.11 ile tarandı; ortak bir Sonar sunucusu ve repoda Sonar ayarı yoktur. #61 birleşmeden önceki ilk taramada notlar (güvenilirlik / güvenlik / sürdürülebilirlik / güvenlik incelemesi) backend için C / C / A / A, mobil için A / C / A / A idi; kod tekrarı iki tarafta da %0. Notları düşüren 9 bulgunun düzeltmeleri #61, #68, #75 ve fotoğraf yükleyici testi PR'larındadır; `MemoryService`'teki dinamik SQL bulgusu ayrı bir PR'da kapatılır. Son tarama bu PR'lar birleştikten sonra yapılır ve sonucu [mimari belgesine](docs/architecture.md#statik-analiz-a-hedefi) yazılır; o zamana kadar A alındığı iddia edilmez.

Bir değişikliğin doğrulama sonucunun kaynağı ilgili PR açıklaması ve o commit'in GitHub Actions kontrolleridir; bu belge kalıcı kurulum bilgisini içerir.

### CI raporları

GitHub Actions içindeki Verify çalıştırmasının Artifacts bölümünden `backend-reports` ve `mobile-reports` raporlarına ulaşabilirsiniz. Test ve lint raporları, ilgili adım başarısız olsa da 14 gün saklanır. Derleme rapor üretemeden durursa artifact oluşmayabilir; rapor bulunmaması testlerin başarılı olduğu anlamına gelmez. Sonuç için ilgili işin durumunu ve loglarını kontrol edin.

Her iki build Gradle önbelleğini kullanır; yalnızca main çalıştırmaları önbelleğe yazar.

## Mimari özeti

İki tarafta da **katmanlı mimari** kullanılır; her katman yalnız bir alttakini bilir. Backend tek bir uygulama olarak dağıtılır. Değerlendirilen alternatifler (controller içinde doğrudan veri erişimi, mikroservisler, Jakarta EE/Payara) ve seçimin gerekçesi [mimari belgesinde](docs/architecture.md#ml-01-ders-kriterleri-ve-alternatifler): katmanlar dört kişilik ekipte sorumlulukları ayırır, tek dağıtım kapsam için yeterlidir; mikroservisler gereksiz servis iletişimi ve dağıtım yükü getirirdi.

```
Android (MVVM)                               Backend (katmanlı)
Fragment (XML ekran, yalnız çizer)            Controller   HTTP sözleşmesi, doğrulama, durum kodları
  -> ViewModel (ekran durumu, kurallar)         -> Service  iş kuralları, @Transactional sınırı, sahiplik
    -> Repository arayüzü                         -> JdbcClient / Spring Data JPA
      -> Retrofit + OkHttp  --- HTTPS/JSON --->      -> PostgreSQL 17 (şema: Flyway V1-V6)
```

- **Çalışma ortamı (application server):** Spring Boot'un gömülü Tomcat'i; öğretim elemanı bu seçimi PR #2 incelemesinde bu dönem için kabul etti. Payara Micro yerine seçilme gerekçesi ve Jakarta EE karşılıkları [ADR-0001](docs/adr/0001-spring-boot-uygulama-calisma-ortami.md)'de. `bootJar` çalıştırılabilir tek bir JAR üretir.
- **Veritabanı:** PostgreSQL 17. Şemanın sahibi Flyway'dir; uygulanmış migration değiştirilmez, her değişiklik yeni bir sürüm dosyasıdır. Hibernate şemayı yalnız doğrular (`ddl-auto=validate`).

### SOLID

Koddan örnekler; ilke ilke açıklama [mimari belgesinde](docs/architecture.md#solid):

- **Tek sorumluluk:** `MemoryController` yalnız HTTP'yi, `MemoryService` iş kurallarını ve transaction'ı, `OwnershipGuard` yalnız sahiplik denetimini, `PhotoStorage` dosya saklamayı, `PhotoFileCleanup` commit sonrası dosya temizliğini yürütür. Mobilde Fragment yalnız çizer, kurallar ViewModel'dedir.
- **Açık/kapalı:** Fotoğraf servisi `PhotoStorage` arayüzünü bilir; bugün `LocalPhotoStorage` diske yazar, başka bir depolama servis değişmeden eklenebilir.
- **Liskov:** Testlerdeki sahte repository'ler (`FakeMemoryDetailRepository` vb.) gerçek uygulamanın sözleşmesine uyar (geri çağrı tam bir kez, iptal edilince hiç); ViewModel'ler aynı kodla iki uygulamada da çalışır.
- **Arayüz ayrımı:** Mobil `MemoryRepository` tek sınıftır ama ekranlar yalnız ihtiyaç duydukları arayüzü görür: `MemoryListRepository`, `MemoryDetailRepository`, `MemoryEditRepository`…
- **Bağımlılığın tersine çevrilmesi:** Ekranlar somut sınıfları değil arayüzleri ister; somut sınıfları yalnız `AppContainer` (mobilde elle bağımlılık enjeksiyonu) ve Spring'in constructor injection'ı bilir.

### Transaction

Birden çok yazma tek bir service transaction'ında yapılır; biri başarısız olursa hepsi geri alınır. Kurallar [mimari belgesinde](docs/architecture.md#transaction) ve [ADR-0002](docs/adr/0002-silme-politikasi.md)'de.

- **Anı silme** (`MemoryService.delete`, ML-13): anı satırı kilitlenir, fotoğraf dosyaları temizlik kuyruğuna alınır, fotoğraf kayıtları silinir, anının oluşturma anahtarı `retired_request_keys` tablosuna yazılır (V6) ve anı silinir. `MemoryDeleteIntegrationTest`, fotoğraflar silindikten sonra kasıtlı bir hata üretir ve anının, fotoğraf kayıtlarının ve dosyaların korunduğunu gösterir. Dosyalar transaction'a dahil edilemediği için yalnız commit sonrasında silinir.
- **Fotoğraf yükleme** (`PhotoService.upload`): anı satırı kilitlenir; tekrar denemesi, 5 fotoğraf sınırı ve sıra aynı kilit altında karar verilir. Transaction geri alınırsa diske yazılmış dosya da silinir.
- **Anı güncelleme** (`MemoryService.update`): `If-Match` sürüm kontrolü ve yazma aynı kilit altında yapılır; eşzamanlı ikinci yazma 412 alır, veri kaybolmaz.

## Güvenlik: hesap, oturum ve sahiplik

- **Hesap ve oturum:** Parolalar Argon2id ile özetlenir; 24 saat geçerli rastgele tokenın veritabanında yalnız SHA-256 özeti tutulur. Çıkış tokenı iptal eder. Ham parola ve token loglanmaz. Kayıt/giriş IP başına dakikada 20 istekle, hatalı giriş hesap başına 5 denemeyle sınırlıdır. Mobil uygulama tokenı yalnız bellekte tutar. Ayrıntılar aşağıdaki [Hesap ve oturum ayrıntıları](#hesap-ve-oturum-ayrıntıları) bölümünde.
- **Sahiplik** ([ADR-0003](docs/adr/0003-sahiplik-denetimi.md)): `SessionAuthenticationFilter`, `/api/v1/auth/` dışındaki her istekte oturumu controller'dan önce doğrular; oturumsuz istek `401 INVALID_SESSION` alır. Kullanıcı kimliği yalnız oturumdan gelir (`@CurrentUser`); istemcinin gönderdiği sahip bilgisi kullanılmaz. Her anı ve fotoğraf işlemi `OwnershipGuard` ile denetlenir; başka hesabın kaynağı ile var olmayan kaynak aynı `404` yanıtını alır, böylece varlığı sızmaz. Fotoğraflar herkese açık bir klasörden değil, yalnız sahibine dönen korumalı bir uçtan sunulur.

## API özeti

Tüm iş uçları `/api/v1` altındadır; `/api/v1/auth/` dışındakiler `Authorization: Bearer <token>` ister. Hatalar `{"code": "...", "message": "..."}` biçimindedir; yanıtlar `Cache-Control: no-store` taşır. Alanlar, örnek istek/yanıtlar, hata kodları, sayfalama ve tekrar deneme kuralları [API sözleşmesinde](docs/api-contract.md).

| Yöntem ve yol | İş |
|---|---|
| `POST /api/v1/auth/register` | Hesap açar (201); oturum açmaz. |
| `POST /api/v1/auth/login` | Bearer token ve `expiresAt` döndürür. |
| `GET /api/v1/auth/me` | Token sahibini döndürür. |
| `POST /api/v1/auth/logout` | Yalnız o tokenı iptal eder (204). |
| `POST /api/v1/memories` | Anı oluşturur (201). `Idempotency-Key` zorunludur; aynı anahtarla tekrar ikinci anı oluşturmaz. |
| `GET /api/v1/memories?page=&size=&q=&category=` | Hesabın anılarını `memoryDate` yeniden eskiye, 20'şerli sayfalarla listeler; Türkçe arama ve kategori filtresi SQL'de, sayfalamadan önce uygulanır. |
| `GET /api/v1/memories/map?q=&category=` | Konumlu anıların noktaları; sayfalanmaz, en fazla 1000 nokta, fazlası `truncated=true`. |
| `GET /api/v1/memories/{id}` | Anı detayı ve fotoğrafları; güçlü `ETag` başlığıyla. |
| `PUT /api/v1/memories/{id}` | Anıyı günceller; `If-Match` zorunludur. Başka yerde değiştiyse 412. |
| `DELETE /api/v1/memories/{id}` | Anıyı ve fotoğraflarını tek transaction'da siler (204). |
| `POST /api/v1/memories/{id}/photos` | Tek JPEG/PNG yükler (multipart `file`, en fazla 5.000.000 bayt, anı başına 5 fotoğraf); `Idempotency-Key` zorunludur. |
| `GET /api/v1/memories/{id}/photos` | Fotoğrafları sırasıyla listeler. |
| `GET /api/v1/memories/{id}/photos/{photoId}/content` | Fotoğraf dosyası; yalnız anının sahibine. |
| `GET /api/health` | Sunucu ve veritabanı durumu (oturum gerekmez). |

Başka hesaba ait ve var olmayan anı/fotoğraf aynı `404` yanıtını alır.

## Teslim güvenliği kanıtları (ML-32)

| Kabul kriteri | Kanıt |
| --- | --- |
| Kimlik bilgileri için HTTPS çalışır | `HttpsIntegrationTest`: backend yukarıdaki `.env` ayarlarıyla HTTPS sunar; sertifikaya güvenen istemci kayıt olup giriş yapar; TLS portundaki düz HTTP API yanıtı almaz. |
| Sertifika doğrulama kapatılmaz | `HttpsIntegrationTest`: sertifikaya güvenmeyen istemci ve sertifikada olmayan bir adla bağlanan istemci reddedilir. `NetworkSecurityConfigTest`: release yalnız sistem CA'larına güvenir, kodda `TrustManager` veya `HostnameVerifier` yoktur. |
| Giriş sınırlaması test edilir | `AuthIntegrationTest`: altıncı hatalı giriş HTTP üzerinden 429, `RATE_LIMITED` ve `Retry-After` alır, pencere bitince açılır; IP sınırı hatalı biçimli istekleri de sayar. `AuthLimiterTest`: eşzamanlı hatalı denemeler hesap kotasını (5) aşamaz, başarılı giriş sayacı sıfırlar. |
| Şifre ve token loglarda yoktur | `AuthBodyLoggingIntegrationTest`: Spring web logları TRACE iken bile parola ve token loga yazılmaz. `ErrorLoggingTest`: hata logları oturum token'ını ve sorgu metnini içermez. |
| Repoda gerçek parola yoktur | Parolalar `.env` ve ortam değişkenlerinde, `.gitignore` ile dışarıda; repoda yalnız parolasız örnekler var. Bütün Git geçmişi `gitleaks` ile tarandı (51 dal, 292 commit): 4 bulgunun dördü de test sabiti veya sözleşmedeki örnek değer, gerçek sır yok. |
| Demo iki hesabın ayrıldığını gösterir | `backend/scripts/demo-hesaplari.sh` sonunda ayrımı denetler; `TwoAccountAccessIntegrationTest` ve `OwnershipIntegrationTest` bütün korumalı uçları iki hesapla sınar. |

## Bilinen eksikler

- **Fotoğraf silme:** `DELETE /api/v1/memories/{id}/photos/{photoId}` sözleşmede tanımlı, henüz uygulanmadı. Anı silindiğinde fotoğrafları da silinir. Bu uç eklendiğinde silinen fotoğrafın tekrar deneme anahtarı da emekliye ayrılmalıdır; bunun için `ck_retired_request_keys_scope` kısıtı yeni bir migration ile genişletilir ([ADR-0002](docs/adr/0002-silme-politikasi.md)).
- **Statik analiz:** Araç ve kalite kapısı henüz kurulmadı (yukarıda [Testler ve kalite](#testler-ve-kalite)).
- **HTTPS:** Varsayılan geliştirme düzeni düz HTTP'dir; HTTPS yerel bir CA ile açılır ([HTTPS ile çalıştırma](#https-ile-çalıştırma-ml-32)). Gerçek bir yayın için genel bir CA'nın sertifikası gerekir; bu proje herkese açık bir dağıtım yapmaz.
- **Tek sunucu varsayımı:** Giriş sınırlama sayaçları bellektedir ve yeniden başlatmada sıfırlanır; proxy arkasında IP sınırı ortaklaşabilir ([Proxy varsayımı](#proxy-varsayımı)). Fotoğraf dosyaları backend'in diskindedir; birden çok backend dosyaları paylaşmaz ([Fotoğraf dosyaları](#fotoğraf-dosyaları)).
- **Konum:** Yalnız koordinat tutulur; yer adı/adres çözümlemesi yapılmaz.
- **Mobil oturum:** Token yalnız bellekte tutulur; uygulama kapanınca yeniden giriş gerekir. Bu bilinçli bir karardır (kalıcı giriş ve refresh token kapsam dışı).

## Ortak PostgreSQL — Supabase

1. Şema sorumlusundan ekip bağlantı dosyasını güvenli kanaldan alın ve `backend/.env` olarak kaydedin. Repodaki `backend/.env.supabase.example` aynı ayarların parolasız örneğidir.
2. [Supabase PostgreSQL CA sertifikasını](https://supabase-downloads.s3-ap-southeast-1.amazonaws.com/prod/ssl/prod-ca-2021.crt) indirip `backend/config/supabase-ca.crt` adıyla kaydedin. Backend, Session pooler üzerinden TLS ile bağlanır. Supabase Data API kapalıdır.
3. JDK 17 ile `backend` klasöründen Windows'ta `.\gradlew.bat bootRun`, macOS/Linux'ta `./gradlew bootRun` çalıştırın. `GET http://localhost:8080/api/health` yanıtında veritabanı `UP` olmalıdır. Android uygulaması Spring Boot API adresini kullanır.

Uygulama veritabanına sınırlı `memorylane_app` kullanıcısıyla bağlanır: bu kullanıcı satır okuyup yazabilir, tablo oluşturamaz, silemez, boşaltamaz, değiştiremez ve migration geçmişini okuyamaz. Yetkiler ve güvenlik sınırları (en fazla 20 bağlantı, 30 sn sorgu süresi) [`backend/db/supabase/memorylane_app_role.sql`](backend/db/supabase/memorylane_app_role.sql) dosyasındadır; sonraki migration'ların oluşturduğu tablolara satır yetkisi otomatik verilir. Tam yetkili şema sahibi (`postgres`) bilgileri yalnız şema sorumlusundadır, Git dışındaki `backend/.env.owner` dosyasında durur ve yalnız migration için kullanılır; uygulama bu hesapla çalıştırılmaz.

Ekip bağlantısında Flyway kapalıdır. Şema sorumlusu, yalnızca güncel `main` üzerinden ve şema sahibi bağlantısıyla `SPRING_FLYWAY_ENABLED=true` kullanarak migration uygular. Türkçe arama migration’ı V4 uygulanmadan önce, silme ve fotoğraf sırası migration’ı V3 ana dala birleşmiş ve şemaya uygulanmış olmalıdır. Ortak ortamda yalnız deneme verisi kullanın.

Uygulamayı ortak veritabanında başlatmadan yalnız migration çalıştırmak için backend'in kullandığı Flyway sürümünün CLI imajı kullanılabilir (uygulamanın kendisi başlatılmaz, zamanlanmış işler çalışmaz). Önce prova yapın: şemayı veri olmadan (`pg_dump -n memorylane` ve kullanıcı tablolarında `--exclude-table-data`) geçici bir PostgreSQL 17 konteynerine aktarıp aynı komutu orada çalıştırın. `validateOnMigrate` uygulanmış migration dosyalarının değişmediğini de denetler.

```powershell
docker run --rm -e FLYWAY_USER -e FLYWAY_PASSWORD -v "${PWD}\src\main\resources\db\migration:/flyway/sql:ro" -v "${PWD}\config:/ca:ro" flyway/flyway:12.4.0 "-url=jdbc:postgresql://<host>:5432/postgres?sslmode=verify-full&sslrootcert=/ca/supabase-ca.crt" -schemas=memorylane -defaultSchema=memorylane -locations=filesystem:/flyway/sql -validateOnMigrate=true migrate
```

Ortak Supabase şeması 28.11.2026 itibarıyla V6'dadır (V3–V6 bu yöntemle, önce provada denenerek uygulandı; mevcut kayıtlar korundu, V5 mevcut anılara 1 sürümünü verdi, V6 yalnız emekli anahtarlar tablosunu ekledi). Otomatik entegrasyon testleri CI'da ayrı PostgreSQL kullanır.

## Hesap ve oturum ayrıntıları

`POST /api/v1/auth/register` e-posta ve parolayla hesap açar (201); otomatik oturum açmaz. `POST /api/v1/auth/login` aynı JSON alanlarıyla Bearer token ve `expiresAt` döndürür. `GET /api/v1/auth/me` token sahibini döndürür; `POST /api/v1/auth/logout` yalnız o tokenı iptal eder (204). Son iki istekte `Authorization: Bearer <accessToken>` gerekir. Çıkış aynı doğru biçimli tokenla tekrarlanabilir; geçersiz/süresi dolmuş oturumla `me` 401 döner.

Kayıtta e-posta kırpılıp küçük harfe çevrilir; parola 15–128 Unicode karakterdir, kırpılmaz. Argon2id (19 MiB, 2 geçiş, 1 paralellik) parola özeti; 32 rastgele bayttan üretilen 24 saatlik tokenın yalnız SHA-256 özeti PostgreSQL'e yazılır. Ham parola/token loglanmaz. Yanıtlar `Cache-Control: no-store` taşır.

Auth gövdesi 8 KiB ile, kayıt/giriş denemeleri gerçek bağlantı IP'si başına 20/dakika ile sınırlıdır. Login için normalize e-posta başına beş başarısız denemeden sonra pencere bitene kadar 429/Retry-After döner. Başarılı giriş hesabın başarısızlık sayacını sıfırlar. Sayaçlar bu kontrollü, tek sunuculu demo için bellektedir; yeniden başlatmada sıfırlanır ve birden çok sunucu arasında paylaşılmaz. Proxy başlıklarına güvenilmez; proxy kullanımı ayrıca yapılandırılmalıdır. HTTPS kurulumu [HTTPS ile çalıştırma](#https-ile-çalıştırma-ml-32) bölümünde, iş kaynaklarının sahiplik denetimi ML-29 kapsamındadır.

Mevcut Flyway `users`/`sessions` şeması, UserAccount/UserSession JPA eşlemeleri ve dar `AuthRepository` ile kullanılır. `INSERT ... ON CONFLICT` eşzamanlı kayıtta tek hesap üretir; parola hesaplaması transaction dışındadır; hesap ekleme, oturum oluşturma ve iptal yalnız repository'deki kısa transaction'lar içinde çalışır. Session–User ilişkisi çoktan-biredir; JPA şemayı değiştirmez, Flyway şemasını doğrular. API biçimleri [sözleşmede](docs/api-contract.md), çalıştırma/test komutları yukarıdadır. Auth entegrasyon testleri HTTP uçlarını gerçek PostgreSQL üzerinde kontrol eder; Docker yoksa yalnız yerelde atlanır, CI'da zorunludur.

### Hash kapasitesi ve oturum bakımı

Argon2id çalışma belleği işlem başına 19 MiB olarak yapılandırılmıştır. Kayıt, giriş ve bilinmeyen kullanıcı doğrulaması aynı Semaphore sınırını paylaşır: varsayılan en fazla iki hash işlemi, yani Argon2 çalışma alanları için yaklaşık 38 MiB. Bu sayı toplam JVM belleği veya ölçülmüş heap tepe değeri değildir; kütüphane nesneleri ve uygulamanın diğer kullanımları ayrıca yer tutar. `memorylane.auth.max-concurrent-hashes` 1–8 aralığında ayarlanabilir; yükseltmeden önce sunucunun belleği ölçülmelidir. Kapasite doluysa kuyruk oluşturulmaz; `503 AUTH_BUSY` ve `Retry-After: 1` döner. Parola hash/verify işlemi DB transaction'ı ve bağlantısı tutmaz; repository okuma/yazmaları ayrı kısa transaction'lardır.

Süresi dolan token, temizlik beklenmeden hemen 401 ile reddedilir. Başlangıçtan bir saat sonra ve ardından saatte bir çalışan temizlik işi `expires_at <= şimdi` kayıtlarını, çağrı başına en fazla 1.000 satırlık kısa transaction ile siler. İptal edilmiş kayıtlar da doğal sona erme zamanına kadar tutulur; ardından aynı iş tarafından silinir. Aktif oturumlar korunur. Büyük birikimde kalan kayıtlar sonraki turlarda temizlenir; daha yüksek trafik için ayrı indeks/bakım planı ve çalışma sıklığı değerlendirilmelidir. `memorylane.auth.session-cleanup-delay` ISO-8601 süre olarak ayarlanabilir (varsayılan `PT1H`). Temizlik hatası tokenın geçerlilik süresini uzatmaz.

### Proxy varsayımı

Mevcut geliştirme/ders demosu backend'e doğrudan bağlantı varsayar. `getRemoteAddr()` doğrudan bağlantının adresidir; reverse proxy/load balancer arkasında bütün kullanıcılar için proxy IP'si görünebilir ve IP başına 20/dakika sınırı ortak bir kotaya dönüşebilir. Bu kurulum proxy arkasında kullanıcı bazlı doğru IP sınırı sağladığı iddiasını taşımaz. Hesap başına başarısız giriş sınırı bundan bağımsız kalır. `Forwarded`/`X-Forwarded-For` başlıkları kodda doğrudan okunmaz; istemcinin yazdığı başlığa güvenilmez. Dağıtımda güvenilir proxy adresleri, backend'e doğrudan erişim ve başlıkların proxy tarafından temizlenip yeniden yazılması birlikte ele alınmalı; ancak bundan sonra uygun Spring/Tomcat forwarded-header stratejisi seçilip iki farklı istemciyle test edilmelidir. Load balancer yapılandırması bu K1 backend değişikliğine dahil değildir.

## Fotoğraf dosyaları

`POST /api/v1/memories/{id}/photos` tek bir JPEG/PNG dosyasını `file` adlı multipart alanında ve `Idempotency-Key` başlığıyla alır. `GET /api/v1/memories/{id}/photos` anının fotoğraflarını sırasıyla listeler, her fotoğrafın `contentUrl` adresi dosyayı yalnız anının sahibine döndürür. Kurallar ve hata kodları [API sözleşmesindedir](docs/api-contract.md#fotoğraf-endpointleri-ve-yanıtı).

Dosyalar backend'in diskinde, varsayılan olarak `backend/storage/photos` klasöründe tutulur; klasör Git dışındadır ve `MEMORYLANE_PHOTOS_DIRECTORY` ile değiştirilebilir. Veritabanında yalnız fotoğraf kaydı durur. Ortak Supabase veritabanını kullanırken her geliştiricinin backend'i kendi klasörünü kullanır: başka bir backend üzerinden yüklenmiş fotoğrafın kaydı görünür ama dosyası sizde olmadığı için içerik isteği 404 döner. Demo ve fotoğraf denemeleri tek bir backend üzerinden yapılmalıdır.
