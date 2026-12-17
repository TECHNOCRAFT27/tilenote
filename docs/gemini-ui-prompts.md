# Gemini UI and asset prompt pack

Prompts for generating TileNote UI mockups and visual assets with Gemini. They describe the
real M2 interface: its palette, spacing, screens, dialogs, and states.

## How to use these prompts

1. Paste **Prompt 0 (master brief)** first. It fixes the visual language so separate
   generations look like one product.
2. Append **one** screen block per generation. One screen per image gives much better
   fidelity than asking for a whole app in one picture.
3. Ask for **16:10 landscape, 1920×1200** for tablet screens. Use **10:16 portrait,
   1200×1920** only for the compact/portrait screen.
4. Generate three variations, keep the best layout, then refine with a short follow-up
   ("same layout, make the paper larger", "same colours, remove the device frame").
5. Gemini renders long paragraphs unreliably. Keep the copy short and treat any garbled
   text as a layout reference; set final text in Figma, Affinity, or Canva.
6. For assets, ask for a **flat solid background** and cut it out yourself. Image models
   rarely honour real transparency.
7. Add the **negative prompt** at the end of every request.

---

## Prompt 0 — master brief (paste before every screen)

```text
Design a high-fidelity Android tablet UI screenshot for "TileNote", an offline-first
handwritten notebook app. Canvas: 1920x1200, 16:10 landscape, straight-on flat UI,
edge-to-edge, no device frame, no hands, no desk, no perspective, no 3D render. It must
look like a real, shipped Material 3 tablet app screenshot, not concept art or a pitch deck.

PRODUCT
TileNote is a local notebook for handwriting on an Android tablet. The user opens up to
four pages side by side, writes with a stylus or finger, adds photos, links and voice
notes, and exports PDF/PNG. Everything is stored on the device. There is no account, no
cloud, no sync, no telemetry. The optional assistant is off by default.

VISUAL LANGUAGE
- Mood: calm, precise, premium stationery. Graphite chrome, one violet accent, warm paper.
  Quiet and utilitarian, not playful, not neon, not glassy.
- Dark theme (default): app base #0A0C11, panel #121620, raised surface #1A202B,
  hairline divider #2A3140, primary text #E9ECF4, muted text #9BA3B6, faint text #6B7387.
- Accent violet #A08CFF. Ink violet #5B45E0. Warm paper #F4EFE3, paper edge #D8CFBD.
  Danger #FF9B9B. Success #8FD3B6.
- Light theme when requested: base #F1F3F8, panel #FBFCFF, raised #E7EBF3,
  hairline #D4DAE6, text #1A2030, muted #5C6577, faint #8A93A5.
- Typography: screen titles and section headings use a warm serif (Noto Serif or Source
  Serif), semibold. UI labels, lists, buttons and fields use a clean sans (Roboto or
  Inter). Serif sizes 34/26/20; sans 17/15/16/14/12; small labels 10.5-13 with slight
  letter spacing. No all-caps headings except tiny section labels.
- Shape and chrome: corner radii 7-12 for controls, 16-18 for floating cards and the
  floating dock, 8 for page tiles. 1px hairline borders. No heavy shadows; only a very
  soft shadow under the paper sheet. No gradients, no glows, no blur, no glassmorphism.
- Icons: hand-built monoline icons on a 24x24 grid, 1.7px stroke, round caps and joins,
  no filled icon buttons, no Material filled icons. Tint them muted grey, accent violet
  when selected.
- Touch: every control is at least 44-48px. Nothing is tiny or decorative-only.
- Layout: 64px left navigation rail; 208px folders column; 296px pages column; 54px top
  bar; 46px page-panel header; 66px bottom tool dock; 6-8px gutters.
- Realistic content: short notebook names such as Biology, Maths, History; page titles
  such as Organelles, Mitosis, Vectors. Handwriting must look like actual tablet ink with
  slight pressure variation, not a handwriting font, and must sit naturally on the paper.

GLOBAL RULES
- Straight-on orthographic UI. Crisp 1x pixel edges. No tilted tablet, no room, no props.
- No extra logos, no watermark, no device brand, no Android navigation bar clutter.
- Text must be short, legible and spelled correctly. Prefer fewer, larger labels.
- Keep the exact colour roles above. Do not invent a second accent colour.
- Do not add features that are not listed: no cloud icons, no avatars, no chat bubbles,
  no AI sparkles, no social buttons, no bottom mobile tab bar.
```

