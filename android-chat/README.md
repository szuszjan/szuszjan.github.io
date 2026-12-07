# MeshChat

Czat lokalny między telefonami z Androidem. Transport wybierasz w rozmowie: **Wi-Fi** albo **BLE**.

- **Wi-Fi**: ta sama sieć/hotspot. Wykrywanie przez mDNS (`NsdManager`), wiadomości przez TCP.
- **BLE**: każdy telefon reklamuje usługę GATT i ją skanuje. Wiadomość leci we fragmentach (flaga + dane) do charakterystyki RX.
- Tożsamość to losowe 4 bajty (`uid`), więc ta sama osoba widoczna przez oba transporty to jedna rozmowa.

Działa tylko, gdy aplikacja jest otwarta (brak usługi w tle), historia jest w pamięci.

## Plan
1. ✅ Szkielet, `Transport`, czat Wi-Fi i BLE
2. Rozmowy głosowe przez Wi-Fi (UDP + Opus)
3. Rozmowy przez BLE ("krótkofalówka", Opus ~8 kb/s)
4. Szyfrowanie (X25519 przez QR), Room, usługa w tle

Build: workflow `Android MeshChat` w GitHub Actions (artefakt APK).
