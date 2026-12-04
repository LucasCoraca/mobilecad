package app.mobilecad.ui

import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import app.mobilecad.freecad.AppState
import app.mobilecad.freecad.MobileCommands
import app.mobilecad.sketch.SketchTool

/**
 * A hardware keyboard, as on the desktop: every FreeCAD command's own shortcut (its sAccel / GetResources()['Accel'],
 * multi-key sequences like "G, L" included; research/gen_catalog.py), plus what FreeCAD's 3D view does with keys itself
 * (Esc, the arrows pan, Page Up / Down zoom, Enter finishes the shape being drawn).  The commands of the open workbench
 * (the sketch's in a sketch) win over the same keys of others, as switching workbench swaps the desktop's shortcuts.
 * Keys typed into a text field stay there.
 */
object Keys {
    /** Modifiers held now (clicks with Ctrl / Shift add to the selection). */
    @Volatile var ctrl = false; @Volatile var shift = false; @Volatile var alt = false
    /** What is open on top and reads keys itself (the numpad): the newest one first. */
    val sinks = ArrayList<(KeyEvent) -> Boolean>()

    private val main = Handler(Looper.getMainLooper())
    private val pending = ArrayList<String>()
    private var exact: String? = null
    private var host: AppState? = null
    /** A sequence that is complete but also starts a longer one ("V" and "V, F") runs when no further key follows. */
    private val fire = Runnable { val id = exact; reset(); id?.let { host?.run(it) } }
    private fun reset() { main.removeCallbacks(fire); pending.clear(); exact = null }
    /** Keys whose press was used: their release (and repeats) are used too, so nothing falls back to Back etc. */
    private val eaten = HashSet<Int>()

    private val modifierKeys = setOf(KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT, KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT,
        KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_ALT_RIGHT, KeyEvent.KEYCODE_META_LEFT, KeyEvent.KEYCODE_META_RIGHT)

    /** Called by the activity for every key event; true when it was used. */
    fun dispatch(act: ComponentActivity, app: AppState, e: KeyEvent): Boolean {
        when (e.keyCode) {
            KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT -> { ctrl = e.action == KeyEvent.ACTION_DOWN; return false }
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT -> { shift = e.action == KeyEvent.ACTION_DOWN; return false }
            KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_ALT_RIGHT -> { alt = e.action == KeyEvent.ACTION_DOWN; return false }
        }
        ctrl = e.isCtrlPressed; shift = e.isShiftPressed; alt = e.isAltPressed
        if (e.keyCode in modifierKeys || !app.ready) return false
        if (e.action == KeyEvent.ACTION_UP) return eaten.remove(e.keyCode)
        if (e.action != KeyEvent.ACTION_DOWN) return e.keyCode in eaten
        // typing into a text field (a name, the tool search, a spreadsheet cell): the field has the keys
        if ((act.getSystemService(InputMethodManager::class.java))?.isAcceptingText == true) return false
        val used = sinks.lastOrNull()?.invoke(e) ?: handle(act, app, e)
        if (used) eaten.add(e.keyCode)
        return used
    }