---

## Screen prompts

### S1 — First launch, empty library (wide, dark)

```text
Using the master brief, design the first-launch empty state of TileNote on a 16:10
Android tablet.

LAYOUT
Full wide shell: 64px left rail, 208px Folders column, 296px Pages column, then the large
empty workspace.

LEFT RAIL
Top: a 40px rounded-square logo tile in deep violet-deep (#2A2140) with a serif "T" in
off-white. Below it, icon+label items stacked vertically: Notes (selected, violet wash
pill), Folders, Pages, Settings. At the bottom: Focus, then a tiny muted "M2" label.

FOLDERS COLUMN
Header "Folders" in serif, subtitle "0 notebooks · 0 pages", a violet plus button on the
right. One row "All notes" with a library icon and count 0, selected with a 2px violet
left bar and violet wash background. Below it, muted helper text: "No notebooks yet.
Create one to start writing." Footer with a small green dot and "Local files · no cloud".

PAGES COLUMN
Header "Pages", subtitle "0 notebooks". Two icon buttons: new notebook and new page.
A rounded search field with a search icon and placeholder "Search notebooks and pages".
Below the divider, a centered empty block: serif "No notebooks yet", body "Create a
notebook, then write on its pages.", and a violet text button "New notebook". Footer
"No page open".

WORKSPACE
Warm off-white page area is empty. Centered: a small illustration of a 120x150 paper
sheet with a dot grid and one loose violet ink stroke, then serif "Nothing open yet",
a two-line muted description, and an outlined violet button "New notebook". Keep lots of
negative space. The tool dock is absent because no page is open.

Show that this is a quiet, ready-to-start notebook, not a dashboard.
```

### S2 — Writing workspace, one page open (wide, dark) — hero screen

```text
Using the master brief, design the main writing screen of TileNote on a 16:10 Android
tablet. This is the hero screenshot.

LAYOUT
64px rail, 208px Folders, 296px Pages, then the workspace. Workspace has a 54px top bar,
a 46px page-panel header, the paper stage, and a 66px bottom tool dock.

RAIL
Serif "T" logo tile at top. Notes selected. Folders and Pages shown as active toggles.
Settings below. Focus at the bottom, "M2" micro-label.

FOLDERS
"Folders" serif title, "4 notebooks · 23 pages" subtitle, violet plus. Rows: All notes 4
(selected, violet left bar), Biology 2, Maths 1, History 1. Footer green dot
"Local files · no cloud".

PAGES
"Pages" serif title, subtitle "Cell Biology · 12 pages". Search field empty. Selected
notebook header "Cell Biology" with "Biology · 12 pages", a 3px violet left bar and raised
background. Expanded page rows with two-digit numbers: 01 Organelles (selected, violet
wash), 02 Mitosis, 03 Membrane transport, 04 Photosynthesis. Each row has a subtle split
icon and a three-dot menu. Footer "Page 1 of 12".

TOP BAR
Left: notebook title "Cell Biology" in sans 15, below it "Page 1 · Organelles" in 10.5
muted. Right: three small text chips "Auto" (selected violet wash), "Main", "Grid"; then a
zoom-out icon, a thin violet slider, "100%" label, zoom-in icon, reset icon, and a focus
icon.

PAGE PANEL
Floating rounded 8px panel with a 1.5px violet border because it is focused. Header:
"Cell Biology · 1/12" tiny muted, "Organelles" in 15 semibold. Right: split, maximise,
close icons. Body: a warm #F4EFE3 A4-proportioned paper sheet (1240x1754 ratio) with a
subtle dot grid, centered on the dark base with a soft shadow. On the paper: realistic
handwritten biology notes, a labelled cell diagram in graphite ink, a violet heading, and
one yellow highlighter stroke. Ink must look like tablet ink, slightly imperfect, with
natural line weight.

TOOL DOCK
Docked along the bottom, panel #121620, 1px top hairline. Left to right: Pen (selected,
violet wash, violet icon), Pencil, Highlighter, Eraser, thin divider; three size dots and
a short thickness slider with a live dot preview, text "Pen · 2.4"; eight ink swatches
(graphite, violet, indigo, teal, forest, ochre, coral, rose) plus a custom colour dot with
a small plus; a divider; undo and redo; image, paste, link, audio, microphone icons; an
export icon; calculator and assistant icons; a divider; a drag/float icon at the end.
All icons monoline, muted, with the selected tool in violet.

The composition should feel spacious and focused, with the paper as the brightest object.
```

