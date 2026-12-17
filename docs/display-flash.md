# One window, and black flashes

On this frame every switch between two windows flashes the glass black, sometimes several times. It happens below Android, in the Rockchip display path, when one window's surface is destroyed and another's is shown: the backlight, Android's display state and `screenrecord` all see nothing. A view inside a window never flashes.

So PamCal has one activity, `HomeActivity`, and every screen is a view in its window ([architecture.md](architecture.md#the-one-window)). Do not add activities for new screens.

The moves that still change windows are the keyboard (another app's window) coming and going with the write sheet, a turn between wide and tall (Android freezes the glass for about a second until the new shape is drawn), and Android's own Settings and back.

## What the app does about it

- **Hardware overlays off.** At every start `ui/HardwareOverlays.kt` runs `service call SurfaceFlinger 1008 i32 1` as root, from `App.onCreate` on its own thread. SurfaceFlinger then composes every layer on the GPU and hands the display one finished picture, which makes the remaining switches far less jarring. The setting does not survive a reboot, which is why the app applies it each time. Failure is only logged. Undo: [setup-a-calendar.md](setup-a-calendar.md#changes-to-the-device-and-their-undo).
- **No animations.** A screen change is complete in one picture. The write sheet has no fade, and the panel changes in the same frame as the month. Android's window and transition animation scales are set to 0 on the device, so the keyboard comes and goes in one picture too.
- **The keyboard waits for the sheet.** When the sheet changes, the keyboard is shown or hidden only once Android reports the sheet's new picture finished (`ui/AfterFrame.kt`), so the sheet never shows alone without it.
- **The sheet is drawn ahead.** Once the calendar is idle, `WriteSheet.warmUp` draws the sheet once off screen, so its first real opening is not slow.
- **Android settings** is opened and left with `ActivityOptions.makeCustomAnimation(0, 0)`. Coming back from it still shows one short black frame: the firmware drops Android Settings' picture before the calendar has drawn.
