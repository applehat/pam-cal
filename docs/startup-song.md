# The start-up song

`app/src/main/res/raw/startup_song.mp3`, a 12 second jingle, plays once the first time `HomeActivity` is created after a boot (`sound/StartupSong.kt`), on the music stream with `MediaPlayer`, over the welcome. The boot is told by `Settings.Global.BOOT_COUNT`, then the kernel's `boot_id`, then the uptime; it is stored as handled whatever happens, so reopening the app, a restart of the process or waking the screen never plays it again on that boot. The rule is `sound/StartupRule.kt`, with tests in `app/src/test/java/com/pamcal/sound/`. It also stays quiet if the installed boot animation has an `audio.wav` of its own; the PamCal boot animation has none.

Settings has "Start-up song", On or Off, and "Quieter" and "Louder", which set the music stream in five steps (3, 6, 9, 12, 15 of 15) and play the song as a preview.

To replace the song, put another MP3 at the same path. To have it off by default, change the default of `startupSong` in `settings/FrameSettings.kt` from `true` to `false`.