### S3 — Two pages side by side with the tab strip (wide, dark)

```text
Using the master brief, design the two-panel Auto-Tile state of TileNote on a 16:10
Android tablet.

LAYOUT
Keep the same rail, folders and pages columns. The workspace shows a 38px tab strip under
the top bar, then two equal page panels side by side with a 6px gutter and a thin
draggable split handle.

TAB STRIP
Two small tabs: "Organelles" selected (violet wash, violet text) with a tiny close x, and
"Mitosis" unselected (raised grey). A 28px plus button after them. Tabs are compact,
rounded 7px, no browser-style trapezoids.

PANELS
Left panel is focused: 1.5px violet border, violet 2px accent line at the very top. Header
"Cell Biology · 1/12" and "Organelles". Right panel is inactive: 1px hairline, muted
title "Cell Biology · 2/12" and "Mitosis". Each header has split, maximise and close
icons. Left paper shows the cell diagram. Right paper shows a clean handwritten mitosis
sequence with four small sketches and short labels.

TOP BAR
Same title and "Page 1 · Organelles". Auto/Main/Grid chips with Auto selected. Zoom at
100%. Focus icon. The tab strip makes it obvious that two pages are open.

DOCK
Same bottom dock as the hero screen. Keep it identical, not a variant.

Show that the split is for comparing two pages, not for mobile multitasking.
```

### S4 — Four-page grid / Auto-Tile board (wide, dark)

```text
Using the master brief, design TileNote with four pages open in its Auto-Tile workspace,
16:10 Android tablet.

LAYOUT
Rail, folders and pages columns stay. Workspace has the top bar with Auto selected and a
4-tab strip. Under it, a 2x2 grid of four page panels with 6px gutters and thin split
handles. One panel is focused with a violet border and accent line.

PANELS
1 "Organelles" (focused) with the cell diagram.
2 "Mitosis" with four sketch stages.
3 "Vectors" maths page with a coordinate grid and handwritten vector arrows.
4 "Trigonometry" with a unit circle and short formulas.
Each header keeps the notebook/page line, split, maximise and close. The paper is the
same warm stock with dot grids. Ink colours stay graphite, violet, teal and ochre.

TOP BAR
Notebook title "Revision board" or "Cell Biology". Auto/Main/Grid chips, zoom at 75%,
focus icon. The 4-tab strip shows all four pages, active tab violet.

DOCK
Same dock. Keep controls touch-sized even in the denser layout.

The image should communicate "study desk with four pages visible at once", calm and
ordered, not a cluttered dashboard.
```

### S5 — Full-screen focus mode (wide, dark)

```text
Using the master brief, design TileNote in full-screen writing mode on a 16:10 Android
tablet.

LAYOUT
The navigation rail, folders and pages columns are hidden. The workspace fills the whole
screen. Keep the 54px top bar, the tab strip if more than one page is open, one large
centered page, and the 66px bottom dock.

TOP BAR
Left: "Cell Biology" and "Page 1 · Organelles". Right: Auto/Main/Grid chips, zoom cluster
at 100%, and the focus icon shown selected in violet. No back arrow on a wide screen.

PAGE
One large A4-proportioned warm paper sheet, centered, with a slightly larger margin around
it. Dot grid. The cell diagram and handwriting are larger and more detailed than in the
tiled view. Soft shadow. The paper is the clear focal point.

DOCK
Same bottom dock, fully visible. The float control can be shown as an option.

No side columns at all. The screen should feel like putting a single sheet of paper on a
clean desk. Do not add a black letterbox or a mobile status bar.
```

### S6 — Portrait / compact mode (10:16, dark)

