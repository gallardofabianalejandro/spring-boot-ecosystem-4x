@echo off
rem Doble click: abre el selector de capacidades para generar un servicio nuevo.
cd /d "%~dp0"
where pythonw >nul 2>&1
if %errorlevel%==0 (
    start "" pythonw "tools\new_service_ui.py"
) else (
    python "tools\new_service_ui.py"
    if errorlevel 1 pause
)
