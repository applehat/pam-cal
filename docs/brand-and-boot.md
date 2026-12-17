# Brand art and the boot animation

```
brand/lockup.png      the full lockup: sun, Pam and the PamCal lettering
brand/sun.png         the ring and rays only; the bow is not on this layer
brand/girl.png        Pam, with the bow
brand/wordmark.png    the PamCal script, cropped from the lettering
boot/bootanimation.zip
```

`sun.png`, `girl.png` and the lockup are crops of one 1792×1008 picture and stack on each other; the wordmark is a tight crop. The app's copies are in `app/src/main/res/drawable-nodpi/`. How the logo is placed on screen is in [design.md](design.md#parts). Do not regenerate Pam or the wordmark: image models redraw her face and garble the letters.

## The boot animation

`boot/bootanimation.zip` is copied to `/system/media/bootanimation.zip` ([setup-a-calendar.md](setup-a-calendar.md)). Android plays it only if:

- the ZIP is stored (method 0), not deflated;
- `desc.txt` is `1920 1080 15`, then `c 1 0 part0`, then `p 0 0 part1`.

`part0` is 29 frames and plays once: the sun, Pam pops into it, the pair slides left, and PamCal fades in beside her. `part1` is 24 frames and loops until boot finishes: the ring, Pam and the word stay still while each beam pulls in and comes back. The generator that cut the frames is not in this repo; the ZIP is the artifact.

The earlier "Welcome" splash is a bitmap in the Rockchip resource partition, next to the kernel's device tree. It is left as it is: do not rewrite that partition.
