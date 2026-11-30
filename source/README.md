# YN360 Control v0.6

Zmiany:
- ciemny interfejs
- paleta koloru sterowana palcem
- poprawione rozdzielenie Lampa 1 / Lampa 2 / Obie
- efekt zapamiętuje cel z chwili uruchomienia
- czyszczenie kolejek BLE przy zmianie funkcji, aby stare komendy nie trafiały do niewłaściwej lampy
- wolniejsze, stabilniejsze wysyłanie szybkich efektów do dwóch lamp
- FIRE/CANDLE jako pomarańczowo-czerwony płomień zamiast białej lampy
- poprawione wartości bieli YN360 0–99 i RGB 0–255

## Dark Studio 1.19

- Studio Pro: DUO with individual colours, phase delay, cycle and brightness; timeline creator (up to 32 ordered RGB steps, separate lamp levels, fades, save/load and loop); Adaptive Lighting (local clock CCT, mood presets or explicit microphone mode).
- DJ Engine 2.0: local microphone analysis of bass/mids/highs, estimated BPM confidence, quiet/break/drop inference; five genre profiles. Sound is not stored. BPM and phases are estimates.
- BLE Performance: latest-frame coalescing and adaptive pacing on new modes, per-lamp transport counters, response latency and raw AA63 notifications (standard GATT subscription only); optional 12-second low-output benchmark. These are transport measurements, not optical latency or per-LED control.
- Existing manual power safety, presets and signature retained. No undocumented lamp opcodes or firmware changes. Device validation remains required.
