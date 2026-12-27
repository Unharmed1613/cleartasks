package eu.cleartasks.app.ui

import android.content.Context
import android.os.Bundle
import android.os.Parcelable
import android.util.SparseArray
import androidx.compose.runtime.State
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.App
import eu.cleartasks.app.MainActivity
import eu.cleartasks.app.R
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.ui.edit.EditDraft
import eu.cleartasks.app.ui.edit.Editor
import eu.cleartasks.app.ui.edit.toBundle
import eu.cleartasks.app.ui.edit.toEditor
import java.lang.reflect.Modifier
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * State saved by one version is read by the next, and R8 names classes anew in every build. So it
 * may only hold classes of Java and Android, and those whose names `proguard-rules.pro` keeps.
 */
@RunWith(AndroidJUnit4::class)
class SavedStateTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val app = context.applicationContext as App
    private var list = 0L

    /** Every class found in the saved state, with a key under which it was found. */
    private val found = mutableMapOf<String, String>()

    @Before
    fun setUp() {
        list = runBlocking {
            app.repository.ensureFirstList("Aufgaben")
            val id = app.repository.addList("Zustand ${UUID.randomUUID().toString().take(4)}")
            val now = ZonedDateTime.now().toInstant()
            val task = app.repository.save(
                Task(uid = "$id", listId = id, title = "Fertig", createdAt = now, modifiedAt = now),
            )
            app.repository.checkOff(task, null)
            app.settings.setLastListId(id)
            id
        }
    }

    @After
    fun tearDown() {
        runBlocking { app.repository.deleteList(list) }
    }

    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    private fun waitFor(text: String) = compose.waitUntil(5_000) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun tap(id: Int) {
        waitFor(text(id))
        // By the action, not by touch: the keyboard may lie over the chips of the sheet.
        compose.onNodeWithText(text(id)).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    private fun menu(id: Int) {
        compose.tapButton(text(R.string.more_options))
        tap(id)
    }

    private fun snapshot(scenario: ActivityScenario<MainActivity>) {
        compose.waitForIdle()
        // Saving puts the activity's lifecycle back to created, so it has to be stopped for real.
        scenario.moveToState(Lifecycle.State.CREATED)
        scenario.onActivity {
            val state = Bundle()
            instrumentation.callActivityOnSaveInstanceState(it, state)
            collect("state", state)
        }
        scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
    }

    @Suppress("DEPRECATION")
    private fun collect(path: String, value: Any?) {
        if (value == null) return
        // Parcelled as a plain map or list, whatever its class is called.
        val plain = value is Map<*, *> || value is List<*>
        if (!plain || value is Parcelable) found.putIfAbsent(value.javaClass.name, path)
        when (value) {
            is Bundle -> value.keySet().forEach { collect("$path/$it", value.get(it)) }
            is Map<*, *> -> value.forEach { (key, item) ->
                collect("$path/key", key)
                collect("$path/$key", item)
            }
            is Iterable<*> -> value.forEach { collect(path, it) }
            is Array<*> -> value.forEach { collect(path, it) }
            is SparseArray<*> -> (0 until value.size()).forEach { collect(path, value.valueAt(it)) }
            is State<*> -> collect(path, value.value)
            // Wrappers of the libraries, such as the one around the map of a saveable holder.
            else -> if (value.javaClass.name.startsWith("androidx.")) {
                value.javaClass.declaredFields
                    .filter { !Modifier.isStatic(it.modifiers) }
                    .forEach { field ->
                        field.isAccessible = true
                        collect("$path/${field.name}", field.get(value))
                    }
            }
        }
    }

    private fun leavePage(scenario: ActivityScenario<MainActivity>) {
        compose.waitForIdle()
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    @Test
    fun onlyClassesWithStableNamesAreSaved() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            tapText(text(R.string.done_count, 1))
            tap(R.string.clear_done)
            snapshot(scenario)
            tap(R.string.cancel)
            menu(R.string.rename_list)
            snapshot(scenario)
            tap(R.string.cancel)
            menu(R.string.sort)
            snapshot(scenario)
            tap(R.string.cancel)
            menu(R.string.new_list)
            tap(R.string.kind_shopping)
            snapshot(scenario)
            tap(R.string.cancel)

            compose.onNodeWithContentDescription(text(R.string.search)).performClick()
            compose.onNode(hasSetTextAction()).performTextInput("Fertig")
            waitFor(text(R.string.checked_off))
            snapshot(scenario)
            compose.onNodeWithContentDescription(text(R.string.back)).performClick()

            menu(R.string.settings)
            tap(R.string.reminder_time)
            snapshot(scenario)
            tap(R.string.cancel)
            leavePage(scenario)
            menu(R.string.permissions)
            waitFor(text(R.string.notifications))
            snapshot(scenario)
            leavePage(scenario)
            menu(R.string.data)
            tap(R.string.backup_automatic)
            tapText("Koofr")
            waitFor(text(R.string.backup_connect_title, "Koofr"))
            snapshot(scenario)
            tap(R.string.cancel)
            tap(R.string.clean_up)
            snapshot(scenario)
            tap(R.string.cancel)
            leavePage(scenario)
            compose.tapButton(text(R.string.info_page_title))
            waitFor(text(R.string.info_page_feedback))
            snapshot(scenario)
            compose.onNodeWithText(text(R.string.info_page_libraries)).performScrollTo().performClick()
            snapshot(scenario)
            leavePage(scenario)
            leavePage(scenario)

            val add = text(R.string.add_task)
            compose.waitUntil(5_000) {
                compose.onAllNodes(hasContentDescription(add)).fetchSemanticsNodes().isNotEmpty()
            }
            compose.tapButton(add)
            waitFor(add)
            compose.onNode(hasSetTextAction()).performTextInput("Entwurf")
            tap(R.string.pick_time)
            snapshot(scenario)
            tap(R.string.cancel)
            tap(R.string.pick_date)
            snapshot(scenario)
            tap(R.string.cancel)
            tap(R.string.repeat)
            compose.onNodeWithText(text(R.string.weekly)).performClick()
            snapshot(scenario)
            tap(R.string.ok)
            snapshot(scenario)
        }
        assertStable()
    }

    private fun assertStable() {
        // The walk itself must have reached what was on screen.
        assertTrue(found.toString(), "java.lang.String" in found && "java.lang.Boolean" in found)
        val unstable = found.filterKeys { name -> STABLE.none { name.startsWith(it) } }
        assertEquals(emptyMap<String, String>(), unstable)
    }

    /** Version 1.0 saved less. */
    @Test
    fun aSheetSavedByVersion1IsRead() {
        val editor = Editor(
            EditDraft(title = "Entwurf", listId = 1, datePreset = true, important = true, note = "a\nb"),
            ignored = setOf("morgen"),
        )
        val old = editor.toBundle()
        old.remove("ignored")
        old.remove("noteOpen")
        // It asked before deleting, too.
        old.putBoolean("askingDelete", true)
        for (key in listOf("draft", "original")) {
            for (added in listOf("datePreset", "important", "note")) old.getBundle(key)!!.remove(added)
        }

        assertEquals(Editor(EditDraft(title = "Entwurf", listId = 1)), old.toEditor())
        assertEquals(editor, editor.toBundle().toEditor())
    }

    private fun tapText(label: String) {
        waitFor(label)
        compose.onNodeWithText(label).performClick()
        compose.waitForIdle()
    }

    private companion object {
        /** By the start of the name; the libraries' classes are those the keep rules name. */
        val STABLE = listOf(
            "java.",
            "android.",
            "[",
            "androidx.compose.runtime.ParcelableSnapshotMutable",
            "androidx.compose.ui.platform.ParcelableMapHolder",
            "androidx.compose.material3.SheetValue",
            "androidx.activity.result.ActivityResult",
        )
    }

    /** Up to version 1.1 a sheet only knew whether it came from Today. */
    @Test
    fun aSheetSavedFromTodayByVersion1Point1IsRead() {
        val draft = EditDraft(title = "Entwurf", listId = 1, datePreset = true)
        fun old(fromToday: Boolean) = Editor(draft).toBundle().apply {
            remove("presetDays")
            putBoolean("fromToday", fromToday)
        }

        assertEquals(Editor(draft, presetDays = 0), old(fromToday = true).toEditor())
        assertEquals(Editor(draft), old(fromToday = false).toEditor())
        for (days in listOf(null, 0, 1)) {
            val editor = Editor(draft, presetDays = days)
            assertEquals(editor, editor.toBundle().toEditor())
        }
    }

    @Test
    fun theSheetForGoodsSurvivesTurningThePhone() {
        val shop = runBlocking {
            app.repository.addList("Markt", ListKind.SHOPPING).also { app.settings.setLastListId(it, ListKind.SHOPPING) }
        }
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                menu(R.string.order_departments)
                snapshot(scenario)
                tap(R.string.ok)
                val add = text(R.string.add_goods)
                compose.tapButton(add)
                waitFor(text(R.string.goods_hint))
                compose.onNode(hasSetTextAction()).performTextInput("Milch\nBrot")
                scenario.recreate()
                waitFor(text(R.string.goods_hint))
                compose.onNode(hasSetTextAction() and hasText("Milch\nBrot")).assertExists()
                snapshot(scenario)
                tap(R.string.save)
                compose.waitUntil(5_000) { runBlocking { app.repository.tasks(shop).first() }.size == 2 }

                val id = runBlocking { app.repository.tasks(shop).first() }.single { it.title == "Milch" }.id
                tapText("Milch")
                waitFor(text(R.string.edit_goods))
                scenario.recreate()
                waitFor(text(R.string.edit_goods))
                tap(R.string.delete)
                compose.waitUntil(5_000) { runBlocking { app.repository.task(id) } == null }
            }
            assertStable()
        } finally {
            runBlocking { app.repository.deleteList(shop) }
        }
    }
}
