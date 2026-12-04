package app.mobilecad.ui

import app.mobilecad.i18n.tr
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.verticalScroll
import app.mobilecad.freecad.AppState
import app.mobilecad.freecad.MobileCommands
import app.mobilecad.freecad.StdCommands

/** A menu entry: a command id, a submenu, or a separator ("-"). */
sealed class MenuNode { class Cmd(val id: String) : MenuNode(); class Sub(val title: String, val items: List<MenuNode>) : MenuNode(); object Sep : MenuNode() }

/** FreeCAD's menu bar (src/Gui/Workbench.cpp StdWorkbench::setupMenuBar), without the desktop-window entries. */
object MainMenu {
    private fun m(vararg ids: String): List<MenuNode> = ids.map { if (it == "-") MenuNode.Sep else MenuNode.Cmd(it) }
    private fun sub(t: String, vararg n: Any): MenuNode.Sub = MenuNode.Sub(t, n.flatMap { if (it is MenuNode) listOf(it) else m(it as String) })

    /** Help ▸ Keyboard and mouse (the app's own entry). */
    const val INPUT_HELP = "MobileCAD_KeyboardMouse"

    val bar: List<MenuNode.Sub> = listOf(
        sub("File", "Std_New", "Std_Open", "Std_RecentFiles", "-", "Std_Save", "Std_SaveAs", "Std_SaveCopy", "Std_SaveAll", "Std_Revert", "-",
            "Std_Import", "Std_Export", "Std_MergeProjects", "Std_ProjectInfo", "-", "Std_Print", "Std_PrintPreview", "Std_PrintPdf", "-", "Std_Quit"),
        sub("Edit", "Std_Undo", "Std_Redo", "-", "Std_Cut", "Std_Copy", "Std_Paste", "Std_DuplicateSelection", "Std_Delete", "-", "Std_Refresh", "Std_Recompute",
            "Std_BoxSelection", "Std_BoxElementSelection", "Std_SelectAll", "-", "Std_TransformManip", "Std_Transform", "Std_Placement", "Std_Alignment",
            "Std_SendToPythonConsole", "Std_Properties", "-", "Std_Edit", "-",
            sub("Create", "Std_Part", "Std_Group", "Std_VarSet", "Std_AnnotationLabel", "Std_LinkMake", "Std_LinkMakeRelative", "Std_LinkMakeGroup",
                "Std_LinkReplace", "Std_LinkUnlink", "Std_LinkImport", "Std_LinkImportAll", "-", "Std_TextDocument"),
            "-", "Std_DlgPreferences"),
        sub("View", "Std_OrthographicCamera", "Std_PerspectiveCamera", "Std_MainFullscreen", "Std_ViewFullscreen", "-",
            sub("Standard Views", "Std_ViewFitAll", "Std_ViewFitSelection", "Std_AlignToSelection",
                sub("Axonometric", "Std_ViewIsometric", "Std_ViewDimetric", "Std_ViewTrimetric"), "-",
                "Std_ViewHome", "Std_ViewFront", "Std_ViewTop", "Std_ViewRight", "Std_ViewRear", "Std_ViewBottom", "Std_ViewLeft", "-",
                "Std_ViewRotateLeft", "Std_ViewRotateRight", "-", "Std_StoreWorkingView", "Std_RecallWorkingView", "Std_ViewSaveCamera", "Std_ViewRestoreCamera"),
            "Std_FreezeViews", "Std_DrawStyle", "Std_SelBoundingBox", "-",
            sub("Zoom", "Std_ViewZoomIn", "Std_ViewZoomOut", "-", "Std_ViewBoxZoom"),
            "Std_AxisCross", "Std_ToggleClipPlane", "Std_TextureMapping", "-",
            sub("Visibility", "Std_ToggleVisibility", "Std_ShowSelection", "Std_HideSelection", "Std_SelectVisibleObjects", "-",
                "Std_ToggleObjects", "Std_ShowObjects", "Std_HideObjects", "-", "Std_ToggleSelectability"),
            "Std_RandomColor", "Std_ToggleTransparency", "Std_SetAppearance", "Std_SetMaterial", "-", "Std_Workbench", "-",
            sub("Link Navigation", "Std_LinkSelectLinked", "Std_LinkSelectLinkedFinal", "Std_LinkSelectAllLinks"),
            sub("Tree View Actions", "Std_TreeSelection", "Std_TreeSelectAllInstances", "Std_TreeCollapse", "Std_TreeExpand"),
            "Std_SelBack", "Std_SelForward", "Std_ToggleSuppress", "Std_ToggleFreeze", "Std_ToggleSkipRecompute"),
        sub("Tools", "Std_Measure", "Std_MassProperties", "Std_UnitsCalculator", "Std_ClarifySelection", "-", "Std_ViewLoadImage",
            "Std_ViewScreenShot", "Std_DemoMode", "-", "Std_DependencyGraph", "Std_ExportDependencyGraph", "-", "Std_ProjectUtil", "Std_CommandLine"),
        sub("Macro", "Std_DlgMacroExecute", "-", "Std_DlgMacroExecuteDirect"),
        // FreeCAD's documentation and community; not its bug tracker / developer handbook, which are for FreeCAD itself
        sub("Help", "Std_FreeCADUserHub", "Std_FreeCADForum", "Std_PythonHelp", "-",
            "Std_FreeCADWebsite", "Std_FreeCADDonation", "Std_OnlineHelp", "Std_OnlineHelpWebsite", "-", INPUT_HELP, "Std_About"),
    )

