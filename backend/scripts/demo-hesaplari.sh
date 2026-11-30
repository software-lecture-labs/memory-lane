#!/usr/bin/env bash
# ML-32: Sunum için iki demo hesabı ve örnek anılar oluşturur, sonra iki hesabın birbirinin
# anılarını göremediğini kontrol eder.
#
# Veritabanına doğrudan yazmaz; her şeyi arka ucun genel API'si üzerinden yapar. Böylece
# kayıt, parola hash'i, sahiplik ve doğrulama kuralları gerçek uygulamadaki gibi çalışır.
# Migration değildir; demo verisi şemaya kalıcı olarak girmez.
#
# Parolalar repoda tutulmaz, ortam değişkeninden okunur (15–128 karakter):
#   DEMO_A_PASSWORD='...' DEMO_B_PASSWORD='...' bash backend/scripts/demo-hesaplari.sh
#
# İsteğe bağlı değişkenler:
#   DEMO_API_URL      varsayılan http://localhost:8080 (HTTPS için ör. https://localhost:8443)
#   DEMO_CA_CERT      HTTPS'te backend sertifikasını imzalayan CA (ör. backend/storage/tls/ca.crt);
#                     sertifika doğrulaması hiçbir zaman kapatılmaz
#   DEMO_A_EMAIL      varsayılan demo-a@example.test
#   DEMO_B_EMAIL      varsayılan demo-b@example.test
#   DEMO_ALLOW_REMOTE 1 verilmedikçe yalnız yerel adreslere (localhost, 127.0.0.1) istek atılır;
#                     ortak veritabanına bağlı bir arka uca yanlışlıkla demo verisi yazılmasın diye.
#
# Tekrar çalıştırmak güvenlidir: hesap zaten varsa yalnız giriş yapılır, anılar sabit
# Idempotency-Key ile gönderildiği için ikinci kez oluşturulmaz. Uygulamada silinmiş bir demo
# anısının anahtarı emekliye ayrılmıştır (V6); o anı geri getirilmez, atlanır.
set -euo pipefail

API="${DEMO_API_URL:-http://localhost:8080}"
API="${API%/}"
A_EMAIL="${DEMO_A_EMAIL:-demo-a@example.test}"
B_EMAIL="${DEMO_B_EMAIL:-demo-b@example.test}"
A_PASSWORD="${DEMO_A_PASSWORD:-}"
B_PASSWORD="${DEMO_B_PASSWORD:-}"

fail() { echo "HATA: $*" >&2; exit 1; }

command -v curl >/dev/null || fail "curl bulunamadı."
[ -n "$A_PASSWORD" ] && [ -n "$B_PASSWORD" ] || fail "DEMO_A_PASSWORD ve DEMO_B_PASSWORD ortam değişkenleri gerekli."
[ "$A_EMAIL" != "$B_EMAIL" ] || fail "İki demo hesabının e-postası farklı olmalı."
CURL_TLS=""
if [ -n "${DEMO_CA_CERT:-}" ]; then
  [ -f "$DEMO_CA_CERT" ] || fail "DEMO_CA_CERT dosyası yok: $DEMO_CA_CERT"
  # Git Bash'te /c/... yolunu Windows curl'ünün okuyabileceği C:/... biçimine çevir.
  if command -v cygpath >/dev/null; then DEMO_CA_CERT=$(cygpath -m "$DEMO_CA_CERT"); fi
  CURL_TLS="cacert = \"$DEMO_CA_CERT\""
  # Windows curl'ü (Schannel) yerel CA için iptal listesi arar ve bulamayınca reddeder. Bu ayar
  # yalnız o aramayı kapatır; sertifika zinciri ve adres doğrulaması sürer.
  if curl -V | grep -q Schannel; then CURL_TLS+=$'\n'"ssl-no-revoke"; fi
fi
case "$API" in
  http://localhost:*|http://127.0.0.1:*|https://localhost:*|https://127.0.0.1:*) ;;
  *) [ "${DEMO_ALLOW_REMOTE:-}" = "1" ] || fail "$API yerel değil. Bilerek istiyorsanız DEMO_ALLOW_REMOTE=1 verin." ;;
esac

