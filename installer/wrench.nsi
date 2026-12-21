Unicode true
RequestExecutionLevel user
Name "Wrench ${BUNDLED_LOADER} for Project Zomboid"
OutFile "WrenchSetup.exe"
SetCompressor /SOLID lzma
!include LogicLib.nsh
!include x64.nsh
!include Sections.nsh
!include StrFunc.nsh
${Using:StrFunc} StrRep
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
  File "LICENSE"
  File "SOURCE.txt"
  SetOverwrite off
  File "wrench-bootstrap.jar"
  SetOverwrite on
  InitPluginsDir
  File "/oname=$PLUGINSDIR\runtime.ps1" "runtime.ps1"
  SetOutPath "$INSTDIR"
  ${DisableX64FSRedirection}
  nsExec::ExecToLog '"$SYSDIR\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -NonInteractive -ExecutionPolicy RemoteSigned -File "$PLUGINSDIR\runtime.ps1"'
  Pop $0
  ${EnableX64FSRedirection}
  StrCmp $0 0 +2
    Goto failed
  SetOutPath "$PLUGINSDIR\release"
  File "wrench.release"
  File "Wrench-${BUNDLED_LOADER}.zip"
  SetOutPath "$INSTDIR"
  nsExec::ExecToLog '"$INSTDIR\jre64\bin\java.exe" -jar "wrench\wrench-bootstrap.jar" install "$PLUGINSDIR\release"'
  Pop $0
  StrCmp $0 0 +2
    Goto failed
  SetOutPath "$INSTDIR\wrench"
  ${If} $Mode == "server"
    File "start-wrench.cmd"
    MessageBox MB_OK "Launch the dedicated server with wrench\start-wrench.cmd."
  ${Else}
    File "wrench-agent.dll"
    StrCpy $1 '-agentpath:wrench/wrench-agent.dll --'
    MessageBox MB_YESNO|MB_DEFBUTTON2 'Exit Steam first. Back up and add Wrench to Normal Launch? Existing ZombieBuddy options will be kept. $\r$\n$1' IDNO manual
    File "/oname=$PLUGINSDIR\options.jar" "wrench-bootstrap.jar"
    nsExec::ExecToLog '"$INSTDIR\jre64\bin\java.exe" -cp "$PLUGINSDIR\options.jar" io.pznet.wrench.boot.SteamOptions "$Steam" "$1"'
    Pop $0
    StrCmp $0 0 installed
manual:
    MessageBox MB_OK 'Check Steam and ProjectZomboid64.json for duplicates. Insert the agent before an existing -- or use $\r$\n$1'
installed:
    MessageBox MB_OK "Start Project Zomboid with Normal Launch. Check the main menu for the Wrench version and enable Wrench – .NET Mod Support in the Mods menu."
  ${EndIf}
  Goto done
invalid:
  MessageBox MB_ICONSTOP "Select the game or server directory for the chosen mode."
  Abort
failed:
  MessageBox MB_ICONSTOP "Installation failed. Check the details log. If signature verification failed, check that the installed bootstrap and installer use the same release key."
  Abort
done:
SectionEnd

Function .onInit
  ${IfNot} ${RunningX64}
    Abort
  ${EndIf}
  ReadRegStr $Steam HKCU "Software\Valve\Steam" "SteamPath"
  ; Steam can store forward slashes, which NSIS rejects on the directory page.
  ${StrRep} $Steam "$Steam" "/" "\"
  StrCpy $0 "$Steam" 1 -1
  ${If} $0 == "\"
    StrCpy $Steam "$Steam" -1
  ${EndIf}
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
