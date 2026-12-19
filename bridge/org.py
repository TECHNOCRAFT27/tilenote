"""The TileNote virtual office org chart: seven departments and thirty agent seats.

This is intentionally plain data so the backend, the dashboard, the demo simulator and
the tests all describe the same office. IDs are stable; a real worker reports progress
against its own seat id (for example `a07` for the Android UI lead).
"""

from __future__ import annotations

DEPARTMENTS = [
    {"id": "exec", "name": "Executive", "color": "#f5b942", "room": "Boardroom"},
    {"id": "design", "name": "Product & Design", "color": "#ef7aa8", "room": "Design Studio"},
    {"id": "android", "name": "Android UI", "color": "#a08cff", "room": "Compose Lab"},
    {"id": "desktop", "name": "Desktop & Bridge", "color": "#5bc8f5", "room": "Bridge Bay"},
    {"id": "core", "name": "Core & Storage", "color": "#63d3a6", "room": "Core Vault"},
    {"id": "qa", "name": "QA & Release", "color": "#ff9b6b", "room": "Test Kitchen"},
    {"id": "ops", "name": "Agent Ops", "color": "#c4b5fd", "room": "Ops Corner"},
]

# status: idle | working | meeting | review | blocked | done | coffee
AGENTS = [
    # --- Executive ---------------------------------------------------------------
    dict(id="a01", name="Ada", role="Chief of Staff", department="exec", level=0, managerId=None,
         seniority="lead", desk=0, status="idle", task="", progress=0.0, mood="calm", xp=0),
    dict(id="a02", name="Lin", role="Delivery Lead", department="exec", level=1, managerId="a01",
         seniority="lead", desk=1, status="idle", task="", progress=0.0, mood="calm", xp=0),
    # --- Product & Design --------------------------------------------------------
    dict(id="a03", name="Mira", role="Product Designer", department="design", level=1, managerId="a02",
         seniority="lead", desk=0, status="idle", task="", progress=0.0, mood="curious", xp=0),
    dict(id="a04", name="Juno", role="UX Researcher", department="design", level=2, managerId="a03",
         seniority="mid", desk=1, status="idle", task="", progress=0.0, mood="curious", xp=0),
    dict(id="a05", name="Theo", role="Interaction Designer", department="design", level=2, managerId="a03",
         seniority="mid", desk=2, status="idle", task="", progress=0.0, mood="calm", xp=0),
    dict(id="a06", name="Sana", role="Visual Designer", department="design", level=2, managerId="a03",
         seniority="mid", desk=3, status="idle", task="", progress=0.0, mood="calm", xp=0),
    # --- Android UI --------------------------------------------------------------
    dict(id="a07", name="Kavi", role="Android UI Lead", department="android", level=1, managerId="a02",
         seniority="lead", desk=0, status="idle", task="", progress=0.0, mood="focused", xp=0),
    dict(id="a08", name="Nia", role="Compose Engineer", department="android", level=2, managerId="a07",
         seniority="mid", desk=1, status="idle", task="", progress=0.0, mood="focused", xp=0),
    dict(id="a09", name="Ollie", role="Theme & Typography", department="android", level=2, managerId="a07",
         seniority="mid", desk=2, status="idle", task="", progress=0.0, mood="calm", xp=0),
    dict(id="a10", name="Priya", role="Canvas & Gestures", department="android", level=2, managerId="a07",
         seniority="senior", desk=3, status="idle", task="", progress=0.0, mood="focused", xp=0),
    dict(id="a11", name="Marco", role="Accessibility", department="android", level=2, managerId="a07",
         seniority="mid", desk=4, status="idle", task="", progress=0.0, mood="calm", xp=0),
    dict(id="a12", name="Yuki", role="Motion & Polish", department="android", level=2, managerId="a07",
         seniority="mid", desk=5, status="idle", task="", progress=0.0, mood="calm", xp=0),
    # --- Desktop & Bridge --------------------------------------------------------
    dict(id="a13", name="Rowan", role="Desktop & Bridge Lead", department="desktop", level=1, managerId="a02",
         seniority="lead", desk=0, status="idle", task="", progress=0.0, mood="focused", xp=0),
    dict(id="a14", name="Sora", role="PWA Engineer", department="desktop", level=2, managerId="a13",
         seniority="mid", desk=1, status="idle", task="", progress=0.0, mood="curious", xp=0),
    dict(id="a15", name="Dev", role="REST & Storage Engineer", department="desktop", level=2, managerId="a13",
         seniority="senior", desk=2, status="idle", task="", progress=0.0, mood="focused", xp=0),
    dict(id="a16", name="Ines", role="Notes Viewer Engineer", department="desktop", level=2, managerId="a13",
         seniority="mid", desk=3, status="idle", task="", progress=0.0, mood="curious", xp=0),
    dict(id="a17", name="Tomas", role="Sync Client Engineer", department="desktop", level=2, managerId="a13",
         seniority="mid", desk=4, status="idle", task="", progress=0.0, mood="focused", xp=0),
    # --- Core & Storage ----------------------------------------------------------
    dict(id="a18", name="Elif", role="Core Architect", department="core", level=1, managerId="a02",
         seniority="lead", desk=0, status="idle", task="", progress=0.0, mood="focused", xp=0),
    dict(id="a19", name="Bo", role="Schema & Codec", department="core", level=2, managerId="a18",
         seniority="mid", desk=1, status="idle", task="", progress=0.0, mood="calm", xp=0),
    dict(id="a20", name="Ana", role="Atomic Store", department="core", level=2, managerId="a18",
         seniority="mid", desk=2, status="idle", task="", progress=0.0, mood="calm", xp=0),
    dict(id="a21", name="Rami", role="Ink & Eraser Geometry", department="core", level=2, managerId="a18",
         seniority="mid", desk=3, status="idle", task="", progress=0.0, mood="focused", xp=0),
    dict(id="a22", name="Cleo", role="Calculator & Assistant", department="core", level=2, managerId="a18",
         seniority="mid", desk=4, status="idle", task="", progress=0.0, mood="curious", xp=0),
    # --- QA & Release ------------------------------------------------------------
    dict(id="a23", name="Wren", role="QA Lead", department="qa", level=1, managerId="a02",
         seniority="lead", desk=0, status="idle", task="", progress=0.0, mood="focused", xp=0),
    dict(id="a24", name="Otto", role="Unit Test Engineer", department="qa", level=2, managerId="a23",
         seniority="mid", desk=1, status="idle", task="", progress=0.0, mood="calm", xp=0),
    dict(id="a25", name="Hana", role="Device Tester", department="qa", level=2, managerId="a23",
         seniority="mid", desk=2, status="idle", task="", progress=0.0, mood="curious", xp=0),
    dict(id="a26", name="Felix", role="Docs & ADR", department="qa", level=2, managerId="a23",
         seniority="mid", desk=3, status="idle", task="", progress=0.0, mood="calm", xp=0),
    # --- Agent Ops ---------------------------------------------------------------
    dict(id="a27", name="Vera", role="Office Manager", department="ops", level=1, managerId="a01",
         seniority="lead", desk=0, status="idle", task="", progress=0.0, mood="cheerful", xp=0),
    dict(id="a28", name="Milo", role="Protocol Steward", department="ops", level=2, managerId="a27",
         seniority="mid", desk=1, status="idle", task="", progress=0.0, mood="calm", xp=0),
    dict(id="a29", name="Tala", role="Demo Simulator", department="ops", level=2, managerId="a27",
         seniority="mid", desk=2, status="idle", task="", progress=0.0, mood="cheerful", xp=0),
    dict(id="a30", name="Echo", role="Telemetry Keeper", department="ops", level=2, managerId="a27",
         seniority="mid", desk=3, status="idle", task="", progress=0.0, mood="calm", xp=0),
]