```text
Using the master brief, design the compact portrait layout of TileNote on a 10:16 Android
tablet (1200x1920 portrait).

LAYOUT
Only the 64px rail and the full-width Pages column are visible. Folders are hidden. The
workspace is not shown yet.

PAGES
Header "Pages", subtitle "Cell Biology · 12 pages". New notebook and new page icons.
Search field. Selected notebook "Cell Biology" with page rows 01 Organelles (selected),
02 Mitosis, 03 Membrane transport, 04 Photosynthesis. Footer "Page 1 of 12".

RAIL
Same logo, Notes, Settings, Focus. Folders/Pages toggles can be omitted in this narrow
state.

SECOND STATE (optional, same image as a small inset or second panel)
When a page is opened, show only the workspace with a back arrow at the left of the top
bar, the zoom cluster, and the bottom dock. A small "Back to pages" arrow is the only
navigation chrome.

Keep the portrait composition airy. No phone-style bottom navigation bar.
```

### S7 — Settings screen (dark) — long form

```text
Using the master brief, design the Settings screen of TileNote on a 16:10 Android tablet.

LAYOUT
Full screen, dark base. A 60px header with a back arrow and serif "Settings", then a
centered single column max 760px wide, 24px padding, 20px between cards. The column
scrolls; show the top of the page and let the last card fade at the fold.

CARDS (top to bottom)
1. PAPER. Serif section vibe but tiny violet label "PAPER". Body: "Every page uses the
same guide..." Three selectable paper previews side by side: Dots selected (violet border
and wash), Ruled, Blank. Each preview is a small warm paper thumbnail with the pattern and
a label underneath.
2. APPEARANCE. Tiny violet label. Body text. "Mode" label with three chips: Dark
(selected), Light, Custom. Helper line under. "Accent" with eight round-square swatches:
violet #A08CFF selected, then indigo, teal, forest, ochre, coral, rose, slate. "Toolbar"
with a "follow panel" swatch plus seven dark/light toolbar swatches. "Page" with six warm
and cool paper swatches. A divider. "Saved themes": one named theme row with a small
accent square, name "Warm study", Apply and Delete text buttons; a "Theme name" field and
a disabled-looking Save button.
3. TOOL DOCK. A checked "Floating toolbar" row with detail "Drag it by its handle. The
position is remembered." Then six checked rows: Tools, Size, Colour, History, Media,
Export, Extras (show a sensible subset, all as violet checkboxes, not Material switches).
4. ASSISTANT (OPTIONAL). Body explaining on-device answers and the opt-in HTTPS endpoint.
Three fields: "HTTPS endpoint" placeholder https://api.example.com/v1/chat/completions,
"API key" masked, "Model". Buttons "Save assistant settings" and "Remove key". Status
line with a muted dot: "Not configured · on-device assistant only."
5. STORAGE. Monospace path "/data/user/0/dev.tilenote.app/files/tilenote/library.json",
"4 notebooks · 23 pages · saved after every change", and a red outlined "Clear library"
button with helper text.
6. WORKSPACE. Read-only rows: Panels, Layout, Undo, Zoom, Sidebars, Theme, Dock, Tools,
each with a short value on the right.
7. ABOUT. Version 0.2.0 · M2, Licence GPL-3.0-or-later, Drawing Custom Android View,
Shell Jetpack Compose, and a short privacy paragraph. Tiny centered footer.

Use serif only for the screen title; card content is sans. Controls are touch-sized.
```

### S8 — Settings, light theme variant

```text
Using the master brief, regenerate the Settings screen in the light theme. Same layout and
same cards, but base #F1F3F8, cards #FBFCFF, raised #E7EBF3, hairlines #D4DAE6, text
#1A2030, muted #5C6577. Keep the violet accent #A08CFF, warm paper thumbnails #F4EFE3,
and the same selected states. The light version must feel like warm paper and slate, not a
clinical white admin panel.
```

### S9 — Tool dock close-up: docked and floating