# JSON metni için ters eğik çizgi ve tırnak kaçışı (parolada bulunabilirler).
json_string() {
  local s=${1//\\/\\\\}
  s=${s//\"/\\\"}
  printf '"%s"' "$s"
}

# İstek atar; gövdeyi BODY'ye, durum kodunu STATUS'a yazar. Parola ve token komut satırında
# (işlem listesinde) görünmesin ve diske yazılmasın diye bütün curl ayarları, istek gövdesi
# dahil, stdin'den verilir.
request() {
  local method=$1 path=$2 body=${3:-} token=${4:-} key=${5:-}
  local config="url = \"$API$path\"
request = \"$method\"
silent
show-error
write-out = \"\\n%{http_code}\""
  [ -n "$CURL_TLS" ] && config+=$'\n'"$CURL_TLS"
  [ -n "$token" ] && config+=$'\n'"header = \"Authorization: Bearer $token\""
  [ -n "$key" ] && config+=$'\n'"header = \"Idempotency-Key: $key\""
  if [ -n "$body" ]; then
    config+=$'\n'"header = \"Content-Type: application/json\""
    # curl ayar dosyasında tırnak içindeki değerde \ ve " kaçışlanır.
    local quoted=${body//\\/\\\\}
    quoted=${quoted//\"/\\\"}
    config+=$'\n'"data-binary = \"$quoted\""
  fi
  local out
  out=$(printf '%s\n' "$config" | curl --config -) \
    || fail "$API adresine ulaşılamadı. Arka uç çalışıyor mu?"
  STATUS=${out##*$'\n'}
  BODY=${out%$'\n'*}
}

field() { printf '%s' "$BODY" | sed -n "s/.*\"$1\":\"\([^\"]*\)\".*/\1/p"; }

# Hesabı oluşturur (varsa atlar) ve oturum token'ını TOKEN'a yazar.
login() {
  local email=$1 password=$2
  local credentials="{\"email\":$(json_string "$email"),\"password\":$(json_string "$password")}"
  request POST /api/v1/auth/register "$credentials"
  case "$STATUS" in
    201) echo "  $email oluşturuldu." ;;
    409) echo "  $email zaten var, giriş yapılıyor." ;;
    *) fail "$email kaydedilemedi ($STATUS): $BODY" ;;
  esac
  request POST /api/v1/auth/login "$credentials"
  [ "$STATUS" = 200 ] || fail "$email giriş yapamadı ($STATUS): $BODY"
  TOKEN=$(field accessToken)
  [ -n "$TOKEN" ] || fail "Giriş yanıtında token yok."
}

# memory <token> <idempotency-key> <json gövde>; anı kimliğini MEMORY_ID'ye yazar.
memory() {
  MEMORY_ID=""
  request POST /api/v1/memories "$3" "$1" "$2"
  case "$STATUS" in
    201|200) MEMORY_ID=$(field id); echo "  $(field title)" ;;
    409) case "$BODY" in
           *IDEMPOTENCY_KEY_RETIRED*) echo "  (bu demo anısı uygulamada silinmiş; geri getirilmedi)" ;;
           *) fail "Anı oluşturulamadı ($STATUS): $BODY" ;;
         esac ;;
    *) fail "Anı oluşturulamadı ($STATUS): $BODY" ;;
  esac
}

echo "Demo verisi: $API"

echo "A hesabı"
login "$A_EMAIL" "$A_PASSWORD"; A_TOKEN=$TOKEN
memory "$A_TOKEN" 6d0a1f3e-0001-4a00-8a00-00000000a001 \
  '{"title":"Kapadokya balon sabahı","description":"Gün doğarken yüzlerce balon aynı anda havalandı.","memoryDate":"2025-09-14","category":"TRAVEL","emotion":"EXCITED","location":{"latitude":38.6431,"longitude":34.8289}}'
A_MEMORY=$MEMORY_ID
memory "$A_TOKEN" 6d0a1f3e-0001-4a00-8a00-00000000a002 \
  '{"title":"Babaannemin bahçesi","description":"Erik ağacının altında çay ve eski fotoğraflar.","memoryDate":"2024-06-02","category":"FAMILY","emotion":"NOSTALGIC","location":{"latitude":40.1885,"longitude":29.0610}}'
memory "$A_TOKEN" 6d0a1f3e-0001-4a00-8a00-00000000a003 \
  '{"title":"Mezuniyet töreni","description":"Kepler havaya atıldı, kimse kendi kepini bulamadı.","memoryDate":"2023-06-30","category":"SCHOOL","emotion":"HAPPY"}'

echo "B hesabı"
login "$B_EMAIL" "$B_PASSWORD"; B_TOKEN=$TOKEN
memory "$B_TOKEN" 6d0a1f3e-0001-4a00-8a00-00000000b001 \
  '{"title":"Moda sahilinde gün batımı","description":"Simit, martılar ve uzun bir sohbet.","memoryDate":"2025-10-05","category":"FRIENDS","emotion":"PEACEFUL","location":{"latitude":40.9819,"longitude":29.0247}}'
memory "$B_TOKEN" 6d0a1f3e-0001-4a00-8a00-00000000b002 \
  '{"title":"İlk kendi yaptığım ekmek","description":"Biraz yanık ama gururluyum.","memoryDate":"2025-01-19","category":"DAILY_LIFE","emotion":"HAPPY"}'

echo "Hesap ayrımı kontrolü"
request GET /api/v1/memories "" "$A_TOKEN"
[ "$STATUS" = 200 ] || fail "A listesi alınamadı ($STATUS)."
A_LIST=$BODY
request GET /api/v1/memories "" "$B_TOKEN"
[ "$STATUS" = 200 ] || fail "B listesi alınamadı ($STATUS)."
B_LIST=$BODY
case "$A_LIST" in *"Moda sahilinde"*) fail "A listesinde B'nin anısı görünüyor." ;; esac
case "$B_LIST" in *"Kapadokya"*) fail "B listesinde A'nın anısı görünüyor." ;; esac
echo "  Listeler ayrı."
# A'nın bir anısının kimliği (ilk demo anısı silinmişse listedeki ilk anı).
if [ -z "$A_MEMORY" ]; then BODY=$A_LIST; A_MEMORY=$(field id); fi
[ -n "$A_MEMORY" ] || fail "A hesabında anı kalmamış; ayrım kimlikle denenemedi."
request GET "/api/v1/memories/$A_MEMORY" "" "$B_TOKEN"
[ "$STATUS" = 404 ] || fail "B, A'nın anısının detayını açabildi ($STATUS)."
request GET "/api/v1/memories/$A_MEMORY/photos" "" "$B_TOKEN"
[ "$STATUS" = 404 ] || fail "B, A'nın anısının fotoğraflarına ulaşabildi ($STATUS)."
echo "  B, A'nın anısının detayına ve fotoğraflarına kimliğiyle ulaşamıyor (404)."

# Script'in açtığı oturumları kapat; token terminalde kalmasın.
request POST /api/v1/auth/logout "" "$A_TOKEN"
request POST /api/v1/auth/logout "" "$B_TOKEN"
echo "Tamam. Uygulamada $A_EMAIL ve $B_EMAIL ile giriş yapılabilir."
