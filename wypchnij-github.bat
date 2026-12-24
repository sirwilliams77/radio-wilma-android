@echo off
chcp 65001 >nul
cd /d "%~dp0"
echo ==============================================
echo   Radio Wilma Android - commit i push na GitHub
echo ==============================================
echo.
where git >nul 2>nul
if errorlevel 1 (
  echo BLAD: nie znaleziono programu git. Zainstaluj Git for Windows ze strony git-scm.com.
  pause
  exit /b 1
)
echo Zmienione pliki:
git status --short
echo.
echo Do repozytorium nie trafia: _backup_*, *.apk, app\release, NOTATKI, klucze (.gitignore).
echo.
choice /c TN /m "Zrobic commit Wersja 1.5.2 i wypchnac na GitHub (main)"
if errorlevel 2 exit /b 0
git add -A
git commit -m "Wersja 1.5.2: wczytywanie listy stacji z kodu QR i linku, przelacznik winyla i korektora, szersza nazwa miasta w pogodzie" -m "Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>"
if errorlevel 1 (
  echo.
  echo BLAD commita - nic nie wypchnieto. Wyslij mi to okno.
  pause
  exit /b 1
)
git push origin main
if errorlevel 1 (
  echo.
  echo BLAD push. Jesli prosi o logowanie do GitHuba, zaloguj sie w oknie, ktore sie otworzy, i uruchom ponownie.
  pause
  exit /b 1
)
echo.
echo Gotowe. Na GitHubie powinien byc commit "Wersja 1.5.2".
git log -1 --oneline
pause
