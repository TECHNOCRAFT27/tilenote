# Running TileNote on the tablet

Target device: Xiaomi Redmi Pad SE (HyperOS). Nothing here needs Android Studio or a
host Android SDK — the CLI uses Docker, and falls back to the build image's `adb`.

## 1. Prepare the tablet

1. Settings → About tablet → tap **HyperOS version** seven times.
2. Settings → Additional settings → **Developer options**:
   - enable **USB debugging**
   - enable **Install via USB** (HyperOS may require a signed-in account and network)
   - optionally enable **USB debugging (Security settings)** if MIUI blocks input injection
3. Connect a data-capable USB cable.
4. Choose **File transfer / MTP** on the tablet, not "Charging only".
5. Accept **Allow USB debugging?** and tick *Always allow from this computer*.

## 2. Check the connection

```bash
./cli/tilenote doctor
```

Expected line:

```
devices         1234567890abcdef
```

If it says `devices none detected`, the cable, the mode, or the RSA prompt is the cause —
not the app. `lsusb` on the host should show a Xiaomi entry.

## 3. Build, install, launch

```bash
./cli/tilenote build
./cli/tilenote install
./cli/tilenote run
```

### Install without a USB cable (LocalSend)

If `adb`/USB is unavailable, the APK can be side-loaded over the local network:

1. Put PC and tablet on the same Wi-Fi.
2. Open LocalSend on both devices.
3. On the PC, send:
   `app/build/outputs/apk/debug/app-debug.apk`
4. Accept the transfer on the tablet.
5. Open the received APK from LocalSend's file notification.
6. HyperOS will ask to allow **Install unknown apps** for LocalSend (or the file
   manager) — allow it for that app only, then install.

This side-loads the same debug APK; it does not require `adb`. The trade-offs are no
`adb logcat`, no automatic launch, and HyperOS may still apply its own unknown-source
restrictions. USB + `./cli/tilenote run` remains the supported path.

`install` uses host `adb` when available, otherwise runs the image's `adb` with
`/dev/bus/usb` passed through. `run` adds:

```bash
adb shell am start -W -n dev.tilenote.app/.MainActivity
```

If HyperOS refuses the install, the CLI prints the device message verbatim. Common ones:

| Message | Meaning |
| --- | --- |
| `INSTALL_FAILED_USER_RESTRICTED` | "Install via USB" is off, or the MIUI account check failed |
| `device unauthorized` | Accept the RSA prompt on the tablet, or revoke USB debugging authorisations and replug |
| `no devices/emulators found` | Cable/mode problem; try another USB port or cable |

## 4. Manual checks on the device

These are the M2 acceptance checks. Record pass/fail, do not assume.

**First launch and library**

- [ ] First launch shows an empty library and a **New notebook** action, not sample notes.
- [ ] Creating a notebook adds it under the selected folder (or **Unfiled**) and opens a page.
- [ ] Adding two more pages updates the page count and the page list.
- [ ] Renaming a notebook and a page updates the sidebar immediately.
- [ ] Search filters notebooks by title/subject and pages by title.
- [ ] Folders appear from notebook subjects and filter the page list.

**Drawing**

- [ ] Pen draws a continuous line; lifting and drawing again adds a second stroke.
- [ ] Pencil looks lighter/grainier than pen.
- [ ] Highlighter draws a translucent, wider line.
- [ ] Eraser removes whole strokes it crosses, not partial pixels.
- [ ] Fine/Medium/Bold changes the next stroke; the eraser has three sizes too.
- [ ] Dragging the thickness slider changes the next pen/pencil/highlighter width; the
      dot preview and the dock label follow it. Tapping a preset dot restores the preset.
- [ ] The dock scrolls horizontally; dragging on the slider moves the slider and does not
      scroll the dock, so the width can be changed without hunting for the thumb.
- [ ] Tapping a colour dot changes the next stroke's colour; the highlighter palette
      offers its own colours.
- [ ] The **+** colour dot opens the custom picker: hue, saturation, and brightness
      update the preview and "Use colour" applies it to the next stroke.
- [ ] Ticking **Keep in the dock palette** and applying adds a swatch to the dock; the
      swatch selects the colour, and reopening the picker on that colour offers Remove.
- [ ] Saved custom colours survive a force-stop and relaunch.
- [ ] Undo restores the last stroke; Redo puts it back.

**Auto-Tile workspace**

- [ ] Splitting opens a second panel side by side; a third gives one large panel plus
      two stacked; a fourth switches to a grid.
- [ ] Auto / Main / Grid chips change the arrangement.
- [ ] Dragging the vertical and horizontal split handles resizes panels and clamps.
- [ ] Clicking a panel focuses it (violet border); undo affects only that panel.
- [ ] Maximise fills the workspace with one panel; restore brings the others back.
- [ ] Closing a panel removes it and keeps at least one focus target.
- [ ] A fifth panel is refused with a message.
- [ ] With two or more pages open, the tab strip lists them; tapping a tab focuses
      that page, its close control removes only that panel, and the **+** opens another.
- [ ] **Focus** maximises the active page and hides rail and sidebars; exiting restores
      the tiled workspace and the sidebars.
- [ ] Rail **Folders** and **Pages** toggles hide/show each column; force-stop and
      relaunch, and the same columns are still hidden (or visible).
- [ ] Rotate to portrait: narrow shell shows pages, opening one shows the workspace with
      a back arrow.
