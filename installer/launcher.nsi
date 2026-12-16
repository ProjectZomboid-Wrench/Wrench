; Steam expands %command% to its original game command. Change PATH for this process tree only.
Unicode true
RequestExecutionLevel user
SilentInstall silent
OutFile "WrenchLaunch.exe"
!include FileFunc.nsh
Section
  SetOutPath "$EXEDIR\.."
  ReadEnvStr $0 PATH
  System::Call 'kernel32::SetEnvironmentVariableW(w "PATH", w "$OUTDIR\jre64\bin;$OUTDIR\jre64\bin\server;$0") i.r1'
  StrCmp $1 0 failed
  ${GetParameters} $2
  StrCmp $2 "" standalone
  ExecWait '$2'
  IfErrors failed
  Quit
standalone:
  ExecWait '"$OUTDIR\ProjectZomboid64.exe" -javaagent:wrench/wrench-bootstrap.jar --'
  IfErrors failed
  Quit
failed:
  MessageBox MB_ICONSTOP "Wrench could not start Project Zomboid."
SectionEnd