    private fun handle(act: ComponentActivity, app: AppState, e: KeyEvent): Boolean {
        val v = app.viewport; val sk = app.sketch; val plain = !e.isCtrlPressed && !e.isAltPressed && !e.isMetaPressed
        val repeat = e.repeatCount > 0
        // FreeCAD's 3D view (NavigationStyle::processKeyboardEvent)
        if (plain) when (e.keyCode) {
            KeyEvent.KEYCODE_ESCAPE -> { reset(); if (!repeat) act.onBackPressedDispatcher.onBackPressed(); return true }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> if (!e.isShiftPressed && v != null && app.page == null) {
                val s = 40f * act.resources.displayMetrics.density
                when (e.keyCode) { KeyEvent.KEYCODE_DPAD_LEFT -> v.panBy(s, 0f); KeyEvent.KEYCODE_DPAD_RIGHT -> v.panBy(-s, 0f)
                    KeyEvent.KEYCODE_DPAD_UP -> v.panBy(0f, s); else -> v.panBy(0f, -s) }
                return true }
            KeyEvent.KEYCODE_PAGE_UP -> { v?.zoom(1 / 1.25f); return v != null }
            KeyEvent.KEYCODE_PAGE_DOWN -> { v?.zoom(1.25f); return v != null }
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                // Enter ends what is being drawn: a polyline / B-spline in the sketch, the Draft tool's points
                if (sk != null && sk.hasPending()) { sk.finishShape(); return true }
                if (app.draft != null) { app.finishDraft(); return true }
                return false }
            // Backspace deletes like Del (keyboards without a Del key: Chromebooks, many tablets' covers)
            KeyEvent.KEYCODE_DEL -> if (!repeat) { reset(); app.run("Std_Delete"); return true }
        }
        if (e.keyCode == KeyEvent.KEYCODE_Z && e.isCtrlPressed && e.isShiftPressed) { reset(); app.run("Std_Redo"); return true }   // Qt's other Redo
        val c = chord(e) ?: return false
        if (repeat) return pending.isEmpty() && table(app)[listOf(c)]?.let { it in REPEATING && run { app.run(it); true } } == true
        return press(app, c)
    }

    /** Commands that repeat while their key is held (zoom, rotate). */
    private val REPEATING = setOf("Std_ViewZoomIn", "Std_ViewZoomOut", "Std_ViewRotateLeft", "Std_ViewRotateRight")

    private fun press(app: AppState, c: String): Boolean {
        val t = table(app); val seq = pending + c
        val longer = t.keys.any { it.size > seq.size && it.subList(0, seq.size) == seq }
        val ex = t[seq]
        if (ex == null && !longer) {
            if (pending.isEmpty()) return false
            reset(); return press(app, c)                // not a continuation: this key starts anew
        }
        main.removeCallbacks(fire)
        if (ex != null && !longer) { reset(); app.run(ex); return true }
        pending.clear(); pending.addAll(seq); exact = ex; host = app
        main.postDelayed(fire, if (ex != null) 700 else 1500)
        return true
    }

    // ---------------------------------------------------------------------------------------------- shortcut table
    private var tableKey: Any? = null
    private var tableCache: Map<List<String>, String> = emptyMap()

    /** Key sequence → command for the current context. */
    fun table(app: AppState): Map<List<String>, String> {
        val inSketch = app.sketch != null
        val wbs = if (inSketch) listOf("Sketcher") else app.workspace.toolsets.flatMap { it.groups }.map { it.first }.distinct()
        val key = inSketch to wbs
        if (key == tableKey) return tableCache
        val best = HashMap<List<String>, Pair<Int, String>>()
        for (cmd in app.catalog.commands.values) {
            if (cmd.accel.isBlank() || cmd.id in SKIP || !MobileCommands.available(cmd.id)) continue
            val wb = cmd.workbench
            val prio = when { wb in wbs -> 0; wb == "Std" -> 1; else -> continue }
            if (!inSketch && wb == "Sketcher" && cmd.id != "Sketcher_NewSketch") continue      // the sketcher's tools work in a sketch
            val seq = parse(cmd.accel) ?: continue
            if ((best[seq]?.first ?: Int.MAX_VALUE) > prio) best[seq] = prio to cmd.id
        }
        tableCache = best.mapValues { it.value.second }; tableKey = key
        return tableCache
    }
    /** Shortcuts the desktop has for its own window (docks, the Python console, tests) or handles above (Esc). */
    private val SKIP = setOf("Std_ToggleNavigation", "Std_Test1", "Std_DescriptionMode", "Std_WhatsThis", "Std_MainFullscreen", "Std_ViewFullscreen",
        "Std_ActivateNextWindow", "Std_SendToPythonConsole")

    /** The shortcut of [id] as shown next to it (tooltips), or "". */
    fun label(app: AppState, id: String): String = app.catalog.cmd(id)?.accel.orEmpty()

    /** "G, L" / "Ctrl+Shift+S" / "Ctrl++" → normalised chords. */
    fun parse(accel: String): List<String>? = accel.split(',').map { it.trim() }.filter { it.isNotEmpty() }.map { norm(it) ?: return null }.ifEmpty { null }

    private fun norm(chord: String): String? {
        val parts = if (chord.endsWith("++")) chord.dropLast(2).split('+').filter { it.isNotEmpty() } + "+" else chord.split('+')
        val key = parts.last().trim().ifEmpty { return null }; val mods = parts.dropLast(1).map { it.trim().lowercase() }.toSet()
        val k = when (key.lowercase()) { "delete" -> "Del"; "enter" -> "Return"; "esc", "escape" -> "Esc"; "pgup" -> "PgUp"; "pgdown" -> "PgDown"
            else -> if (key.length == 1) key.uppercase() else key.replaceFirstChar { it.uppercase() } }
        return buildString {
            if ("ctrl" in mods || "meta" in mods) append("Ctrl+"); if ("alt" in mods) append("Alt+")
            if ("shift" in mods && k.length > 1 || "shift" in mods && k[0].isLetter()) append("Shift+")
            append(k)
        }
    }

    /** The chord a key press makes, spelled as [norm] spells accelerators. */
    private fun chord(e: KeyEvent): String? {
        val kc = e.keyCode
        val k = when (kc) {
            in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z -> ('A' + (kc - KeyEvent.KEYCODE_A)).toString()
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> if (e.isShiftPressed) return null else ('0' + (kc - KeyEvent.KEYCODE_0)).toString()
            in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> ('0' + (kc - KeyEvent.KEYCODE_NUMPAD_0)).toString()
            in KeyEvent.KEYCODE_F1..KeyEvent.KEYCODE_F12 -> "F" + (kc - KeyEvent.KEYCODE_F1 + 1)
            KeyEvent.KEYCODE_SPACE -> "Space"; KeyEvent.KEYCODE_FORWARD_DEL -> "Del"; KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> "Return"
            KeyEvent.KEYCODE_MOVE_HOME -> "Home"; KeyEvent.KEYCODE_MOVE_END -> "End"; KeyEvent.KEYCODE_TAB -> "Tab"
            KeyEvent.KEYCODE_DPAD_LEFT -> "Left"; KeyEvent.KEYCODE_DPAD_RIGHT -> "Right"; KeyEvent.KEYCODE_DPAD_UP -> "Up"; KeyEvent.KEYCODE_DPAD_DOWN -> "Down"
            KeyEvent.KEYCODE_PLUS, KeyEvent.KEYCODE_NUMPAD_ADD -> "+"; KeyEvent.KEYCODE_EQUALS -> if (e.isShiftPressed || e.isCtrlPressed) "+" else "="
            KeyEvent.KEYCODE_MINUS, KeyEvent.KEYCODE_NUMPAD_SUBTRACT -> "-"; KeyEvent.KEYCODE_COMMA -> ","; KeyEvent.KEYCODE_PERIOD -> "."
            else -> return null
        }
        return buildString {
            if (e.isCtrlPressed || e.isMetaPressed) append("Ctrl+"); if (e.isAltPressed) append("Alt+")
            if (e.isShiftPressed && (k.length > 1 || k[0].isLetter())) append("Shift+")
            append(k)
        }
    }

    /** A wheel turn nothing else used: zoom the 3D view or the drawing page under the pointer, at the pointer. */
    fun wheel(app: AppState, e: android.view.MotionEvent): Boolean {
        if (e.actionMasked != android.view.MotionEvent.ACTION_SCROLL || !e.isFromSource(android.view.InputDevice.SOURCE_CLASS_POINTER)) return false
        val v = e.getAxisValue(android.view.MotionEvent.AXIS_VSCROLL); if (v == 0f) return false
        val target: android.view.View = app.pageView?.takeIf { it.isShown } ?: app.viewport?.takeIf { it.isShown } ?: return false
        val at = IntArray(2); target.getLocationInWindow(at)
        val x = e.x - at[0]; val y = e.y - at[1]
        if (x < 0 || y < 0 || x > target.width || y > target.height) return false
        when (target) {
            is app.mobilecad.techdraw.PageView -> target.zoomAt(x, y, Math.pow(1.2, v.toDouble()).toFloat())
            is app.mobilecad.viewport.ViewportView -> target.zoomAt(x, y, Math.pow(1.2, -v.toDouble()).toFloat())
        }
        return true
    }

    /** Sketch: Esc first ends the shape being drawn, then puts the tool down; only then does it close the sketch. */
    fun sketchEscape(app: AppState): Boolean {
        val sk = app.sketch ?: return false
        if (sk.hasPending()) { sk.finishChain(); return true }
        if (sk.tool != SketchTool.SELECT) { sk.selectTool(SketchTool.SELECT); return true }
        return false
    }
}