DEPARTMENTS += [
    {"id": "ux", "name": "UX & Learning", "color": "#f472b6", "room": "UX Atelier"},
    {"id": "playtest", "name": "Experience QA", "color": "#fb7185", "room": "Playtest Studio"},
    {"id": "labs", "name": "Innovation Lab", "color": "#facc15", "room": "Idea Foundry"},
]

# Thirty more seats added for the friction-reduction, tutorial and testing swarm.
_EXTRA_SEATS = [
    ("ux", "a31", "a03", "Maya", "UX & Learning Lead", [
        ("Leo", "Onboarding Designer"), ("Aria", "Tutorial Writer"), ("Sam", "Icon & Label Designer"),
        ("Nori", "Glass Theme Designer"), ("Bea", "Empty State Designer"), ("Kai", "Tooltip & Help Writer"),
        ("Rosa", "Accessibility Researcher"), ("Finn", "First-Run Tester"), ("Uma", "Elder Usability Tester"),
    ]),
    ("playtest", "a41", "a23", "Idris", "Experience QA Lead", [
        ("Lina", "Usability Tester"), ("Owen", "Delete & Recovery Tester"), ("Zara", "Mobile Regression Tester"),
        ("Noah", "Desktop PWA Tester"), ("Pia", "File Exchange Tester"), ("Luc", "Offline Tester"),
        ("Mina", "Touch Gesture Tester"), ("Ravi", "Performance Tester"), ("Tess", "Friction Auditor"),
    ]),
    ("labs", "a51", "a01", "Noor", "Innovation Lab Lead", [
        ("Eli", "Daily Journal Concepts"), ("Suki", "Sketchbook Ideas"), ("Arjun", "Classroom Use Cases"),
        ("Lena", "Recipe & Planner Concepts"), ("Mateo", "Voice & Audio Notes"), ("Ivy", "Smart Templates"),
        ("Omar", "Print & Export Ideas"), ("Tara", "Habit & Wellbeing"), ("Remy", "Productivity Research"),
    ]),
]
_CODES = {"a31": 31, "a41": 41, "a51": 51}
_LEAD_ROLES = {"ux": "UX & Learning Lead", "playtest": "Experience QA Lead", "labs": "Innovation Lab Lead"}
for _dept, _lead_id, _manager, _lead_name, _lead_role, _members in _EXTRA_SEATS:
    AGENTS.append(dict(id=_lead_id, name=_lead_name, role=_lead_role or _LEAD_ROLES[_dept],
                       department=_dept, level=1, managerId=_manager, seniority="lead", desk=0,
                       status="idle", task="", progress=0.0, mood="curious", xp=0))
    for _i, (_name, _role) in enumerate(_members, start=1):
        AGENTS.append(dict(id=f"a{_CODES[_lead_id] + _i:02d}", name=_name, role=_role, department=_dept,
                           level=2, managerId=_lead_id, seniority="mid", desk=_i,
                           status="idle", task="", progress=0.0, mood="calm", xp=0))

