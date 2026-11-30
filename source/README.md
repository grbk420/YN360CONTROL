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

## Dark Lab 1.25 — DJ Pro 3.0

- Separate audio-driven envelopes: High-Tech Minimal (sparse kick/hi-hat counterpoint), Hard Techno (strong bass on both/later second-lamp accent), Melodic Techno (slow mid-band follower), Trance (multi-beat rise/release), House (kick/offbeat bounce). For a single active profile, combine relevant audio roles instead of requiring a second lamp. Genre-specific palette progression survives custom palettes; dynamics 0–100 adjusts accents while user brightness caps output. Existing analyzer, 145 ms frame gate and existing safe known RGB commands retained. No genre detection, optical timing claim or firmware change.
- Live Deck shows the actual active profile per lamp. Selecting another genre switches immediately when the entire selected target is already running microphone mode; otherwise Start/Apply is required. Brightness, sensitivity and palette are applied explicitly; DJ dynamics can change live. Shared controls and local-only microphone analysis remain.
- Synthetic audio-event regression tests compare all ten pairs of profile brightness traces, kick/hat and offbeat roles, bounds, quiet response and dynamic contrast. Physical optical evaluation remains required.

## Dark Lab 1.24

- Show Director: five editable club arrangements, up to 16 ordered musical sections (1–32 bars each), 60–160 BPM software timeline, six color pairs, 1–65% command-level cap, optional looping, named local saved shows. Live panel shows section, bar, beat and remaining time, offers pause/resume, previous/next section, restart, and selected-target stop. Shared two-lamp show controls require both lamps selected. Actual optical synchronization is unmeasured; the timeline does not listen to music.
- DJ Pro Live Deck: five microphone-driven genre profiles, shared palette, sensitivity and output controls, start/switch and stop, local analysis display with estimated BPM. Microphone starts only after explicit user action/permission; no audio saved. Other existing controls and all diagnostics retained.

## Dark Lab 1.23

- Main Dark Lab hub: Room Studio, Flash Studio, DUO Pro, DJ Pro, Scene Creator, Adaptive, STOP and a consolidated Service menu. All previous diagnostics remain in Service, including Pixel Lab group scan.
- Room Studio: separate color wheels and brightness for L1/L2, six RGB paired moods, side copy/swap, named local saved presets, load/edit/delete. Apply sends only known RGB writes to selected manually enabled lamps and stops their running effects; no other lamp is changed. Room brightness is a software command level, not calibrated light.
- Flash Studio: custom eight-beat masks per lamp, 40–120 BPM, two smooth pulse shapes, independent palettes, five rhythm templates, named local saves. Peak limited to 65%, low background, no hard rapid strobe. Runs with the existing adaptive whole-lamp scheduler and foreground stop; actual optical timing remains unmeasured.

## Dark Studio 1.22

- Full profile device validation: L1 22/23, L2 23/23, 45 observed responses. All eight mixed-color observations exactly match measured single-channel values. Across tested nonzero levels 16–255 each channel has an approximately linear response with a separate nonzero intercept; zero maps to zero. L1 B192 is missing, never fabricated. Reference fits use available data only. The physical unit/meaning remains unknown.
- RGB Monitor is a passive snapshot of the most recent isolated accepted RGB write (minimum 1 second since previous control write), first F0 A1 observed 250–1000 ms later, and agreement/deviation against a two-unit fitted envelope with ±2 RX tolerance. Unmeasured levels 1–15 and rapid transitions are not classified. This is diagnostic only, never automatic calibration, an acknowledgement, optical measurement, or an active control loop. New non-RGB control writes and disconnection invalidate prior comparison; AE33 read-only query does not.
- RGB Lab includes profile verdict counts for time-correlated observations. The underlying 21/46-second sequences and raw data remain available.

## Dark Studio 1.21

- Controlled user test: both physical lamps produced 7/7 F0 A1 notifications for the seven known RGB writes. Raw bytes are ordered R, B, G, correcting the earlier provisional RGB assumption; TX remains R, G, B. Strict frame signature unchanged. Example: G64 yielded raw 0/0/58 and 0/0/57; B64 yielded 0/56/0 and 0/57/0. For the 14 notifications, nearest preceding TX offsets were 383–482 ms (mean 426.7 ms); they are not optical latency or a causal acknowledgement. Values are nonlinear and not calibrated brightness.
- RGB Lab includes the original 21-second sequence and an optional 46-second 23-step sweep: black, six levels (16/32/64/128/192/255) per single channel, then four asymmetric/equal RGB mixtures. Last frame is 64/64/64. Report includes raw RBG bytes, normalized RGB ordering, coverage and first-RX offset statistics per TX window. No automatic calibration or new lamp commands.

## Dark Studio 1.20

- RGB Lab: selected enabled lamps receive seven ordinary RGB frames (black, R64/R128, G64/G128, B64/B128), held for three seconds each. It replaces the running effect, leaves the final blue output, and records timestamped accepted writes and candidate notifications. No new opcodes or firmware changes.
- User tests on two units showed F0 A1 eight-byte notifications with a fixed observed suffix 00 5A 00 and consistent dominant channels for red (73/46/46 and 70/47/45), blue (48/48/63 and 45/49/62) and green (49/64/51 and 46/65/50). We display the three candidate bytes, without claiming their scale, optical meaning, or a confirmed relationship with a specific sent packet. Other frames remain raw; AE33 white-state query remains separate. FPS includes idle gaps.

## Dark Studio 1.19

- Studio Pro: DUO with individual colours, phase delay, cycle and brightness; timeline creator (up to 32 ordered RGB steps, separate lamp levels, fades, save/load and loop); Adaptive Lighting (local clock CCT, mood presets or explicit microphone mode).
- DJ Engine 2.0: local microphone analysis of bass/mids/highs, estimated BPM confidence, quiet/break/drop inference; five genre profiles. Sound is not stored. BPM and phases are estimates.
- BLE Performance: latest-frame coalescing and adaptive pacing on new modes, per-lamp transport counters, response latency and raw AA63 notifications (standard GATT subscription only); optional 12-second low-output benchmark. These are transport measurements, not optical latency or per-LED control.
- Existing manual power safety, presets and signature retained. No undocumented lamp opcodes or firmware changes. Device validation remains required.

### Protocol research

Official legacy Android download (pre-2018 YN360): https://www.szyongnuo.com/ynapp/downloads/app/YN360ForAndroid.apk (SHA-256 `db68e881c63be0e6a0ffec2c5a92b792d74d3c658d3b9ff908f62421ec1ba512`). Static wire-format inspection confirms the status request `AE 33 00 00 00 56` and AA63 six-byte CCT status response: `AE AA|EE CH COOL WARM 56`. We independently implement strict parsing and send only on an explicit diagnostic request. No battery percent or addressable pixel map was found. Other command variants (channel selection and legacy longer RGB framing) are not enabled because firmware compatibility is unverified. No original APK or decompiled source is distributed.
