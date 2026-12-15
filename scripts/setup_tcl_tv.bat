@echo off
chcp 65001 >nul
setlocal enabledelayedexpansion

echo ============================================================
echo   CAI DAT TU DONG TIVI CUA ME (vn.tivichome.helper) CHO TV TCL
echo ============================================================
echo.

set "TV_IP=%~1"
set "APK_PATH=%~2"

if "%TV_IP%"=="" (
    set /p "TV_IP=Nhap dia chi IP cua TV TCL, vi du 192.168.100.159: "
)

if "%TV_IP%"=="" (
    echo [LOI] Ban chua nhap dia chi IP cua TV TCL!
    exit /b 1
)

if "%APK_PATH%"=="" (
    if exist "tv-launcher\build\outputs\apk\debug\tv-launcher-debug.apk" (
        set "APK_PATH=tv-launcher\build\outputs\apk\debug\tv-launcher-debug.apk"
    ) else if exist "..\tv-launcher\build\outputs\apk\debug\tv-launcher-debug.apk" (
        set "APK_PATH=..\tv-launcher\build\outputs\apk\debug\tv-launcher-debug.apk"
    ) else if exist "FptTvHelper.apk" (
        set "APK_PATH=FptTvHelper.apk"
    ) else (
        echo [LOI] Khong tim thay file APK!
        echo Hay truyen duong dan APK lam tham so thu 2:
        echo   scripts\setup_tcl_tv.bat 192.168.1.55 path\to\tv-launcher-debug.apk
        exit /b 1
    )
)

set "PKG=vn.tivichome.helper"
set "A11Y_SVC=vn.tivichome.helper/vn.tivichome.helper.FptAccessibilityService"
set "HOME_ACT=vn.tivichome.helper/.MainActivity"

set "ADB_BIN=adb"
if exist "%~dp0platform-tools\adb.exe" (
    set "ADB_BIN=%~dp0platform-tools\adb.exe"
)

echo [1/7] Ket noi ADB toi TV TCL (%TV_IP%:5555)...
"%ADB_BIN%" connect %TV_IP%:5555
if errorlevel 1 (
    echo [LOI] Khong the ket noi ADB toi %TV_IP%:5555. Hay bat USB Debugging / Network Debugging tren TV TCL.
    exit /b 1
)

echo.
echo [2/7] Cai dat APK (%APK_PATH%)...
"%ADB_BIN%" -s %TV_IP%:5555 install -r "%APK_PATH%"
if errorlevel 1 (
    echo [THONG BAO] Phat hien ban cu khac chu ky debug keystore - dang go ban cu %PKG% va cai moi...
    "%ADB_BIN%" -s %TV_IP%:5555 uninstall %PKG%
    "%ADB_BIN%" -s %TV_IP%:5555 install "%APK_PATH%"
    if errorlevel 1 (
        echo [LOI] Cai dat APK that bai!
        exit /b 1
    )
)

echo.
echo [3/7] Cap quyen ACCESS_RESTRICTED_SETTINGS (cho Android TV 12/13/14)...
"%ADB_BIN%" -s %TV_IP%:5555 shell appops set %PKG% ACCESS_RESTRICTED_SETTINGS allow
timeout /t 1 /nobreak >nul

echo.
echo [4/7] Bat Accessibility Service (%A11Y_SVC%)...
"%ADB_BIN%" -s %TV_IP%:5555 shell settings put secure enabled_accessibility_services %A11Y_SVC%
"%ADB_BIN%" -s %TV_IP%:5555 shell settings put secure accessibility_enabled 1
timeout /t 1 /nobreak >nul
rem Lap lai 1 lan de dam bao Google TV TCL luu chac chan sau khi mo ACCESS_RESTRICTED_SETTINGS
"%ADB_BIN%" -s %TV_IP%:5555 shell appops set %PKG% ACCESS_RESTRICTED_SETTINGS allow
"%ADB_BIN%" -s %TV_IP%:5555 shell settings put secure enabled_accessibility_services %A11Y_SVC%
"%ADB_BIN%" -s %TV_IP%:5555 shell settings put secure accessibility_enabled 1

echo.
echo [5/7] Them vao danh sach bo qua toi uu hoa pin (Doze Whitelist)...
"%ADB_BIN%" -s %TV_IP%:5555 shell dumpsys deviceidle whitelist +%PKG%

echo.
echo [6/7] Cap quyen hien thi tren ung dung khac (SYSTEM_ALERT_WINDOW)...
"%ADB_BIN%" -s %TV_IP%:5555 shell appops set %PKG% SYSTEM_ALERT_WINDOW allow

echo.
echo [7/7] Dat %HOME_ACT% lam Home Launcher mac dinh...
"%ADB_BIN%" -s %TV_IP%:5555 shell cmd package set-home-activity %HOME_ACT%

echo.
echo ============================================================
echo   KIEM TRA LAI TRANG THAI QUYEN TREN TV TCL
echo ============================================================
echo - enabled_accessibility_services:
"%ADB_BIN%" -s %TV_IP%:5555 shell settings get secure enabled_accessibility_services
echo - accessibility_enabled:
"%ADB_BIN%" -s %TV_IP%:5555 shell settings get secure accessibility_enabled
echo - SYSTEM_ALERT_WINDOW:
"%ADB_BIN%" -s %TV_IP%:5555 shell appops get %PKG% SYSTEM_ALERT_WINDOW
echo - ACCESS_RESTRICTED_SETTINGS:
"%ADB_BIN%" -s %TV_IP%:5555 shell appops get %PKG% ACCESS_RESTRICTED_SETTINGS

echo.
echo Khoi chay Tivi Cua Me ngay tren TV TCL...
"%ADB_BIN%" -s %TV_IP%:5555 shell am start -n %HOME_ACT%

echo.
echo [HOAN TAT] TV TCL da san sang!
endlocal
