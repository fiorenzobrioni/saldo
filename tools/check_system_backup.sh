#!/usr/bin/env bash
# The copy of Saldo inside Android's own backup (ADR 68), tried for real on an emulator: the phone
# is backed up with the system's local transport, Saldo is uninstalled and installed again, and
# what comes back is looked at. Usage: tools/check_system_backup.sh path/to/app-debug.apk
#
# Run by hand or from the "Instrumented tests" workflow (suite: system-backup). It needs a debug
# build (run-as) and wipes the app's data on the device it runs on.
set -euo pipefail

APK=${1:?the debug APK}
PKG=com.callbackdev.saldo.debug
TRANSPORT=com.android.localtransport/.LocalTransport
COPY=files/system_backup/saldo-backup.json.gz
WORK=$(mktemp -d)

fail() { echo "FAILED: $1" >&2; exit 1; }
ok() { echo "ok: $1"; }
in_app() { adb shell run-as "$PKG" "$@"; }
exists() { in_app ls "$1" >/dev/null 2>&1; }

# Android backs up only an app that has been opened since it was installed, as a user's has.
open_app() {
    adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
    sleep 5
}

# A backup with one account, as the app writes it, and two files that must never leave the phone.
seed() {
    python3 - "$WORK/copy.gz" <<'PY'
import gzip, json, sys
account = {"id": 1, "name": "Old phone", "type": "CHECKING", "currency": "EUR", "initialBalanceMinor": 1000}
file = {"format": "saldo-backup", "version": 1, "exportedAtEpochMilli": 1798189200000, "data": {"accounts": [account]}}
gzip.open(sys.argv[1], "wt").write(json.dumps(file))
PY
    adb push "$WORK/copy.gz" /data/local/tmp/copy.gz >/dev/null
    in_app mkdir -p files/system_backup databases
    adb shell "cat /data/local/tmp/copy.gz | run-as $PKG sh -c 'cat > $COPY'"
    adb shell "echo secret | run-as $PKG sh -c 'cat > files/secret.txt'"
    adb shell "echo secret | run-as $PKG sh -c 'cat > databases/secret.db'"
}

# $1: whether the transport says it encrypts.
backup_and_reinstall() {
    open_app
    adb shell input keyevent KEYCODE_HOME
    adb shell settings put secure backup_local_transport_parameters "is_encrypted=$1"
    adb shell bmgr backupnow --monitor-verbose "$PKG" 2>&1 | tee "$WORK/backup.log"
    # A backup that was refused proves nothing about what it would have taken.
    grep -q "not allowed\|Unable to run" "$WORK/backup.log" && fail "Android refused to back the app up"
    adb uninstall "$PKG" >/dev/null
    adb install "$APK" >/dev/null
}

adb shell settings put secure user_setup_complete 1
adb shell bmgr enable true
# The backup service starts well after the boot is over.
for _ in $(seq 1 30); do
    adb shell bmgr list transports 2>/dev/null | grep -q "$TRANSPORT" && break
    sleep 2
done
adb shell bmgr transport "$TRANSPORT" | tee "$WORK/transport.log"
grep -q "Selected transport" "$WORK/transport.log" || fail "the local transport is not there"
adb shell bmgr init "$TRANSPORT" || true
adb uninstall "$PKG" >/dev/null 2>&1 || true

echo "== without encryption nothing leaves"
adb install "$APK" >/dev/null
adb shell bmgr wipe "$TRANSPORT" "$PKG" || true
seed
backup_and_reinstall false
exists "$COPY" && fail "the copy went to the cloud unencrypted"
ok "no copy without encryption"

echo "== with encryption only the copy comes back"
seed
backup_and_reinstall true
grep "Package $PKG" "$WORK/backup.log" | grep -q "Success" || fail "the backup did not succeed"
exists "$COPY" || fail "the copy did not come back"
adb exec-out run-as "$PKG" cat "$COPY" >"$WORK/back.gz"
cmp "$WORK/copy.gz" "$WORK/back.gz" || fail "the copy came back changed"
ok "the copy came back whole"
exists files/secret.txt && fail "another file came back"
exists databases/secret.db && fail "a database came back"
ok "nothing else came back"

echo "== the app offers it at the first start"
open_app
for _ in $(seq 1 15); do
    sleep 2
    adb shell uiautomator dump /sdcard/window.xml >/dev/null 2>&1 || continue
    adb shell cat /sdcard/window.xml >"$WORK/window.xml"
    grep -q "Welcome back!" "$WORK/window.xml" && break
done
grep -q "Welcome back!" "$WORK/window.xml" || fail "the first start did not offer the copy"
ok "the first start offers the copy"

echo "== turned off, the empty copy replaces it"
adb shell "run-as $PKG sh -c ': > $COPY'"
backup_and_reinstall true
[ "$(in_app stat -c %s "$COPY" 2>/dev/null | tr -d '\r' || echo 0)" = "0" ] || fail "the old copy is still there"
ok "the old copy is gone"