- [ ] Android back from full screen returns to the tiled workspace; back from the
      workspace returns to pages; back from Settings returns to the workspace.

**Page, media, export**

- [ ] The top-bar slider and ±10% buttons zoom the focused page from 10% to 600%; 100%
      sits around the middle of the slider track, the percentage label follows, and
      reset returns it to 100% with the page centred. A narrow workspace hides the ±
      buttons but keeps the slider, label, and reset.
- [ ] At 600% one-finger drawing still lands under the stylus/finger with no offset; at
      10% the page is a small overview and pan stops before the page is lost.
- [ ] Two fingers on a page pan it; a pinch zooms around the point between the fingers.
      One finger still draws and does not leave a stray stroke when the second finger lands.
- [ ] Pan is clamped: the page cannot be dragged entirely off the canvas.
- [ ] In a split workspace, pinch/pan on one tile does not move the other tile, and the
      top-bar zoom reflects the focused tile.
- [ ] Media chips stay on top of the page while zoomed; they may catch up at the end of a
      pinch, but must never stay misaligned after release.
- [ ] Settings → Ruled / Dots / Blank redraws every page immediately.
- [ ] Insert image from the dock shows the image on the page; remove badge deletes it.
- [ ] Insert link opens the URL in a browser; a bad link shows a message, not a crash.
- [ ] Insert audio shows a chip; tapping it plays and pauses.
- [ ] Tapping the mic asks for microphone permission once; denying it shows a message and
      does not crash. Allowing it opens the recording dialog.
- [ ] Record starts only after tapping **Record**, the timer advances while recording, and
      **Stop** moves to review with the recorded duration.
- [ ] Play/pause in review works before saving; **Save to page** adds a Voice note chip
      showing the same duration, and tapping the chip plays it.
- [ ] **Discard** asks for confirmation and deletes the clip; closing the review dialog
      without saving leaves no orphan chip.
- [ ] Deleting a voice note chip asks first; confirming removes the chip and the local
      file. Cancelling keeps both.
- [ ] Force-stop and relaunch: the saved voice note is still on the page and still plays.
- [ ] Export PDF and PNG, save to Downloads, open both files: ink and guides match the
      page, images appear (with rotation, crop, and layer respected), and link/audio/text
      chips appear.
- [ ] Force-stop the app from Settings, reopen: pages, strokes, media, and last page
      survive.
- [ ] Airplane mode: drawing, media, calculator, on-device assistant, and export still
      work; opening an external link or asking a configured model shows a clear error.
- [ ] Settings → Clear library removes all notebooks and imported media.

**Appearance and dock**

- [ ] Settings → Appearance switches Dark / Light / Custom immediately; changing the
      accent recolours buttons, selection, and the tab strip without a restart.
- [ ] Toolbar and Page colour presets apply immediately; a dark page keeps dot/rule guides
      visible, and the paper in the canvas matches the exported PNG/PDF.
- [ ] Save two named themes, change the colours, then Apply each saved theme: all four
      values return, the list survives a force-stop, and Delete removes only that theme.
- [ ] Dock → Floating toolbar detaches the dock; the handle drags it, every control still
      works, and the position is restored after a force-stop and after rotation.
- [ ] Toggling dock sections hides only those controls; the dock still scrolls; unchecking
      the last remaining section is refused with a message instead of silently re-enabling
      everything.
- [ ] Dock → **Dock** (or the button at the end of the floating dock) returns it to the
      bottom edge.

**Images, calculator, assistant**

- [ ] Insert image and **Paste image from clipboard**: both add a photo; the clipboard
      button explains an empty or non-image clipboard instead of crashing.
- [ ] Tap a photo, drag it, and use the corner handle to resize; it stays rectangular and
      on the page.
- [ ] Tap the edit badge: rotation slider and ±90°/Reset work, crop sliders cut the visible
      image without stretching it, aspect buttons resize it, and **Draw over the image**
      moves it beneath the ink.
- [ ] With the photo beneath the ink, the small layers badge selects it; moving, resizing,
      editing, and the check badge work; drawing across the photo leaves ink over it
      (not a blocked stripe).
- [ ] Reset all in the image editor restores rotation, crop, and layer; undo after a whole
      editing session steps back once, not once per slider tick.
- [ ] Export a page with a rotated/cropped image and an under-ink image: the PNG/PDF match
      the screen.
- [ ] Calculator evaluates `12*(3+4)`, `240*15%`, `2^4`, and `sqrt(9)`; malformed input
      shows a message, not a crash. **Insert on page** adds a readable text card that
      survives relaunch and undoes in one step.
- [ ] With no assistant endpoint configured, the Assistant dialog says **On-device only**
      and answers "summary", "outline", "date", and "calc 8*7" without a network request.
- [ ] Saving an `http://` endpoint leaves the assistant unconfigured with an explanation;
      an `https://` endpoint plus key reports **Configured** and never displays the key.
- [ ] **Ask model** with a configured endpoint returns an answer or a readable HTTP error;
      **On device** still works, and **Remove key** returns to the unconfigured state.
- [ ] Airplane mode with a configured endpoint fails gracefully; the local answers still
      work.

## 5. Logs

```bash
adb logcat -s AndroidRuntime:E TileNote:V
```

A crash appears as `FATAL EXCEPTION` with a `dev.tilenote.app` stack. Capture it
verbatim rather than paraphrasing.

## 6. Uninstall

```bash
adb uninstall dev.tilenote.app
```

This removes the app-private library, including the JSON file and its backup.
