# Radio Wilma na Androida

Aplikacja radia internetowego na telefon w stylu serii **Radio Wilma 4.0** (ESP32-S3): czarne tło, niebieskie ramki, duży zegar, pogoda, wirujący winyl, equalizer, ulubione stacje, wyszukiwarka w katalogu radio-browser.info i motywy kolorów takie same jak w panelu WWW radia.

Wersja **1.6.1**. Autor: **Sir Williams**. Licencja: **GNU GPL v3** (plik `LICENSE`).

> Kod, dokumentacja i makieta powstały z pomocą asystenta AI (Claude, Anthropic); całość została zaprojektowana, przetestowana i jest wydawana przez autora.

> Zachowanie aplikacji (zwłaszcza kafelka na ekranie blokady) może się różnić zależnie od telefonu i nakładki producenta.

## Co potrafi

- Odtwarzanie strumieni radiowych w tle (AndroidX Media3). Kafelek na ekranie blokady z logo Radio Wilma ma przyciski poprzedniej i następnej stacji (ulubione), pauzy i zamknięcia.
- **Wyjście z aplikacji:** przycisk zasilania na ekranie głównym i w Ustawieniach zatrzymuje radio i zamyka aplikację; zamknięcie ze switchera też zatrzymuje radio.
- Dotknięcie kafelka „Stacja radiowa” otwiera listę ulubionych do szybkiego wyboru.
- Układ pionowy i poziomy.
- **Ekran odtwarzacza** jak w radiu Wilma: zegar i data, temperatura z miastem i ikoną pogody, nazwa stacji, wykonawca i tytuł z danych strumienia (ICY), winyl, equalizer, głośność, poprzednia i następna stacja, pasek informacji (numer na liście, jakość, kodek, gatunek, strefa czasowa).
- **Stacje:** lista ulubionych, zmiana kolejności strzałkami, usuwanie, **dodawanie stacji z adresu URL** (np. adres strumienia z radia Wilma 4.0).
- **Logo stacji:** dotknij kółka przy stacji, aby wgrać obraz z telefonu albo pobrać logo z katalogu (też hurtowo: „Pobierz brakujące logo”). Logo pojawia się na liście, na ekranie głównym i na kafelku ekranu blokady. Przycisk **„Logo z kilku plików”** pozwala wybrać wiele obrazów naraz: aplikacja dopasowuje je do stacji po nazwie pliku (każde dopasowanie można zmienić lub pominąć). Tryb **„Całe logo” / „Wypełnij kwadrat”** dotyczy wgrywanych plików. Ciemne, przezroczyste logo dostaje jasną podkładkę, żeby było widać je na ciemnym tle.
- **Plik z listą stacji (CSV):** na ekranie „Stacje” przycisk „Plik z listą stacji (CSV)”. Zapis do pliku (okno „Zapisz jako”) albo udostępnienie, wczytanie z pliku, przywrócenie listy sprzed ostatniego zastąpienia lub wyczyszczenia, „Wyczyść listę” (z potwierdzeniem, poprzednia lista zapisuje się wcześniej). Format jest taki sam jak w radiu Radio Wilma na ESP32 i w yoRadio: jedna stacja w linii, kolumny rozdzielone tabulatorem (`nazwa`, `adres`, `0`). Wczytywanie jest tolerancyjne (rozumie też `;` i `,`, cudzysłowy, BOM, sam adres bez nazwy) i pokazuje podgląd: stacje można odznaczyć, powtórzone i błędne adresy są oznaczone, a znaczniki HLS i playlista ostrzegają, że adres może nie grać. Można dodać do listy albo ją zastąpić (poprzednia lista jest wtedy zapisywana w aplikacji). Logo nie jest w pliku; po wczytaniu użyj „Pobierz brakujące logo”. Aplikacja nie potrzebuje do tego żadnego uprawnienia (okna systemowe).
- **Lista ze strony tkiedrowicz.pl/listalista:** na stronie można zbudować listę stacji (wyszukiwarka katalogu radio-browser.info, własne adresy) i wysłać ją na telefon kodem QR albo linkiem. W aplikacji: „Plik z listą stacji (CSV)” → „Skanuj kod QR” (skaner Google, bez uprawnienia do aparatu, wymaga usług Google Play) albo „Wklej link”; kliknięcie linku w telefonie też otwiera aplikację. Potem okno wyboru stacji jak przy pliku (dodaj albo zastąp). Kod QR mieści listę kilkudziesięciu stacji, dłuższe listy przez plik.
- **Ekran główny:** Ustawienia → Wygląd → „Winyl i korektor” (pokaż/ukryj). Po ukryciu stacja (logo i nazwa) oraz „Teraz gra” zajmują wolne miejsce. Kafelek pogody: wąski kafelek ikony, reszta dla nazwy miejscowości (długie nazwy zmniejszają się i zawijają).
- **Budzik:** Ustawienia → Budzik. Dowolna liczba budzików, dni tygodnia albo jednorazowo, wybrana stacja albo ostatnio słuchana. Głośność narasta przez minutę (można wyłączyć), drzemka 5/10/15 min, przycisk „Wypróbuj teraz”. Budzik zapala ekran z dużym zegarem i przyciskami „Drzemka” i „Stop” (także nad ekranem blokady). Gdy radio nie połączy się w ok. 25 s, gra dzwonek alarmu telefonu. Budziki przeżywają restart telefonu. Budzik używa systemowego alarmu (`setAlarmClock`) z uprawnieniem do dokładnych alarmów, które system przyznaje automatycznie.
- **Szukaj:** logo stacji widać już na liście wyników (jak w Radio Wilma Player), więc łatwo wybrać właściwą stację o podobnej nazwie; katalog radio-browser.info (tylko sprawdzone, działające strumienie, bez HLS i playlist, jak w radiu Wilma 4.0), filtry kraju, gatunku i minimalnej jakości; „Graj” albo „Dodaj do ulubionych”.
- **Język:** interfejs po polsku i po angielsku; wybór w Ustawieniach (Polski, English albo język systemu), zmiana od razu. Domyślnie polski. Nazwy stacji i tytuły utworów pochodzą ze strumieni i nie są tłumaczone.
- **Aktualizacje:** w Ustawienia → O aplikacji jest przycisk „Sprawdź aktualizację”: aplikacja pyta GitHub o najnowsze wydanie (tylko po dotknięciu przycisku) i, gdy jest nowsza wersja, otwiera stronę pobierania na tkiedrowicz.pl. Niczego nie instaluje sama.
- **Wygląd:** pięć motywów (Niebieski, Bursztynowy, Zielony retro, Biało-szary, Czerwony), jak w panelu radia, oraz motyw **Własny**: edytor 14 kolorów (tło, tekst, zegar, akcent, stacja, tytuł, napisy, wykonawca, ramka, linia podziału, equalizer dół/środek/góra) z suwakami odcień/nasycenie/jasność i polem na kod #RRGGBB, start od dowolnego motywu, przycisk Przywróć oraz kopiowanie i wklejanie kodu motywu (`WILMA1-…`) między telefonami.
- **Pogoda:** wpisz miejscowość (przy kilku trafieniach wybierasz z listy), podaj **współrzędne** (z przyciskiem „Wklej ze schowka”, np. skopiowane z Map Google) albo dotknij **„Użyj mojej lokalizacji”**; dane z Open-Meteo, odświeżanie co 20 minut; realistyczne ikony pogody (dzień i noc) wygenerowane z pomocą AI.
- **Wyłącznik czasowy:** 15, 30, 45, 60, 90 lub 120 minut.
- **O aplikacji:** duże logo Radio Wilma z napisem autora krążącym wokół niego, wersja i licencje.

