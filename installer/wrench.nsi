Unicode true
RequestExecutionLevel user
Name "Wrench for Project Zomboid"
OutFile "WrenchSetup.exe"
SetCompressor /SOLID lzma
!include LogicLib.nsh
!include x64.nsh
!include Sections.nsh
Var Steam
Var Mode
Page components
DirText "Select the folder containing jre64 and ProjectZomboid64.exe or StartServer64.bat."
Page directory
Page instfiles

Section "Game client" client
  StrCpy $Mode "client"
SectionEnd
Section /o "Dedicated server" server
  StrCpy $Mode "server"
SectionEnd
Section
  IfFileExists "$INSTDIR\jre64\bin\java.exe" +2
    Goto invalid
  ${If} $Mode == "server"
    IfFileExists "$INSTDIR\StartServer64.bat" +2
      Goto invalid
  ${Else}
    IfFileExists "$INSTDIR\ProjectZomboid64.exe" +2
      Goto invalid
  ${EndIf}
  SetOutPath "$INSTDIR\wrench"
  SetOverwrite off
  File "wrench-bootstrap.jar"
  SetOverwrite on
  InitPluginsDir
  File "/oname=$PLUGINSDIR\runtime.ps1" "runtime.ps1"
  SetOutPath "$INSTDIR"
  ${DisableX64FSRedirection}
  nsExec::ExecToLog '"$SYSDIR\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -NonInteractive -File "$PLUGINSDIR\runtime.ps1"'
  Pop $0
  ${EnableX64FSRedirection}
  StrCmp $0 0 +2
    Goto failed
  nsExec::ExecToLog '"$INSTDIR\jre64\bin\java.exe" -jar "wrench\wrench-bootstrap.jar" install'
  Pop $0
  StrCmp $0 0 +2
    Goto failed
  SetOutPath "$INSTDIR\wrench"
  ${If} $Mode == "server"
    File "start-wrench.cmd"
    MessageBox MB_OK "Launch the dedicated server with wrench\start-wrench.cmd."
  ${Else}
    File "WrenchLaunch.exe"
    StrCpy $1 '"$INSTDIR\wrench\WrenchLaunch.exe" %command% -javaagent:wrench/wrench-bootstrap.jar --'
    MessageBox MB_YESNO|MB_DEFBUTTON2 'Exit Steam first. Back up and adjust Project Zomboid launch options? $\r$\n$1' IDNO manual
    nsExec::ExecToLog '"$INSTDIR\jre64\bin\java.exe" -cp "wrench-bootstrap.jar" io.pznet.wrench.boot.SteamOptions "$Steam" launcher'
    Pop $0
    StrCmp $0 0 done
manual:
    MessageBox MB_OK 'Set Steam launch options manually to $\r$\n$1'
  ${EndIf}
  Goto done
invalid:
  MessageBox MB_ICONSTOP "Select the game or server directory for the chosen mode."
  Abort
failed:
  MessageBox MB_ICONSTOP "Installation failed. Check the installer details log."
  Abort
done:
SectionEnd

Function .onInit
  ${IfNot} ${RunningX64}
    Abort
  ${EndIf}
  ReadRegStr $Steam HKCU "Software\Valve\Steam" "SteamPath"
  StrCpy $INSTDIR "$Steam\steamapps\common\ProjectZomboid"
  StrCpy $Mode "client"
FunctionEnd

Function .onSelChange
  ${If} $Mode == "client"
    !insertmacro UnselectSection ${client}
    !insertmacro SelectSection ${server}
    StrCpy $Mode "server"
    StrCpy $INSTDIR "$Steam\steamapps\common\Project Zomboid Dedicated Server"
  ${Else}
    !insertmacro UnselectSection ${server}
    !insertmacro SelectSection ${client}
    StrCpy $Mode "client"
    StrCpy $INSTDIR "$Steam\steamapps\common\ProjectZomboid"
  ${EndIf}
FunctionEnd
