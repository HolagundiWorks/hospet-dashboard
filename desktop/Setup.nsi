; The installer of ARLU Receive, for the current Windows user only, so it needs no administrator.
; Built by Build-Receive.ps1, which passes FILES (the built app and the pictures) and VERSION.
Unicode true
ManifestDPIAware true
SetCompressor /SOLID lzma
RequestExecutionLevel user

!define APP "ARLU Receive"
!define KEY "Software\Microsoft\Windows\CurrentVersion\Uninstall\${APP}"

Name "${APP}"
OutFile "${FILES}\ARLU Receive Setup.exe"
InstallDir "$LOCALAPPDATA\Programs\${APP}"
BrandingText " "
SetFont "Segoe UI" 9
VIProductVersion "${VERSION}.0"
VIAddVersionKey "ProductName" "${APP}"
VIAddVersionKey "FileDescription" "${APP} Setup"
VIAddVersionKey "CompanyName" "HolagundiWorks"
VIAddVersionKey "LegalCopyright" "HolagundiWorks"
VIAddVersionKey "FileVersion" "${VERSION}"
VIAddVersionKey "ProductVersion" "${VERSION}"

!include MUI2.nsh
!include LogicLib.nsh

!define MUI_ICON "arlu.ico"
!define MUI_UNICON "arlu.ico"
!define MUI_BGCOLOR "161616"
!define MUI_TEXTCOLOR "F4F4F4"
!define MUI_HEADERIMAGE
!define MUI_HEADERIMAGE_RIGHT
!define MUI_HEADERIMAGE_BITMAP "${FILES}\header.bmp"
!define MUI_HEADERIMAGE_UNBITMAP "${FILES}\header.bmp"
!define MUI_WELCOMEFINISHPAGE_BITMAP "${FILES}\side.bmp"
!define MUI_INSTFILESPAGE_COLORS "F4F4F4 262626"
!define MUI_CUSTOMFUNCTION_GUIINIT Dark
!define MUI_CUSTOMFUNCTION_UNGUIINIT un.Dark

!define MUI_WELCOMEPAGE_TITLE "Install ${APP}"
!define MUI_WELCOMEPAGE_TEXT "Receives PDFs and backups from ARLU, The Architect's Launcher, on your phone over Wi-Fi.$\r$\n$\r$\nIt installs for your Windows account only and needs no administrator.$\r$\n$\r$\nWhen it first opens, Windows Firewall asks about it. Choose Allow, or your phone cannot find this PC."
!insertmacro MUI_PAGE_WELCOME
!define MUI_PAGE_CUSTOMFUNCTION_SHOW DarkPage
!insertmacro MUI_PAGE_INSTFILES
!define MUI_FINISHPAGE_TITLE "${APP} is installed"
!define MUI_FINISHPAGE_TEXT "On your phone, save a PDF or a backup in ARLU and tap Send to PC."
!define MUI_FINISHPAGE_RUN "$INSTDIR\${APP}.exe"
!define MUI_FINISHPAGE_RUN_TEXT "Open ${APP}"
!define MUI_FINISHPAGE_SHOWREADME
!define MUI_FINISHPAGE_SHOWREADME_TEXT "Add a shortcut to the desktop"
!define MUI_FINISHPAGE_SHOWREADME_NOTCHECKED
!define MUI_FINISHPAGE_SHOWREADME_FUNCTION DesktopShortcut
!define MUI_PAGE_CUSTOMFUNCTION_SHOW DarkFinish
!insertmacro MUI_PAGE_FINISH

!define MUI_PAGE_CUSTOMFUNCTION_SHOW un.DarkConfirm
!insertmacro MUI_UNPAGE_CONFIRM
!define MUI_PAGE_CUSTOMFUNCTION_SHOW un.DarkPage
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_LANGUAGE "English"

; Windows draws title bar, buttons and scroll bars dark when asked to; older versions ignore this.
!macro DARK un
Function ${un}Dark
  System::Call 'uxtheme::#135(i 2)'
  System::Call 'dwmapi::DwmSetWindowAttribute(p $HWNDPARENT, i 20, *i 1, i 4)'
  SetCtlColors $HWNDPARENT F4F4F4 161616
  Push $0
  Push $1
  ${For} $1 1 3
    GetDlgItem $0 $HWNDPARENT $1
    System::Call 'uxtheme::SetWindowTheme(p r0, w "DarkMode_Explorer", p 0)'
  ${Next}
  ; The light lines above the buttons and under the header are drawn by Windows and cannot be coloured. Each page
  ; shows them again, so they are shrunk to nothing rather than hidden.
  Push 1035
  Push 1036
  Push 1045
  Push 1256
  Push 1028
  ${For} $1 1 5
    Exch $0
    GetDlgItem $0 $HWNDPARENT $0
    System::Call "user32::SetWindowPos(p r0, p 0, i 0, i 0, i 0, i 0, i 0x14)"
    Pop $0
  ${Next}
  Pop $1
  Pop $0