```text
Using the master brief, design a component showcase of the TileNote tool dock on a dark
16:10 canvas, two states stacked with generous spacing.

STATE A - DOCKED
Full-width 66px bar, panel #121620, 1px top hairline. Group order: Pen (selected),
Pencil, Highlighter, Eraser | three size dots + thickness slider + "Pen · 2.4" |
8 ink swatches + custom colour | undo, redo | image, paste, link, audio, mic | export |
calculator, assistant | float. Thin dividers between groups. All icons 1.7px monoline,
muted; selected tool violet wash and violet icon.

STATE B - FLOATING
The same dock inside a 660px rounded 16px card with a 1px violet 50% border and a soft
shadow. A 26px drag handle strip along the top in toolbar colour, with a small drag icon
and the label "Tools · drag to move". The dock content is identical, not a reduced
version. Place it over a dimmed page background so it reads as floating.

Add small annotation arrows only if they help explain grouping; do not turn it into a
marketing infographic.
```

---

## Dialog and component prompts

### D1 — Image editor

```text
Using the master brief, design the "Edit image" dialog for TileNote on a dark tablet
canvas. Centered Material dialog, panel #121620, 20px radius, max width 560px.

CONTENT
Title "Edit image" in serif 20. Small muted label "Figure 2 · cell membrane".
Section label "Rotation · 24°" in violet, a thin violet slider, and three text buttons
"−90°", "+90°", "Reset".
Divider. Section label "Crop" in violet. Four compact sliders labelled Left, Top, Right,
Bottom, each with a percentage on the right.
Divider. Section label "Aspect ratio" in violet. Four pill buttons: 1:1, 4:3, 3:4, 16:9.
Divider. A checked row "Draw over the image" with subtitle "Puts the photo beneath the ink
layer." Violet checkbox, not a Material switch.
Footer: text button "Reset all" on the left, "Done" in violet on the right.

Behind the dialog, dim the page and show a selected photo with a violet 2px border and
four small violet badges: edit top-left, resize bottom-right, remove top-right, deselect
check bottom-left. The dialog should look practical, like a precision tool, not a photo
filter app.
```

### D2 — Voice note dialog (three states)

```text
Using the master brief, design three states of the TileNote "Record a voice note" dialog
as a clean 3-panel component sheet on a dark canvas. Same dialog width and styling in all
three.

STATE 1 - READY
Title "Record a voice note". Body: "The microphone records into this page's private media
storage. Nothing is uploaded." Large status "Ready". Footer: "Close" muted on the left,
"Record" violet on the right.

STATE 2 - RECORDING
Title "Recording". A small red dot and "Recording · 0:14" in the danger colour. A subtle
live waveform or level meter in violet/grey. Footer: "Cancel" muted, "Stop" in white.

STATE 3 - READY TO SAVE
Title "Voice note ready". Body "Recorded 0:42. Save the clip to this page, or discard it."
Large duration "0:42". Footer: "Play" muted and "Discard" in danger on the left,
"Save to page" violet on the right.

No cloud upload icon, no share icon, no transcription UI. It is a local recorder.
```

### D3 — Calculator

```text
Using the master brief, design the TileNote "Calculator" dialog on a dark tablet canvas.
Centered dialog, max width 520px.

CONTENT
Title "Calculator" serif. Muted helper: "Evaluated on this device. Supports + − × ÷,
powers, brackets, percent, pi, and functions such as sqrt, sin, log." An outlined
expression field labelled "Expression" containing "12*(3+4)". Below it, a large result
"= 84" in serif. Three small raised quick-expression chips: "12*(3+4)", "15% of 240",
"sqrt(2)". Footer: "Close" muted on the left, "Insert on page" violet on the right.

No keypad grid, no history list, no currency or unit conversion. It is a small expression
evaluator that can place a text card on the page.
```

### D4 — Assistant (two states)

```text
Using the master brief, design two states of the TileNote "Assistant" dialog side by side
on a dark canvas.

STATE 1 - ON-DEVICE ONLY (unconfigured)
Title "Assistant". A raised status strip with a violet assistant icon: "On-device only"
and "No endpoint configured. Counts, outline, date and sums work offline." A multi-line
question field labelled "Ask about this page" with placeholder "summary · outline · date ·
calc 8*7". Footer: "Ask on device" violet, "Close" muted. No key field here.

STATE 2 - CONFIGURED
Same dialog, status strip now "External model · api.example.com" with the helper "Only
this question and page details are sent, over HTTPS." The question field contains
"Summarise this page in three bullets." A bordered answer card below with three short
bullets and a violet text button "Insert on page". Footer: "Ask model" violet, "On device"
and "Close" muted.

Keep it plain and honest. No sparkle icons, no chat avatars, no typing dots, no fake
streaming. It is a utility, not a chatbot character.
```

