#!/bin/bash
# keys.sh: makes the keys once. app.jks signs the launcher, ota.pem signs updates; lose them and a box can be renewed only from a USB stick.
set -eu; umask 077
. "$(dirname "$0")/../env.sh"; mkdir -p "$K"
[ -f "$K/app.jks" ] || { openssl rand -hex 24 > "$K/app.pass"
  keytool -genkeypair -keystore "$K/app.jks" -storepass:file "$K/app.pass" -alias app -keyalg EC -groupname secp256r1 -validity 10000 -dname CN=tvbox 2>/dev/null; }
[ -f "$K/ota.pem" ] || openssl ecparam -name prime256v1 -genkey -noout -out "$K/ota.pem"
openssl pkey -in "$K/ota.pem" -pubout -outform DER -out "$K/ota.pub"
ls -l "$K"
