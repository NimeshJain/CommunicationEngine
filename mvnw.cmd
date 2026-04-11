@ECHO OFF
SETLOCAL

SET MAVEN_VERSION=3.9.6
SET WRAPPER_DIR=%USERPROFILE%\.m2\wrapper\dists\apache-maven-%MAVEN_VERSION%
SET MVN_CMD=%WRAPPER_DIR%\apache-maven-%MAVEN_VERSION%\bin\mvn.cmd

IF NOT EXIST "%MVN_CMD%" (
    ECHO [mvnw] Apache Maven %MAVEN_VERSION% not found. Downloading...
    IF NOT EXIST "%WRAPPER_DIR%" MKDIR "%WRAPPER_DIR%"
    powershell -Command "Invoke-WebRequest -Uri 'https://archive.apache.org/dist/maven/maven-3/%MAVEN_VERSION%/binaries/apache-maven-%MAVEN_VERSION%-bin.zip' -OutFile '%WRAPPER_DIR%\maven.zip' -UseBasicParsing"
    IF ERRORLEVEL 1 (
        ECHO [mvnw] Download failed. Check your internet connection.
        EXIT /B 1
    )
    powershell -Command "Expand-Archive -Path '%WRAPPER_DIR%\maven.zip' -DestinationPath '%WRAPPER_DIR%' -Force"
    DEL "%WRAPPER_DIR%\maven.zip"
    ECHO [mvnw] Maven %MAVEN_VERSION% ready.
)

CALL "%MVN_CMD%" %*
ENDLOCAL