### D5 — Custom ink colour picker

```text
Using the master brief, design the TileNote "Custom ink colour" dialog on a dark tablet
canvas. Centered dialog, max width 520px.

CONTENT
Title "Custom ink colour". A 36px circular colour preview in violet next to the hex value
"#5B45E0". Three labelled sliders: Hue 0-360°, Saturation 0-100%, Brightness 0-100%, each
with a violet track and a value on the right. A checked row "Keep in the dock palette"
with a violet checkbox. Footer: "Cancel" muted, "Use colour" violet.

Behind it, dim the tool dock with eight ink swatches and a custom-colour dot that has a
small plus. Show that this extends the fixed palette rather than replacing it.
```

### D6 — Link, rename and export menus

```text
Using the master brief, design a small component sheet of three TileNote overlays on a
dark tablet canvas, evenly spaced.

1. INSERT LINK DIALOG. Title "Insert link". Two outlined fields: "Address" with
placeholder "example.com" and "Label (optional)". Footer "Cancel" muted, "Insert" violet.
2. RENAME DIALOG. Title "Rename page". One outlined field containing "Organelles" with a
violet cursor. Footer "Cancel" muted, "Save" violet.
3. EXPORT MENU. A small raised dropdown anchored under an export icon, two items:
"Export PDF" and "Export PNG". Rounded 12px, 1px hairline, no icons needed.

All three use the same panel colour, hairline borders, violet focus, and 44px+ touch
targets. Keep them plain and consistent.
```

### D7 — On-page annotation components

```text
Using the master brief, design a component sheet of TileNote page annotations on a warm
#F4EFE3 paper sheet, 16:10 canvas, generous spacing.

COMPONENTS
1. SELECTED IMAGE. A photo of a cell diagram with a 2px violet border and four 22px violet
badges: edit (top-left), resize (bottom-right), remove (top-right, dark circle), deselect
check (bottom-left). Slight violet corner accents.
2. UNDER-INK IMAGE, UNSELECTED. The same photo in a muted state with a single small dark
layers badge at the top-left and a note that ink can be drawn across it. No violet border.
3. AUDIO CARD. A rounded 10px lilac card with a violet play circle, "Voice note · 0:42",
and a small remove x. Looks like a physical memo chip.
4. LINK CARD. A warm cream card with a violet link circle, "Mitosis — Khan Academy", and a
remove x. Clickable, not a full browser preview.
5. TEXT CARD. A small warm paper card with "12 × (3+4) = 84" in compact sans, thin ochre
border, remove x. It is a result note, not a sticky note with a pin.

Show ink strokes crossing the under-ink photo to make the layering obvious. Keep cards
small, flat and integrated with the paper, never glossy or 3D.
```

---

## Asset prompts

### A1 — Launcher icon

```text
A flat vector app icon for "TileNote", an offline handwritten notebook. 1024x1024, centered
with 20% padding. Deep graphite #121620 rounded-square background. In the center, a warm
paper #F4EFE3 tile with a subtle dot grid #D8CFBD, slightly offset like a sheet on a desk.
On the paper, a single confident violet #A08CFF brush stroke forms a minimal "T" or a pen
nib, with one small graphite stroke beneath it. Crisp edges, flat colours, no gradient, no
glow, no 3D, no text other than the T shape, no device frame. Adaptive-icon friendly:
important shapes inside the central 66% safe zone.
```

### A2 — Notification / monochrome icon

```text
A single-colour monochrome Android notification icon for TileNote. 24x24 grid, pure white
on transparent or flat black, 1.8px stroke, round caps. A simple paper sheet with a folded
corner and one diagonal ink stroke forming a T. No background, no colour, no small details
that disappear at 24px. Vector, crisp, centered.
```

### A3 — Wordmark

```text
A wordmark for "TileNote" in a warm, slightly editorial serif, semibold, off-white
#E9ECF4 on a deep graphite #0A0C11 background. To the left, a small 4-tile glyph: one
violet #A08CFF tile and three warm paper tiles arranged like a notebook grid. Flat vector,
generous spacing, no tagline, no gradient, no 3D. Keep the letterforms simple and legible.
```

