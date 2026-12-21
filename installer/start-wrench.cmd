@echo off
setlocal
cd /d "%~dp0.."
set "PATH=%CD%\jre64\bin;%CD%\jre64\bin\server;%PATH%"
set "JDK_JAVA_OPTIONS=-javaagent:wrench/wrench-bootstrap.jar=server %JDK_JAVA_OPTIONS%"
call StartServer64.bat %*
