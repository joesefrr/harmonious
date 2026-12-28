# M0: testing the glass prototype

The prototype shows generated placeholder art behind three glass panels. Move across the covers with the D-pad to change the background.

1. Install the debug APK on the TV.
2. Note the Android API level shown in the top-right panel.
3. For each **Glass** setting the TV offers, turn **Motion** on, wait ten seconds, and record the numbers.
4. With Motion off, move quickly across the covers and note any stutter.
5. Check the text is readable on the pale "White Noise" cover (the last one).

Frosted has no motion, so measure it while moving across the covers.

| Glass | Average ms | p95 ms | Slow % | Feels smooth? |
| --- | --- | --- | --- | --- |
| Frosted | | | | |
| Blur | | | | |
| Liquid | | | | |

TV model and Android version:

## Decision

How the glass quality level is chosen: **not decided yet**. The prototype currently picks by Android version (API 33+ liquid, 31–32 blur, older frosted).
