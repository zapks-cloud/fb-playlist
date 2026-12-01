# Design notes (handoff-style spec of what the code does)

Not verified on a device. Contrast figures are computed from the colour values, not measured on screen.

## Direction
The brief (user's spec) fixes the look: dark by default, video first, controls hidden until tap, RTL Arabic with English, one icon family (Material Symbols), one typeface (Tajawal). No extra decoration was added.

## Tokens
| Token | Value | Use |
|-------|-------|-----|
| scrim dark / light | #B3000000 / #CCFFFFFF | top and bottom control bars |
| accent_on_dark | #2E9BFF (4.6:1 on #303030) | current item in playlist sheet |
| accent_on_light | #0B5CBF (6.4:1 on white) | same, light theme |
| touch target | 48dp (style CtlButton) | all icon buttons |
| dialog padding | dp based (20/16/24/12) | playlist and settings sheets |
| fade | 180 ms in and out | controls |
| auto-hide | 3000 ms after last touch | controls |

## States
Loading (spinner + text), Resolving link, Playing (controls hidden), Controls shown, Error (message + Retry + Next + Open in Facebook, no auto-skip; embed-refused hint appears 8 s after the player is ready and nothing plays), Empty (message + Paste link), End of list.

## Edge cases
Long titles truncate in the top bar; bridge missing shows an update-WebView message; duplicates ignored on paste; list copy to clipboard for backup.

## Accessibility
Every icon button has an Arabic content description; RTL mirrored icons use autoMirrored; no keyboard focus ring work done; TalkBack not tested.
