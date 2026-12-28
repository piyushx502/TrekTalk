package com.trektalk.profile

import android.app.Activity
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.trektalk.design.components.PickPhoneNumber
import com.trektalk.design.components.pickedContact
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.profile.view.components.ContactsSheet
import com.trektalk.shared.domain.sos.SosContact
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val Mum = SosContact("111", "Mum")
private val Ravi = SosContact("222", "Ravi")

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h800dp")
class ContactsSheetTest {
    @get:Rule
    val rule = createComposeRule()

    private var contacts by mutableStateOf(listOf(Mum, Ravi))

    private fun show() = rule.setContent {
        TrekTalkTheme { ContactsSheet(contacts, textsItself = false, onSave = { contacts = it }, onClose = {}) }
    }

    // As a screen reader presses them, also where the list is longer than the screen.
    private fun press(description: String) {
        rule.onNodeWithContentDescription(description).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    private fun tap(text: String) {
        rule.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    @Test
    fun `contacts move up and down, and the ends cannot go further`() {
        show()
        rule.onNodeWithContentDescription("Move Mum up").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Move Ravi down").assertIsNotEnabled()
        press("Move Ravi up")
        assertEquals(listOf(Ravi, Mum), contacts)
    }

    @Test
    fun `a number that is there twice is not saved`() {
        show()
        tap("+ Add a contact")
        rule.onNodeWithContentDescription("Phone number").performTextReplacement("1 1 1")
        rule.onNodeWithText("This number is already in the list.").performScrollTo()
        rule.onNodeWithText("Save number").assertIsNotEnabled()
        assertEquals(listOf(Mum, Ravi), contacts)
    }

    @Test
    fun `there is no sixth contact`() {
        contacts = List(5) { SosContact("$it$it$it") }
        show()
        rule.onNodeWithText("+ Add a contact").assertDoesNotExist()
    }

    @Test
    fun `the chosen row is read, and cancelling gives nothing`() {
        val contract = PickPhoneNumber()
        val context = ApplicationProvider.getApplicationContext<Application>()
        val intent = contract.createIntent(context, Unit)
        assertEquals(Intent.ACTION_PICK, intent.action)
        assertEquals(Phone.CONTENT_URI, intent.data)
        val row = Uri.parse("content://chosen/1")
        assertEquals(row, contract.parseResult(Activity.RESULT_OK, Intent().setData(row)))
        assertNull(contract.parseResult(Activity.RESULT_CANCELED, Intent().setData(row)))
        assertNull(contract.parseResult(Activity.RESULT_OK, null))
        Robolectric.buildContentProvider(OneRow::class.java).create("chosen")
        val picked = checkNotNull(context.contentResolver.pickedContact(row))
        assertEquals("+91 111" to "Mum", picked.number to picked.name)
        assertNull(context.contentResolver.pickedContact(Uri.parse("content://nothing/1")))
    }

    class OneRow : ContentProvider() {
        override fun onCreate() = true
        override fun query(
            uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?,
        ) = MatrixCursor(projection).apply { addRow(arrayOf("+91 111", "Mum")) }

        override fun getType(uri: Uri) = null
        override fun insert(uri: Uri, values: ContentValues?) = null
        override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0
    }
}