Ograniczenia pierwszej wersji:

- **Długie napisy się przewijają:** nazwa stacji, wykonawca i tytuł utworu, gdy nie mieszczą się w kafelku (po ewentualnym zmniejszeniu), płyną poziomo jak w radiu Wilma; krótkie stoją na środku.
- **Equalizer pokazuje prawdziwe widmo** odtwarzanej stacji: analizator (FFT, 15 pasm) działa w torze audio odtwarzacza i **nie wymaga zgody na mikrofon**. Wybór wyglądu: Ustawienia → Wygląd → „Styl equalizera” (7 stylów jak w radiu Wilma: segmenty, gładkie słupki, cienkie igły, lustro, kropki, fala, segmenty w kolorze akcentu; domyślnie lustro). Gdy format dźwięku nie pozwala na analizę, słupki są animowane dla ozdoby.
- Logo z katalogu bywa nieaktualne lub go brakuje (wtedy zostaje kółko z inicjałami albo logo wgrane ręcznie). Zmiana logo grającej właśnie stacji pojawia się na ekranie blokady po jej ponownym włączeniu.
- Stacje, które nie wysyłają tytułów utworów w strumieniu, pokazują „Brak informacji o utworze”.
- Nie ma jeszcze sterowania radiem Wilma przez sieć ani importu i eksportu listy stacji. To plan na kolejne wersje.
- **Budzik na telefonach z agresywnym oszczędzaniem baterii** (Xiaomi, Samsung, Huawei i inne) może wymagać wyłączenia optymalizacji baterii dla aplikacji (w ustawieniach budzika jest przycisk do tego). Zachowanie zależy od telefonu i nakładki producenta.
- Kolory motywu Własny dotyczą ekranów aplikacji i alarmu; powiadomienie i ekran blokady są systemowe.

