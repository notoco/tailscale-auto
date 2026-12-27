# Tailscale Auto

[English](README.md) | **Polski**

Mała apka na Androida: na domowym Wi-Fi **wyłącza Tailscale**, poza domem (inna sieć, dane komórkowe) **włącza go**. Bez roota i bez zewnętrznych bibliotek.

Projekt nieoficjalny, niezwiązany z firmą Tailscale Inc.

Interfejs aplikacji jest po polsku.

## Co potrafi

- Wybór sieci Wi-Fi, na których Tailscale ma być wyłączony.
- Reaguje tylko na zmianę „w domu / poza domem”, więc ręczne przełączenie zostaje do następnej zmiany.
- Pauza na godzinę.
- Startuje po restarcie telefonu.
- Lista zawiera sieci, z którymi apka widziała połączenie (zaczyna je zbierać po zaznaczeniu pierwszej).

## Wymagania

- Android 12 lub nowszy (sprawdzone tylko na Androidzie 16, telefon Nothing).
- Zainstalowana i zalogowana aplikacja Tailscale ze zgodą na VPN.

## Instalacja

1. Pobierz APK z zakładki [Releases](../../releases/latest) i zainstaluj.
2. Otwórz apkę i zezwól na lokalizację, a następnie wybierz **„Zawsze zezwalaj”** (bez tego Android nie podaje nazwy Wi-Fi w tle).
3. Zgódź się na działanie bez ograniczeń baterii.
4. Włącz przełącznik przy domowej sieci. Jeśli lista jest pusta, możesz zaimportować zapisane sieci z komputera (niżej).

Powiadomienie usługi można wyłączyć w ustawieniach Androida, apka będzie działać dalej.

### Import zapisanych sieci (opcjonalnie)

Android nie pozwala apkom czytać listy zapisanych sieci. Można ją przekazać przez adb (włączone debugowanie USB):

    ./sync-wifi.py

## Ograniczenia

- Sieci są rozpoznawane tylko po nazwie. Obca sieć o tej samej nazwie co domowa też wyłączy Tailscale.
- Lokalizacja w telefonie musi być włączona. Gdy nazwy sieci nie da się odczytać, apka włącza Tailscale.
- Po „Wymuś zatrzymanie” apka nie wstanie, dopóki jej nie otworzysz.

## Jak to działa

Usługa w tle obserwuje Wi-Fi i po 2 sekundach od zmiany wysyła do aplikacji Tailscale komunikat `com.tailscale.ipn.CONNECT_VPN` lub `DISCONNECT_VPN`.

## Budowanie

Bez Gradle. Potrzebne: JDK 17+ (`javac` w `PATH`) oraz Android SDK z `build-tools;35.0.0` i `platforms;android-36`.

    ./build.sh            # buduje tailscale-auto.apk
    ./build.sh install    # buduje i instaluje przez adb

Przy pierwszym budowaniu powstaje lokalny klucz `debug.keystore`. APK podpisany innym kluczem nie zaktualizuje wersji z Releases, trzeba ją najpierw odinstalować.

## Autorzy ikon

Ikony: [Tabler Icons](https://tabler.io/icons) (MIT, Copyright (c) 2020-2026 Paweł Kuna). Kolory i kształty są zgodne ze wspólnym stylem moich aplikacji; dostępne są motywy System / Jasny / Ciemny, 18 kolorów akcentu, wielkość tekstu i kopia zapasowa (zapis / odczyt z pliku) w Ustawieniach.

## Licencja

[MIT](LICENSE)
