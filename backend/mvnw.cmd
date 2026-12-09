@REM Maven Wrapper startup batch script (Windows)
@echo off
setlocal

set BASEDIR=%~dp0
set WRAPPER_JAR=%BASEDIR%.mvn\wrapper\maven-wrapper.jar

if not exist "%WRAPPER_JAR%" (
  echo maven-wrapper.jar not found
  exit /b 1
)

java -classpath "%WRAPPER_JAR%" ^
  "-Dmaven.multiModuleProjectDirectory=%BASEDIR%" ^
  org.apache.maven.wrapper.MavenWrapperMain %*

endlocal