    /** Every command id the menu shows (for the reachability check). */
    fun ids(n: List<MenuNode> = bar): List<String> = n.flatMap { when (it) { is MenuNode.Cmd -> listOf(it.id); is MenuNode.Sub -> ids(it.items); else -> emptyList() } }
}

/** The ☰ menu: FreeCAD's menu bar as nested drop-down menus. */
@Composable
fun MainMenuDropdown(app: AppState, expanded: Boolean, onDismiss: () -> Unit) {
    var path by remember { mutableStateOf<List<MenuNode.Sub>>(emptyList()) }
    Menu(expanded, { path = emptyList(); onDismiss() }) {
        val items: List<MenuNode> = path.lastOrNull()?.items ?: MainMenu.bar
        if (path.isNotEmpty()) DropdownMenuItem({ Text("‹  ${tr(path.last().title)}", color = OS.Primary) }, { path = path.dropLast(1) })
        items.forEach { n ->
            when (n) {
                is MenuNode.Sep -> HorizontalDivider(Modifier.padding(vertical = 2.dp), color = OS.Metal4)
                is MenuNode.Sub -> DropdownMenuItem({ Text(tr(n.title)) }, { path = path + n }, trailingIcon = { Icon(Icons.Default.ChevronRight, null) })
                is MenuNode.Cmd -> if (n.id == MainMenu.INPUT_HELP) DropdownMenuItem({ Text(tr("Keyboard and mouse"), fontSize = 14.sp) }, { path = emptyList(); onDismiss(); app.inputHelp = true },
                        leadingIcon = { Spacer(Modifier.size(20.dp)) })
                else if (n.id !in StdCommands.notApplicable) {
                    val c = app.catalog.cmd(n.id); val ok = MobileCommands.available(n.id)
                    // the desktop shows each command's shortcut beside it
                    DropdownMenuItem({ Text(c?.label?.replace("&", "") ?: n.id, fontSize = 14.sp) }, { path = emptyList(); onDismiss(); app.run(n.id) }, enabled = ok,
                        trailingIcon = c?.accel?.takeIf { it.isNotBlank() && ok }?.let { a -> { Text(a, fontSize = 12.sp, color = OS.Aluminum) } },
                        leadingIcon = { app.catalog.icon(c?.icon)?.let { androidx.compose.foundation.Image(it, null, Modifier.size(20.dp)) } ?: Spacer(Modifier.size(20.dp)) })
                }
            }
        }
    }
}

/** Help ▸ Keyboard and mouse: how a mouse drives the view, and the shortcuts that work where the user is now. */
@Composable
fun InputHelpDialog(app: AppState) {
    AppDialog(onDismissRequest = { app.inputHelp = false }, confirmButton = { TextButton({ app.inputHelp = false }) { Text(tr("Close")) } },
        title = { Text(tr("Keyboard and mouse")) },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                @Composable fun head(t: String) = Text(t, Modifier.padding(top = 10.dp, bottom = 4.dp), color = OS.Steel, fontSize = 12.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
                @Composable fun row(k: String, what: String) = Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    Text(k, Modifier.width(150.dp), color = OS.Primary, fontSize = 13.sp); Text(what, Modifier.weight(1f), color = OS.Navy, fontSize = 13.sp) }
                head(tr("Mouse"))
                row(tr("Left click"), tr("Select (Ctrl or Shift: add / remove); on nothing: clear the selection"))
                row(tr("Double click"), tr("Edit the object"))
                row(tr("Left drag"), tr("Rotate the view"))
                row(tr("Right or middle drag"), tr("Pan"))
                row(tr("Wheel"), tr("Zoom at the pointer"))
                row(tr("Right click"), tr("Context menu; while drawing: finish the shape, then stop the tool"))
                head(tr("Keys"))
                row("Esc", tr("Finish the shape, stop the tool, close the dialog or sketch"))
                row("Enter", tr("Finish the polyline, B-spline or Draft shape"))
                row(tr("Del / Backspace"), tr("Delete the selection"))
                row(tr("Arrow keys"), tr("Pan"))
                row(tr("Page Up / Page Down"), tr("Zoom"))
                row("Ctrl+Shift+Z", tr("Redo"))
                head(if (app.sketch != null) tr("Shortcuts in the sketch") else tr("Shortcuts"))
                Keys.table(app).entries.map { (seq, id) -> (app.catalog.cmd(id)?.label?.replace("&", "") ?: id) to seq.joinToString(", ") }
                    .sortedBy { it.first.lowercase() }.forEach { (label, keys) -> row(keys, label) }
            }
        })
}
