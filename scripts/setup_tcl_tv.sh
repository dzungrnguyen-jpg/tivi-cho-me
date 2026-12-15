#!/usr/bin/env bash
set -euo pipefail

echo "============================================================"
echo "  CAI DAT TU DONG TIVI CUA ME (vn.tivichome.helper) CHO TV TCL"
echo "============================================================"
echo ""

TV_IP="${1:-}"
APK_PATH="${2:-}"

if [[ -z "$TV_IP" ]]; then
  read -r -p "Nhap dia chi IP cua TV TCL (vi du 192.168.1.55): " TV_IP
fi

if [[ -z "$TV_IP" ]]; then
  echo "[LOI] Ban chua nhap dia chi IP cua TV TCL!"
  exit 1
fi

if [[ -z "$APK_PATH" ]]; then
  if [[ -f "tv-launcher/build/outputs/apk/debug/tv-launcher-debug.apk" ]]; then
    APK_PATH="tv-launcher/build/outputs/apk/debug/tv-launcher-debug.apk"
  elif [[ -f "../tv-launcher/build/outputs/apk/debug/tv-launcher-debug.apk" ]]; then
    APK_PATH="../tv-launcher/build/outputs/apk/debug/tv-launcher-debug.apk"
  elif [[ -f "FptTvHelper.apk" ]]; then
    APK_PATH="FptTvHelper.apk"
  else
    echo "[LOI] Khong tim thay file APK!"
    echo "Hay truyen duong dan APK lam tham so thu 2:"
    echo "  ./scripts/setup_tcl_tv.sh 192.168.1.55 path/to/tv-launcher-debug.apk"
    exit 1
  fi
fi

PKG="vn.tivichome.helper"
A11Y_SVC="vn.tivichome.helper/vn.tivichome.helper.FptAccessibilityService"
HOME_ACT="vn.tivichome.helper/.MainActivity"
TARGET="${TV_IP}:5555"

echo "[1/7] Ket noi ADB toi TV TCL (${TARGET})..."
adb connect "${TARGET}"

echo ""
echo "[2/7] Cai dat APK (${APK_PATH})..."
adb -s "${TARGET}" install -r "${APK_PATH}"

echo ""
echo "[3/7] Cap quyen ACCESS_RESTRICTED_SETTINGS (Android TV 12/13/14)..."
adb -s "${TARGET}" shell appops set "${PKG}" ACCESS_RESTRICTED_SETTINGS allow
sleep 1

echo ""
echo "[4/7] Bat Accessibility Service (${A11Y_SVC})..."
adb -s "${TARGET}" shell settings put secure enabled_accessibility_services "${A11Y_SVC}"
adb -s "${TARGET}" shell settings put secure accessibility_enabled 1
sleep 1
# Lap lai 1 lan de dam bao Google TV TCL luu chac chan sau khi mo ACCESS_RESTRICTED_SETTINGS
adb -s "${TARGET}" shell appops set "${PKG}" ACCESS_RESTRICTED_SETTINGS allow
adb -s "${TARGET}" shell settings put secure enabled_accessibility_services "${A11Y_SVC}"
adb -s "${TARGET}" shell settings put secure accessibility_enabled 1

echo ""
echo "[5/7] Them vao danh sach bo qua toi uu hoa pin (Doze Whitelist)..."
adb -s "${TARGET}" shell dumpsys deviceidle whitelist "+${PKG}"

echo ""
echo "[6/7] Cap quyen hien thi tren ung dung khac (SYSTEM_ALERT_WINDOW)..."
adb -s "${TARGET}" shell appops set "${PKG}" SYSTEM_ALERT_WINDOW allow

echo ""
echo "[7/7] Dat ${HOME_ACT} lam Home Launcher mac dinh..."
adb -s "${TARGET}" shell cmd package set-home-activity "${HOME_ACT}" || true

echo ""
echo "============================================================"
echo "  KIEM TRA LAI TRANG THAI QUYEN TREN TV TCL"
echo "============================================================"
echo "- enabled_accessibility_services:"
adb -s "${TARGET}" shell settings get secure enabled_accessibility_services
echo "- accessibility_enabled:"
adb -s "${TARGET}" shell settings get secure accessibility_enabled
echo "- SYSTEM_ALERT_WINDOW:"
adb -s "${TARGET}" shell appops get "${PKG}" SYSTEM_ALERT_WINDOW
echo "- ACCESS_RESTRICTED_SETTINGS:"
adb -s "${TARGET}" shell appops get "${PKG}" ACCESS_RESTRICTED_SETTINGS

echo ""
echo "Khoi chay Tivi Cua Me ngay tren TV TCL..."
adb -s "${TARGET}" shell am start -n "${HOME_ACT}"

echo ""
echo "[HOAN TAT] TV TCL da san sang!"
