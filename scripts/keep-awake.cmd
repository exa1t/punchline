@echo off
rem Keeps the phone's screen on and bright while it is plugged in with USB debugging on.
rem   keep-awake.cmd        keep this window open (minimised is fine); close it to stop
rem   keep-awake.cmd off    back to normal: the screen sleeps even when plugged in
rem
rem Android's own "stay awake" setting stops the screen turning off but still dims it to almost
rem black. So every 15 seconds this also sends a key that does nothing, which counts as a touch.
rem It is skipped while the screen is off, so the power button still works.
setlocal

set "ADB=E:\Android\Sdk\platform-tools\adb.exe"
if not exist "%ADB%" set "ADB=adb"

if /i "%~1"=="off" (
    "%ADB%" -d shell settings put global stay_on_while_plugged_in 0 && echo Done. The screen uses its normal timeout again.
    exit /b
)

title Keep phone awake

:loop
echo %time:~0,5%  Waiting for the phone. It needs to be plugged in with USB debugging on.
"%ADB%" -d wait-for-usb-device
echo %time:~0,5%  Keeping the screen on. Close this window to stop.

:awake
rem 3 = stay awake on AC (1) or USB (2) power. This PC's port counts as AC on a Redmi Note 12.
rem The phone does the waiting, so unplugging it ends this step at once.
"%ADB%" -d shell "settings put global stay_on_while_plugged_in 3; dumpsys power | grep -q mWakefulness=Awake && input keyevent 0; sleep 15" >nul 2>&1
if errorlevel 1 goto loop
goto awake
