#!/usr/bin/env sh
# ML-32: yerel geliştirme için bir sertifika otoritesi (CA) ve backend sertifikası üretir.
#
# Kullanım (backend klasöründen):  sh scripts/yerel-tls.sh [telefonun bağlanacağı yerel IP ...]
#   örnek:                          sh scripts/yerel-tls.sh 192.168.1.34
#
# Dosyalar Git dışındaki storage/tls klasörüne yazılır; hiçbiri repoya girmez:
#   ca.crt      cihaza (emülatör/telefon) "CA sertifikası" olarak kurulur
#   ca.key      yalnız yeni sertifika imzalamak içindir; kimseyle paylaşılmaz
#   server.crt  backend sertifikası (+ CA), server.key backend'in özel anahtarı
# Sertifika localhost, 127.0.0.1 ve emülatörün bilgisayara ulaştığı 10.0.2.2 adresleri ile
# verilen IP'ler için geçerlidir; başka bir adresle bağlanan istemci bağlantıyı reddeder.
set -eu
export MSYS_NO_PATHCONV=1 # Git Bash'in "/CN=..." değerini dosya yoluna çevirmesini engeller

DIR=storage/tls
mkdir -p "$DIR"
umask 077

SAN="DNS:localhost,IP:127.0.0.1,IP:10.0.2.2"
for ip in "$@"; do SAN="$SAN,IP:$ip"; done

if [ ! -f "$DIR/ca.key" ]; then
    openssl req -x509 -newkey ec -pkeyopt ec_paramgen_curve:P-256 -nodes -days 825 \
        -subj "/CN=Memory Lane yerel CA" \
        -addext "basicConstraints=critical,CA:TRUE,pathlen:0" \
        -addext "keyUsage=critical,keyCertSign,cRLSign" \
        -keyout "$DIR/ca.key" -out "$DIR/ca.crt"
    echo "Yeni CA üretildi: $DIR/ca.crt"
else
    echo "Var olan CA kullanılıyor: $DIR/ca.crt"
fi

openssl req -newkey ec -pkeyopt ec_paramgen_curve:P-256 -nodes \
    -subj "/CN=Memory Lane backend" -keyout "$DIR/server.key" -out "$DIR/server.csr"
cat > "$DIR/server.ext" <<EOF
basicConstraints=critical,CA:FALSE
keyUsage=critical,digitalSignature
extendedKeyUsage=serverAuth
subjectAltName=$SAN
EOF
openssl x509 -req -in "$DIR/server.csr" -CA "$DIR/ca.crt" -CAkey "$DIR/ca.key" -CAcreateserial \
    -days 397 -extfile "$DIR/server.ext" -out "$DIR/server-only.crt"
cat "$DIR/server-only.crt" "$DIR/ca.crt" > "$DIR/server.crt"
rm -f "$DIR/server.csr" "$DIR/server.ext" "$DIR/server-only.crt"

echo "Backend sertifikası üretildi ($SAN)."
echo
echo "backend/.env dosyasına ekleyin (HTTPS 8443'te):"
echo "  SERVER_PORT=8443"
echo "  server.ssl.bundle=memorylane"
echo "  spring.ssl.bundle.pem.memorylane.keystore.certificate=file:$DIR/server.crt"
echo "  spring.ssl.bundle.pem.memorylane.keystore.private-key=file:$DIR/server.key"