### A4 — Empty-state illustration

```text
A minimal flat illustration of a single sheet of warm paper #F4EFE3 with a subtle dot grid
#D8CFBD, floating at a slight angle on a deep graphite #0A0C11 background. One loose,
confident violet #A08CFF ink stroke curves across the page, and a small graphite pen line
starts beside it. Soft shadow under the paper only. No characters, no clouds, no lightbulb,
no clip art. Calm, premium stationery mood. 120x150 proportion, centered, lots of negative
space.
```

### A5 — Paper textures

```text
A seamless A4-proportioned paper texture for a handwriting app. 1240x1754, warm off-white
#F4EFE3, very subtle paper grain at 3-5% opacity, no stains, no folds, no shadows.
DOT VERSION: an even dot grid in #D8CFBD, dots about 2px, spacing 31px, 31px margins.
RULED VERSION: horizontal rules #DCD3C2 every 58px starting 96px from the top, with a thin
muted rose margin line at 74px from the left edge.
BLANK VERSION: just the warm grain.
Flat, top-down, evenly lit, no perspective, no text, no handwriting. Tileable horizontally
for the ruled and dot versions.
```

### A6 — Monoline icon set

```text
A consistent monoline icon set for a tablet notebook app, on a 24x24 grid, 1.7px stroke,
round caps and joins, no fills except small dots. Colour #E9ECF4 on a flat #121620
background, 8 icons per row with even spacing.
Icons: pen, pencil, highlighter, eraser, undo, redo, split panel, maximise, focus,
image, paste, link, audio, microphone, export, calculator, assistant, notebook, page,
folder, search, library, settings, zoom in, zoom out, reset, rotate, crop, layers, drag,
dock. Keep visual weight identical across all icons; avoid Material Symbols or Font
Awesome styling. Flat vector, crisp, no shadows.
```

### A7 — Marketing hero (optional)

```text
A premium product hero image: a slim 11-inch Android tablet in landscape on a warm,
uncluttered desk, seen from a slight three-quarter angle, with the TileNote dark writing
screen glowing softly. On screen: the warm paper page, violet accents, graphite dock.
Around the tablet: a stylus, a closed paper notebook, a cup of coffee out of focus. Warm
window light, shallow depth of field, calm study atmosphere. The UI must stay legible and
undistorted. No hands, no logos, no cables, no clutter.
```

### A8 — Theme triptych (optional)

```text
Three 16:10 Android tablet screens side by side, same TileNote workspace layout, showing
the three appearance modes.
LEFT: Dark, base #0A0C11, panel #121620, warm paper.
MIDDLE: Light, base #F1F3F8, panel #FBFCFF, warm paper.
RIGHT: Custom, deep aubergine toolbar #2B2338 with violet accent and a cool paper #E9EEF8.
Keep the paper, dock, page panel and tab strip in identical positions so only the palette
changes. No device frames, no labels, no gradients.
```

---

## Negative prompt (append to any request)

```text
Avoid: gradients, glows, neon, glassmorphism, heavy drop shadows, 3D renders, skeuomorphic
leather, glossy plastic, stock-photo people, hands, faces, clouds, AI sparkles, chat
avatars, social icons, cloud sync icons, bottom mobile tab bars, browser chrome, device
frames, brand logos, watermarks, lorem ipsum, gibberish text, tiny unreadable UI, multiple
accents, purple-blue gradient buttons, rounded phone-shaped screens, perspective tilt,
clutter, excessive decoration.
```

---

## Consistency checklist before accepting an image

- Dark surfaces are #0A0C11 / #121620 / #1A202B, not blue-black or pure black.
- One accent only: #A08CFF. Ink violet #5B45E0 appears in ink, not in chrome.
- Paper is warm #F4EFE3, not white or yellow legal pad.
- Serif appears only in screen titles and section headings.
- Icons are thin monoline, not filled Material glyphs.
- Rail 64, folders 208, pages 296, top bar 54, dock 66. Proportions look like a tablet,
  not a stretched phone.
- The page is the brightest, largest object in the workspace.
- No feature appears that TileNote does not have: no cloud, accounts, sync, chat bubbles,
  lasso, layers panel, page thumbnails grid, or mobile bottom nav.
```