FunctionEnd
Function ${un}DarkPage
  Push $0
  Push $1
  FindWindow $0 "#32770" "" $HWNDPARENT
  SetCtlColors $0 F4F4F4 161616
  GetDlgItem $1 $0 1006
  SetCtlColors $1 F4F4F4 161616
  GetDlgItem $1 $0 1027
  System::Call 'uxtheme::SetWindowTheme(p r1, w "DarkMode_Explorer", p 0)'
  GetDlgItem $1 $0 1016
  System::Call 'uxtheme::SetWindowTheme(p r1, w "DarkMode_Explorer", p 0)'
  ; The progress bar only takes colours without its theme.
  GetDlgItem $1 $0 1004
  System::Call 'uxtheme::SetWindowTheme(p r1, w " ", w " ")'
  SendMessage $1 0x409 0 0xFFA978
  SendMessage $1 0x2001 0 0x525252
  Pop $1
  Pop $0
FunctionEnd

; Waits until the app is closed: Windows cannot replace a program that is running.
Function ${un}CloseApp
  Push $0
  Push $1
  again:
  System::Call 'kernel32::OpenMutexW(i 0x100000, i 0, w "${APP}") p .r0'
  ${If} $0 P<> 0
    System::Call 'kernel32::CloseHandle(p r0)'
    IfSilent 0 +3
      SetErrorLevel 2
      Abort
    MessageBox MB_OKCANCEL|MB_ICONINFORMATION "${APP} is open. Choose OK to close it and continue. A file that is arriving now would be lost." IDOK close
      Abort
    close:
    FindWindow $1 "" "${APP}"
    SendMessage $1 0x10 0 0 /TIMEOUT=3000
    Sleep 1000
    Goto again
  ${EndIf}
  Pop $1
  Pop $0
FunctionEnd
!macroend
!insertmacro DARK ""
!insertmacro DARK "un."

Function un.DarkConfirm
  Push $0
  Push $1
  Push $2
  FindWindow $0 "#32770" "" $HWNDPARENT
  SetCtlColors $0 F4F4F4 161616
  ${For} $2 1000 1050
    GetDlgItem $1 $0 $2
    ${If} $1 P<> 0
      SetCtlColors $1 F4F4F4 161616
    ${EndIf}
  ${Next}
  Pop $2
  Pop $1
  Pop $0
FunctionEnd

Function DarkFinish
  ; A themed check box ignores its text colour, which would leave black on dark.
  System::Call 'uxtheme::SetWindowTheme(p $mui.FinishPage.Run, w " ", w " ")'
  System::Call 'uxtheme::SetWindowTheme(p $mui.FinishPage.ShowReadme, w " ", w " ")'
  SetCtlColors $mui.FinishPage.Run F4F4F4 161616
  SetCtlColors $mui.FinishPage.ShowReadme F4F4F4 161616
FunctionEnd

Function DesktopShortcut
  CreateShortcut "$DESKTOP\${APP}.lnk" "$INSTDIR\${APP}.exe"
FunctionEnd

Function .onInit
  ReadRegDWORD $0 HKLM "SOFTWARE\Microsoft\NET Framework Setup\NDP\v4\Full" "Release"
  ${If} $0 < 461808
    MessageBox MB_OK|MB_ICONSTOP "${APP} needs Windows 10 version 1803 or later." /SD IDOK
    Abort
  ${EndIf}
FunctionEnd

Section
  Call CloseApp
  SetOutPath "$INSTDIR"
  File "${FILES}\${APP}.exe"
  File "${FILES}\IBMPlexSans.ttf"
  File "..\assets\IBMPlexSans-LICENSE.txt"
  CreateShortcut "$SMPROGRAMS\${APP}.lnk" "$INSTDIR\${APP}.exe" "" "" "" "" "" "Receives files from ARLU on your phone"
  WriteUninstaller "$INSTDIR\Uninstall.exe"
  WriteRegStr HKCU "${KEY}" "DisplayName" "${APP}"
  WriteRegStr HKCU "${KEY}" "DisplayVersion" "${VERSION}"
  WriteRegStr HKCU "${KEY}" "Publisher" "HolagundiWorks"
  WriteRegStr HKCU "${KEY}" "DisplayIcon" "$INSTDIR\${APP}.exe"
  WriteRegStr HKCU "${KEY}" "InstallLocation" "$INSTDIR"
  WriteRegStr HKCU "${KEY}" "UninstallString" '"$INSTDIR\Uninstall.exe"'
  WriteRegStr HKCU "${KEY}" "QuietUninstallString" '"$INSTDIR\Uninstall.exe" /S'
  WriteRegDWORD HKCU "${KEY}" "EstimatedSize" 4000
  WriteRegDWORD HKCU "${KEY}" "NoModify" 1
  WriteRegDWORD HKCU "${KEY}" "NoRepair" 1
SectionEnd

; Received files are the user's and stay in Downloads.
Section "Uninstall"
  Call un.CloseApp
  Delete "$INSTDIR\${APP}.exe"
  Delete "$INSTDIR\IBMPlexSans.ttf"
  Delete "$INSTDIR\IBMPlexSans-LICENSE.txt"
  Delete "$INSTDIR\GoogleSansFlex.ttf"
  Delete "$INSTDIR\GoogleSansFlex-LICENSE.txt"
  Delete "$INSTDIR\Uninstall.exe"
  RMDir "$INSTDIR"
  Delete "$LOCALAPPDATA\${APP}\identity.bin"
  RMDir "$LOCALAPPDATA\${APP}"
  Delete "$SMPROGRAMS\${APP}.lnk"
  Delete "$DESKTOP\${APP}.lnk"
  DeleteRegKey HKCU "${KEY}"
SectionEnd
