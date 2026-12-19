@echo off
setlocal
for %%i in ("%~dp0.") do set "MAVEN_PROJECTBASEDIR=%%~fi"
set "WRAPPER_JAR=%MAVEN_PROJECTBASEDIR%\.mvn\wrapper\maven-wrapper.jar"
if not exist "%WRAPPER_JAR%" (
  echo Maven Wrapper JAR is missing. Downloading from Maven Central...
  powershell -NoProfile -ExecutionPolicy Bypass -Command "$ErrorActionPreference='Stop'; Invoke-WebRequest -Uri 'https://repo.maven.apache.org/maven2/org/apache/maven/wrapper/maven-wrapper/3.3.4/maven-wrapper-3.3.4.jar' -OutFile '%WRAPPER_JAR%'"
  if errorlevel 1 exit /b %errorlevel%
)
if not defined JAVA_HOME (
  echo JAVA_HOME must point to a Java 21+ installation.
  exit /b 1
)
for %%i in ("%JAVA_HOME%\bin\java.exe") do set "JAVA_EXE=%%~fi"
"%JAVA_EXE%" "-Dmaven.multiModuleProjectDirectory=%MAVEN_PROJECTBASEDIR%" -classpath "%WRAPPER_JAR%" org.apache.maven.wrapper.MavenWrapperMain %*
set "WRAPPER_EXIT_CODE=%ERRORLEVEL%"
endlocal & exit /b %WRAPPER_EXIT_CODE%