# Thirty UX / QA / innovation sub-agents added for the friction-reduction pass. Each drives a
# real 60-seat office seat and streams proof cards to the dashboard every 3 seconds.
SWARM = [
    ("a31", "ux-learning-lead", "UX & Learning Lead", ["Mapping first-run friction points", "Prioritising 6-step tutorial", "Reviewing friendly copy & icons"]),
    ("a32", "onboarding-designer", "Onboarding Designer", ["Designing first-run help modal", "Simplifying notebook creation", "Checking empty-state guidance"]),
    ("a33", "tutorial-writer", "Tutorial Writer", ["Writing plain-language tutorial", "Adding example for every tool", "Testing steps with a beginner"]),
    ("a34", "icon-label-designer", "Icon & Label Designer", ["Pairing every icon with a label", "Checking familiar pen/eraser shapes", "Auditing unclear toolbar buttons"]),
    ("a35", "glass-theme-designer", "Glass Theme Designer", ["Building dark glass surfaces", "Tuning blur, depth & highlight", "Balancing contrast on paper pages"]),
    ("a36", "empty-state-designer", "Empty State Designer", ["Improving empty library card", "Guiding users to first page", "Adding friendly next actions"]),
    ("a37", "tooltip-writer", "Tooltip & Help Writer", ["Writing hover tips with examples", "Adding keyboard shortcut hints", "Checking tooltip positioning"]),
    ("a38", "accessibility-researcher", "Accessibility Researcher", ["Checking focus & keyboard paths", "Verifying reduced-motion support", "Reviewing contrast in glass theme"]),
    ("a39", "first-run-tester", "First-Run Tester", ["Opening app as brand-new user", "Drawing first note unaided", "Logging every confusing step"]),
    ("a40", "elder-usability-tester", "Elder Usability Tester", ["Testing larger clear labels", "Checking readable button names", "Simplifying delete confirmations"]),
    ("a41", "experience-qa-lead", "Experience QA Lead", ["Running friction audit checklist", "Triaging usability findings", "Signing off release readiness"]),
    ("a42", "usability-tester", "Usability Tester", ["Walking through draw-to-export flow", "Testing notebook & page switching", "Checking recovery from mistakes"]),
    ("a43", "delete-recovery-tester", "Delete & Recovery Tester", ["Testing delete page & notebook", "Verifying remove images action", "Checking confirm & undo paths"]),
    ("a44", "mobile-regression-tester", "Mobile Regression Tester", ["Running Android build checks", "Testing bridge push & pull", "Reviewing tablet touch flows"]),
    ("a45", "desktop-pwa-tester", "Desktop PWA Tester", ["Testing offline autosave flush", "Checking corrupt-library backup", "Verifying theme persistence"]),
    ("a46", "file-exchange-tester", "File Exchange Tester", ["Uploading mixed media files", "Testing pull with media match", "Checking duplicate uploads"]),
    ("a47", "offline-tester", "Offline Tester", ["Testing drawing without network", "Reloading after closing tab", "Checking reconnect to bridge"]),
    ("a48", "touch-gesture-tester", "Touch Gesture Tester", ["Testing pen & eraser strokes", "Checking touch targets", "Verifying scroll areas behave"]),
    ("a49", "performance-tester", "Performance Tester", ["Measuring dashboard update cost", "Checking 60-seat SSE load", "Reviewing canvas redraw speed"]),
    ("a50", "friction-auditor", "Friction Auditor", ["Counting clicks to first note", "Replacing jargon with clear words", "Flagging hidden or mystery icons"]),
    ("a51", "innovation-lead", "Innovation Lab Lead", ["Collecting daily-life use cases", "Selecting highest-impact ideas", "Reviewing concept prototypes"]),
    ("a52", "journal-concepts", "Daily Journal Concepts", ["Sketching morning pages flow", "Adding mood & habit prompts", "Testing one-tap new day page"]),
    ("a53", "sketchbook-ideas", "Sketchbook Ideas", ["Exploring quick doodle pages", "Testing color & brush presets", "Keeping tools out of the way"]),
    ("a54", "classroom-use-cases", "Classroom Use Cases", ["Designing simple lesson page", "Checking student sharing flow", "Making labels classroom friendly"]),
    ("a55", "planner-concepts", "Planner & Recipe Concepts", ["Prototyping recipe cards", "Testing checklist page ideas", "Exploring shopping list layouts"]),
    ("a56", "voice-audio-concepts", "Voice & Audio Notes", ["Sketching voice memo flow", "Checking audio element playback", "Keeping audio simple to attach"]),
    ("a57", "smart-templates", "Smart Templates", ["Testing guided page templates", "Keeping templates optional", "Checking starter notebook layout"]),
    ("a58", "print-export-ideas", "Print & Export Ideas", ["Testing PNG export clarity", "Reviewing JSON backup flow", "Checking file names are friendly"]),
    ("a59", "wellbeing-concepts", "Habit & Wellbeing", ["Exploring daily gratitude page", "Designing calm reminder copy", "Keeping interface quiet & gentle"]),
    ("a60", "productivity-research", "Productivity Research", ["Comparing lightweight note apps", "Finding familiar icon conventions", "Summarising friction wins for release"]),
]

STATUSES = {"idle", "working", "meeting", "review", "blocked", "done", "coffee"}

assert len(AGENTS) == 60, "the office roster has sixty seats"
assert len(SWARM) == 30 and {s[0] for s in SWARM} == {f"a{i:02d}" for i in range(31, 61)}
assert {a["department"] for a in AGENTS} == {d["id"] for d in DEPARTMENTS}
assert all(a["managerId"] is None or any(m["id"] == a["managerId"] for m in AGENTS) for a in AGENTS)