## Jak zbudować i zainstalować

Potrzebujesz **Android Studio** (darmowe, https://developer.android.com/studio) z zainstalowanym Android SDK 34.

1. Uruchom Android Studio i wybierz **Open**, a potem wskaż ten folder (`Radio Wilma Android`). Przy pierwszym otwarciu pobiera Gradle i biblioteki, więc potrwa kilka minut.
2. Jeśli Android Studio zapyta o aktualizację wtyczki Gradle, możesz odmówić albo zaakceptować (projekt używa Gradle 8.9, AGP 8.5.2, Kotlin 2.0.20).
3. **Plik APK:** menu **Build → Generate App Bundles or APKs → Generate APKs** (nie używaj samego „Run”, bo ten plik ma znacznik testowy i nie da się go zainstalować z instalatora). Gotowy plik znajdziesz w `app/build/outputs/apk/debug/app-debug.apk`.
4. **Instalacja na telefonie** (dwa sposoby):
   - Kablem: na telefonie włącz *Opcje programisty* i *Debugowanie USB*, podłącz telefon, w Android Studio wybierz go na liście urządzeń i kliknij **Run**.
   - Ręcznie: skopiuj `app-debug.apk` na telefon i otwórz go. Android poprosi o zgodę na instalację z nieznanych źródeł dla aplikacji, z której otwierasz plik.
5. Przy pierwszym uruchomieniu zezwól na powiadomienia (Android 13 i nowszy), bo w nich są przyciski odtwarzania.

## Pierwsze kroki w aplikacji

1. Wejdź w **Szukaj**, a wyniki dla Polski pojawią się od razu. Wpisz nazwę, np. „jazz”, i zatwierdź.
2. Przy wybranej stacji dotknij **Dodaj do ulubionych** albo **Graj**.
3. W **Ustawienia → Pogoda** wpisz swoją miejscowość (albo współrzędne, albo użyj lokalizacji), żeby zobaczyć temperaturę i ikonę.
4. W **Ustawienia → Wygląd** wybierz motyw.

## Struktura projektu

| Plik | Zawartość |
|---|---|
| `app/src/main/java/.../MainActivity.kt` | okno aplikacji, dolna nawigacja |
| `PlaybackService.kt` | odtwarzanie w tle (Media3, powiadomienie) |
| `PlayerController.kt` | połączenie ekranu z odtwarzaczem, odczyt tytułu utworu |
| `MainViewModel.kt` | ulubione, wyszukiwanie, pogoda, motyw, wyłącznik czasowy |
| `RadioBrowserApi.kt`, `WeatherApi.kt` | katalog stacji (wyszukiwanie, logo) i pogoda |
| `LogoStore.kt`, `LogoMatch.kt` | logo stacji zapisane w aplikacji; dopasowanie plików do stacji po nazwie |
| `StationCsv.kt`, `ui/CsvDialogs.kt` | zapis i odczyt listy stacji w formacie CSV (yoRadio), okna eksportu i importu, skanowanie kodu QR i wklejanie linku z listalista |
| `Alarm.kt`, `AlarmScheduler.kt`, `AlarmReceivers.kt`, `AlarmService.kt` | budzik: harmonogram, odbiorniki (start, restart telefonu), usługa grająca |
| `GeoTools.kt` | współrzędne (wklejanie, walidacja), jednorazowa lokalizacja |
| `UpdateApi.kt` | sprawdzanie najnowszego wydania na GitHubie (przycisk w O aplikacji) |
| `Lang.kt` | wybór języka aplikacji (polski / angielski / systemowy) |
| `ui/` | ekrany Compose: odtwarzacz, stacje, szukaj, ustawienia, motywy |
| `res/values/`, `res/values-pl/` | teksty: angielskie (domyślne) i polskie |

## Uprawnienia i prywatność

| Uprawnienie | Do czego |
|---|---|
| INTERNET | strumienie radiowe, katalog stacji, pogoda, sprawdzanie aktualizacji |
| FOREGROUND_SERVICE, POST_NOTIFICATIONS | odtwarzanie w tle i powiadomienie z przyciskami |
| RECEIVE_BOOT_COMPLETED | ponowne ustawienie budzików po restarcie telefonu |
| USE_FULL_SCREEN_INTENT | ekran budzika (zegar, „Drzemka”, „Stop”) zapala się nad ekranem blokady |
| USE_EXACT_ALARM (Android 13+), SCHEDULE_EXACT_ALARM (Android 12) | budzik dzwoni o dokładnej godzinie; przyznawane automatycznie, bez pytania |
| ACCESS_COARSE_LOCATION (przybliżona lokalizacja) | tylko po dotknięciu „Użyj mojej lokalizacji” w ustawieniach pogody; lokalizacja jest odczytywana jednorazowo, zapisujemy wyłącznie współrzędne do pogody na telefonie, nic nie jest wysyłane poza zapytaniem o pogodę do Open-Meteo |

Aplikacja nie ma kont, reklam ani analityki.

## Licencje

Projekt jest wolnym oprogramowaniem na licencji **GNU GPL v3** (pełny tekst w pliku `LICENSE`), na bazie projektu Radio Wilma (Sir Williams), © 2026.
Możesz go używać, zmieniać i rozpowszechniać, ale zmodyfikowaną wersję trzeba udostępnić na tej samej licencji wraz z kodem źródłowym.
Projekt jest dostarczany bez gwarancji, używasz go na własną odpowiedzialność.

Autor i właściciel projektu: Sir Williams. Kod, dokumentacja i makieta powstały z pomocą asystenta AI (Claude, Anthropic); całość została zaprojektowana, przetestowana i jest wydawana przez autora.

Elementy zewnętrzne (użyte jako biblioteki albo dane):

| Element | Licencja |
|---|---|
| AndroidX Media3, Jetpack Compose, AndroidX | Apache-2.0 |
| Kotlin | Apache-2.0 |
| OkHttp (Square) | Apache-2.0 |
| Dane pogodowe Open-Meteo.com | CC BY 4.0 (użytek niekomercyjny) |
| Katalog stacji radio-browser.info | dane społecznościowe, bez gwarancji; nazwy i logotypy stacji należą do ich nadawców |

Biblioteki Apache-2.0 są zgodne z GPL v3. Nazwy stacji radiowych są używane wyłącznie do ich identyfikacji.
