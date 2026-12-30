package eu.cleartasks.app.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.LocaleList
import android.text.Spanned
import android.text.style.StrikethroughSpan
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.R
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.ListColor
import eu.cleartasks.app.core.Recurrence
import eu.cleartasks.app.core.Subtask
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.core.WidgetContent
import eu.cleartasks.app.core.WidgetRow
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The widget as real views. The day is Tuesday, 22 December 2026. */
@RunWith(AndroidJUnit4::class)
class WidgetViewsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val today = LocalDate.parse("2026-12-22")
    private val list =
        TaskList(id = 1, uid = "1", name = "Privat", createdAt = Instant.EPOCH, color = ListColor.GREEN)
    private val task = Task(
        id = 7, uid = "7", listId = 1, title = "Müll", due = Due(LocalDate.parse("2026-12-21"), LocalTime.of(18, 0)),
        recurrence = Recurrence(Frequency.DAILY), important = true, createdAt = Instant.EPOCH,
        modifiedAt = Instant.EPOCH,
    )

    private fun context(language: Locale): Context {
        val config = Configuration(instrumentation.targetContext.resources.configuration)
        config.setLocales(LocaleList(language))
        return instrumentation.targetContext.createConfigurationContext(config)
    }

    private fun widget(content: WidgetContent?, language: Locale = Locale.GERMANY): View {
        val context = context(language)
        lateinit var view: View
        instrumentation.runOnMainSync {
            view = widgetViews(context, 1, content, today).apply(context, FrameLayout(context))
        }
        return view
    }

    private fun row(row: WidgetRow, language: Locale = Locale.GERMANY): View {
        val context = context(language)
        lateinit var view: View
        instrumentation.runOnMainSync {
            view = rowViews(context, row, today).apply(context, FrameLayout(context))
        }
        return view
    }

    /** Null while it does not show. */
    private fun View.text(id: Int): String? =
        findViewById<TextView>(id).takeIf { it.visibility == View.VISIBLE }?.text?.toString()

    private fun View.shows(id: Int) = findViewById<View>(id).visibility == View.VISIBLE

    private fun View.says(id: Int) = findViewById<View>(id).contentDescription?.toString()

    @Test
    fun theHeadingIsTheListOrToday() {
        val rows = listOf(WidgetRow(task, true, null, null, false))
        val privat = widget(WidgetContent(list, rows, more = false))
        assertEquals("Privat", privat.text(R.id.widget_title))
        assertTrue(privat.shows(R.id.widget_dot))
        assertTrue(privat.shows(R.id.widget_list))
        assertEquals("Neue Aufgabe", privat.says(R.id.widget_add))
        assertEquals(null, privat.text(R.id.widget_message))

        val today = widget(WidgetContent(null, rows, more = false))
        assertEquals("Heute", today.text(R.id.widget_title))
        assertEquals(false, today.shows(R.id.widget_dot))
    }

    @Test
    fun theDotsHaveTheColorOfTheList() {
        ListColor.entries.forEach { color ->
            val heading = widget(WidgetContent(list.copy(color = color), emptyList(), more = false))
            assertEquals(color.name, color.argb, heading.paint(R.id.widget_dot))
            val row = row(WidgetRow(task, overdue = false, "Privat", color, justDone = false))
            assertEquals(color.name, color.argb, row.paint(R.id.row_dot))
        }
    }

    /** The color in the middle of an image. */
    private fun View.paint(id: Int): Int {
        val image = findViewById<ImageView>(id).drawable
        val bitmap = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888)
        image.setBounds(0, 0, 20, 20)
        image.draw(Canvas(bitmap))
        return bitmap.getPixel(10, 10)
    }

    @Test
    fun withoutRowsItSaysSo() {
        assertEquals("Nichts offen", widget(WidgetContent(list, emptyList(), false)).text(R.id.widget_message))
        val today = widget(WidgetContent(null, emptyList(), false))
        assertEquals("Heute ist nichts fällig.", today.text(R.id.widget_message))
        assertEquals(false, today.shows(R.id.widget_list))
    }

    @Test
    fun withoutAListItAsksForOneInTheLanguageOfTheApp() {
        val german = widget(null)
        assertEquals("Liste auswählen", german.text(R.id.widget_message))
        assertEquals(false, german.shows(R.id.widget_header))
        assertEquals("Choose a list", widget(null, Locale.US).text(R.id.widget_message))
    }

    @Test
    fun aRowSaysEverythingAboutItsTask() {
        val view = row(WidgetRow(task, overdue = true, "Privat", ListColor.GREEN, justDone = false))
        assertEquals("Müll", view.text(R.id.row_title))
        val due = view.text(R.id.row_overdue)!!
        assertTrue(due, due.startsWith("Überfällig · Mo") && "18:00" in due)
        assertEquals(null, view.text(R.id.row_due))
        assertTrue("${view.says(R.id.row_overdue)}", view.says(R.id.row_overdue)!!.endsWith("wiederholt sich"))
        assertEquals("Privat", view.text(R.id.row_list))
        assertTrue(view.shows(R.id.row_star))
        assertEquals("Wichtig", view.says(R.id.row_star))
        assertEquals("Erledigt: Müll", view.says(R.id.row_circle))
    }

    @Test
    fun aRowLeavesOutWhatTheTaskDoesNotHave() {
        val plain = task.copy(due = null, recurrence = null, important = false)
        val view = row(WidgetRow(plain, false, null, null, false))
        listOf(R.id.row_overdue, R.id.row_due, R.id.row_list_line, R.id.row_star).forEach {
            assertEquals(false, view.shows(it))
        }
        val later = task.copy(due = Due(today, LocalTime.of(18, 0)), recurrence = null)
        assertEquals("Heute, 18:00", row(WidgetRow(later, false, null, null, false)).text(R.id.row_due))
    }

    @Test
    fun aTaskJustDoneIsStruckThroughAndCanBeTakenBack() {
        val view = row(WidgetRow(task, false, "Privat", ListColor.GREEN, justDone = true))
        val title = view.findViewById<TextView>(R.id.row_title).text as Spanned
        assertEquals(1, title.getSpans(0, title.length, StrikethroughSpan::class.java).size)
        assertEquals("Erledigt · Rückgängig", view.text(R.id.row_due))
        assertEquals(null, view.text(R.id.row_overdue))
        assertEquals("Rückgängig: Müll", view.says(R.id.row_circle))
        // The home screen reuses the views of other rows, and what is not set anew stays.
        assertEquals("Erledigt · Rückgängig", view.says(R.id.row_due))
    }

    @Test
    fun aRowSaysHowManySubtasksAreDone() {
        val subtasks = listOf(null, Instant.EPOCH).map { Subtask("$it", "a", it, Instant.EPOCH, Instant.EPOCH) }
        val dated = row(WidgetRow(task.copy(subtasks = subtasks), overdue = true, null, null, justDone = false))
        assertTrue(dated.text(R.id.row_overdue)!!.endsWith(" · ↻ · 1/2"))
        assertTrue(dated.says(R.id.row_overdue)!!.endsWith("wiederholt sich, Unteraufgaben: 1 von 2 erledigt"))

        val plain = task.copy(subtasks = subtasks, due = null, recurrence = null)
        val undated = row(WidgetRow(plain, overdue = false, null, null, justDone = false))
        assertEquals("1/2", undated.text(R.id.row_due))
        assertEquals(null, undated.text(R.id.row_overdue))
    }
}
