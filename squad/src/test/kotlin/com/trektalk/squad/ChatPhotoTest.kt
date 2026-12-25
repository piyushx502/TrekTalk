package com.trektalk.squad

import android.Manifest
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Parcel
import android.provider.Settings
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.input.TextFieldValue
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.SavedStateHandle
import com.trektalk.design.components.SosTouch
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.data.chat.PhotoSaver
import com.trektalk.shared.data.chat.PlaceFinder
import com.trektalk.shared.data.chat.Recording
import com.trektalk.shared.data.push.PhotoWarningState
import com.trektalk.shared.domain.chat.ChatBody
import com.trektalk.shared.domain.chat.ExpiringPhotos
import com.trektalk.shared.domain.chat.FoundPlace
import com.trektalk.shared.domain.chat.KEEP_CHAT_SECONDS
import com.trektalk.shared.domain.chat.LeftChat
import com.trektalk.shared.domain.chat.OutgoingPhoto
import com.trektalk.shared.domain.chat.PhotosSent
import com.trektalk.shared.domain.chat.PlaceSent
import com.trektalk.shared.domain.squad.Notice
import com.trektalk.shared.domain.squad.SquadNotice
import com.trektalk.shared.presentation.chat.ChatLine
import com.trektalk.shared.presentation.chat.ChatState
import com.trektalk.shared.presentation.chat.SavingState
import com.trektalk.squad.view.components.ChatDrafts
import com.trektalk.squad.view.components.ChatPart
import com.trektalk.squad.view.components.ChatPhotos
import com.trektalk.squad.view.components.DraftsViewModel
import com.trektalk.squad.view.components.PhotoActions
import com.trektalk.squad.view.components.PhotoDraft
import com.trektalk.squad.view.components.PhotoPictures
import com.trektalk.squad.view.components.PhotoSources
import com.trektalk.squad.view.components.PlaceSearch
import com.trektalk.squad.view.components.SaveWays
import com.trektalk.squad.view.components.chatDrafts
import com.trektalk.squad.view.components.daysLeft
import com.trektalk.squad.view.components.isPhotoWarningOn
import com.trektalk.squad.view.components.isToldWith
import com.trektalk.squad.view.components.mapIntent
import com.trektalk.squad.view.components.rememberPhotoSources
import com.trektalk.squad.view.screens.ChatActions
import com.trektalk.squad.view.screens.ChatScreen
import com.trektalk.squad.view.screens.ChatSounds
import com.trektalk.squad.view.screens.SquadActions
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

private const val PLUS = "Add a photo or your place"
private const val CLOSE = "Close, send nothing"

/** Photos and places in a chat, with fakes in the place of the camera, the gallery and the map apps. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
class ChatPhotoTest {
    @get:Rule
    val rule = createComposeRule()

    private val app get() = RuntimeEnvironment.getApplication()
    private val done = mutableListOf<String>()
    private var chat by mutableStateOf(withPhotos)
    private var state by mutableStateOf(asha)
    private var recording by mutableStateOf<Recording?>(null)
    private var saving by mutableStateOf(SavingState())
    private var found by mutableStateOf<PlaceFinder.Result?>(null)
    private var soon by mutableStateOf<ExpiringPhotos?>(null)
    private var left by mutableStateOf<LeftChat?>(null)
    private var isLeftKnown by mutableStateOf(true)
    private var hasRoom = true
    private var own: PlaceFinder.Result = PlaceFinder.Result.NotAllowed
    private var refused = emptyList<Int>()
    private var isPlaceNew = true
    private var isInSquad = true

    /** The IDs that came with what was sent. */
    private val drafts = mutableListOf<String>()

    private var wait: CompletableDeferred<Unit>? = null
    private var sentPhotos = emptyList<OutgoingPhoto>()
    private val here = FoundPlace(18.5204, 73.8467, 12f, 0)

    /** Stands for Android and the other apps. */
    private val android = object : ActivityResultRegistryOwner {
        val asked = mutableListOf<Pair<Int, Any?>>()
        var hasApp = true
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?,
            ) {
                if (!hasApp && contract is TakePicture) throw ActivityNotFoundException()
                asked += requestCode to input
            }
        }
    }

    private val actions = PhotoActions(
        PhotoPictures({ scene(120, 90) }, Dispatchers.Main.immediate),
        onSendPhotos = { photos, text, draft ->
            done += "photos ${photos.size} '$text' ${photos.map { it.isFromGallery }}"
            drafts += draft
            sentPhotos = photos
            wait?.await()
            PhotosSent(refused, isInSquad)
        },
        onSendPlace = { place, text, draft ->
            done += "place ${place.longitude} '$text'"
            drafts += draft
            wait?.await()
            when {
                !isInSquad -> PlaceSent.NotInSquad
                isPlaceNew -> PlaceSent.Sent
                else -> PlaceSent.TooOld
            }
        },
        onLoad = { done += "load ${it.seq}" },
        onSave = { message, squad ->
            done += "save ${message.id.seq} $squad"
            wait?.await()
            hasRoom
        },
        findPlace = { own },
    )

    private fun saveWays() = SaveWays(
        true, saving, { room, onlySoon -> done += "look $room $onlySoon" }, { done += "save all $it" }, {},
        { done += "forget $it" },
    )

    private val search
        get() = PlaceSearch(found, { done += "look for place" }, { done += "look again" }, { done += "stop" })

    /** The real map needs a phone. */
    @Composable
    private fun Screen(
        first: ChatPart?, model: ChatDrafts? = null, room: String = "trek",
    ) = CompositionLocalProvider(
        LocalActivityResultRegistryOwner provides android, LocalInspectionMode provides true,
    ) {
        TrekTalkTheme {
            ChatScreen(
                room, state, chat, ChatSounds(recording = { recording }), null,
                SquadActions(onLeave = { done += "leave $it" }),
                ChatActions(
                    onReply = { done += "reply ${it?.seq}" }, onTryAgain = { done += "again ${it.seq}" },
                    onOnScreen = { done += "on screen $it" }, onGone = { done += "gone" },
                ),
                { SosStandIn(it.testTag("SOS")) }, { done += "message $it" }, first = first,
                photos = ChatPhotos(actions, saveWays(), search, soon, left, isLeftKnown),
                drafts = model ?: chatDrafts(room),
            )
        }
    }

    private fun show(first: ChatPart? = null) {
        rule.setContent { Screen(first) }
        rule.waitForIdle()
    }

    /** Photos are made small on another thread. */
    private fun waitFor(what: () -> Boolean) = rule.waitUntil(15_000) {
        ShadowLooper.idleMainLooper()
        what()
    }

    private fun has(text: String) = rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun SemanticsNodeInteraction.tap() {
        performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    private fun tap(text: String) = rule.onAllNodes(hasText(text) and hasClickAction()).onLast().tap()
    private fun tapSign(description: String) = rule.onNodeWithContentDescription(description).tap()

    private fun <T> answer(result: T) {
        rule.runOnIdle { android.activityResultRegistry.dispatchResult(android.asked.last().first, result) }
        rule.waitForIdle()
    }

    private fun file(name: String, bytes: ByteArray): Uri =
        Uri.fromFile(File(app.cacheDir, name).apply { writeBytes(bytes) })

    private fun good(count: Int) = List(count) { file("good$it.jpg", scene(400, 300)) }
    private fun damaged(name: String) = file(name, byteArrayOf(1, 2, 3))
    private fun choose(uris: List<Uri>) {
        tapSign(PLUS)
        tap("Photos")
        answer(uris)
    }

    /** Files that are left behind. */
    private fun waiting() = listOf("photos", "camera").sumOf { File(app.cacheDir, it).listFiles().orEmpty().size }

    /** Everything in the list is in sight then. */
    private fun only(vararg seqs: Int, from: ChatState = withPhotos) {
        val messages = from.lines.filterIsInstance<ChatLine.Message>().map { it.message }
        chat = chatOf(messages.filter { it.id.seq in seqs })
        rule.waitForIdle()
    }

    // Choosing and sending

    @Test
    fun `the plus button offers three ways and is not there during a recording`() {
        show()
        tapSign(PLUS)
        for (way in listOf("Camera", "Photos", "My place")) rule.onNodeWithText(way).assertExists()
        assertEquals("on screen false", done.last { it.startsWith("on screen") })
        rule.onNodeWithContentDescription("Close sheet").tap()
        recording = Recording("trek", 1, 0.5f, isLocked = true, isStopped = false)
        rule.waitForIdle()
        rule.onNodeWithContentDescription(PLUS).assertDoesNotExist()
    }

    @Test
    fun `chosen photos are sent together with the words`() {
        show()
        val sos = rule.onNodeWithTag("SOS").getBoundsInRoot()
        choose(good(3))
        waitFor { rule.onAllNodes(hasContentDescription("Send 3 photos")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("3 photos").assertExists()
        rule.onNodeWithText("to Sahyadri group").assertExists()
        assertEquals(sos, rule.onNodeWithTag("SOS").getBoundsInRoot())
        tapSign("Photo 2")
        tapSign("Take this photo out")
        rule.onNode(hasSetTextAction()).performTextInput("From the top")
        tapSign("Send 2 photos")
        waitFor { done.any { it.startsWith("photos") } }
        assertEquals(listOf("photos 2 'From the top' [true, true]"), done.filter { it.startsWith("photos") })
        waitFor { !has("2 photos") }
        assertEquals(0, waiting())
    }

    @Test
    fun `what is handed over has no hidden facts, and a second tap sends nothing twice`() {
        wait = CompletableDeferred()
        show()
        val plain = scene(800, 600)
        val xmp = "http://ns.adobe.com/xap/1.0/\u0000<x:xmpmeta>GPS $PLACE</x:xmpmeta>".encodeToByteArray()
        val more = byteArrayOf(0xFF.toByte(), 0xE1.toByte(), 0, (xmp.size + 2).toByte()) + xmp
        val secret = plain.copyOf(2) + facts(6) + more + plain.copyOfRange(2, plain.size)
        assertEquals(listOf(0xE1, 0xE1), secret.parts().take(2))
        choose(listOf(file("secret.jpg", secret)))
        waitFor { rule.onAllNodes(hasContentDescription("Send 1 photo")).fetchSemanticsNodes().isNotEmpty() }
        repeat(2) { rule.onNodeWithContentDescription("Send 1 photo").performSemanticsAction(SemanticsActions.OnClick) }
        waitFor { sentPhotos.isNotEmpty() }
        tapSign("Send 1 photo")
        wait!!.complete(Unit)
        waitFor { !has("1 photo") }
        assertEquals(1, done.count { it.startsWith("photos") })
        // Turned upright, too.
        assertEquals(600 to 800, sentPhotos.single().let { it.width to it.height })
        val jpeg = sentPhotos.single().jpeg
        val text = jpeg.toString(Charsets.ISO_8859_1)
        for (word in listOf(PLACE, "Exif", "xmp", "GPS", "adobe")) assertFalse(word, word in text)
        assertTrue(jpeg.parts().none { it == 0xE1 || it == 0xED || it == 0xFE })
    }

    @Test
    fun `photos that the chat refuses are named`() {
        refused = listOf(1)
        show()
        choose(good(3))
        waitFor { rule.onAllNodes(hasContentDescription("Send 3 photos")).fetchSemanticsNodes().isNotEmpty() }
        tapSign("Send 3 photos")
        waitFor { "message Photo 2 could not be sent." in done }
        waitFor { !has("3 photos") }
        // If not one was sent, the page and the words stay.
        refused = listOf(0)
        choose(good(1))
        waitFor { rule.onAllNodes(hasContentDescription("Send 1 photo")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(hasSetTextAction()).performTextInput("Hello")
        tapSign("Send 1 photo")
        waitFor { "message Photo 1 could not be sent." in done }
        rule.onNodeWithText("Hello").assertExists()
        rule.onNodeWithText("1 photo").assertExists()
    }

    @Test
    fun `closing the page sends nothing and keeps nothing`() {
        show()
        choose(good(1))
        waitFor { has("Take out") }
        assertEquals(1, waiting())
        tapSign(CLOSE)
        waitFor { !has("1 photo") }
        assertTrue(done.none { it.startsWith("photos") })
        assertEquals(0, waiting())
    }

    @Test
    fun `there are never more than five`() {
        show()
        choose(good(4))
        waitFor { rule.onAllNodes(hasContentDescription("Send 4 photos")).fetchSemanticsNodes().isNotEmpty() }
        tapSign("Add another photo")
        // With room for one, the phone lets the user choose only one.
        answer<Uri?>(good(1).single())
        waitFor { rule.onAllNodes(hasContentDescription("Send 5 photos")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Add another photo").assertDoesNotExist()
        val draft = PhotoDraft()
        assertFalse(draft.add(good(7), isFromGallery = true))
        assertEquals(5, draft.chosen.size)
        assertEquals(0, draft.room)
    }

    @Test
    fun `a damaged photo is named and left out`() {
        show()
        choose(listOf(good(1).single(), damaged("bad"), good(2).last()))
        waitFor { rule.onAllNodes(hasContentDescription("Send 2 photos")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Photo 2 cannot be read, so it is left out.").assertExists()
        tapSign("Send 2 photos")
        waitFor { done.any { it.startsWith("photos 2") } }
    }

    @Test
    fun `if no photo can be read, nothing is sent and the app says so`() {
        show()
        choose(listOf(damaged("bad1"), damaged("bad2")))
        waitFor { "message These photos cannot be read. Nothing was sent." in done }
        rule.onNodeWithContentDescription(CLOSE).assertDoesNotExist()
        assertTrue(done.none { it.startsWith("photos") })
    }

    private fun waitToSend(count: Int) {
        val words = if (count == 1) "Send 1 photo" else "Send $count photos"
        waitFor { rule.onAllNodes(hasContentDescription(words)).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun `the words go into the message field if no photo is left`() {
        show()
        rule.onNode(hasSetTextAction()).performTextInput("Wait there.")
        choose(good(1))
        waitToSend(1)
        rule.onNode(hasSetTextAction()).performTextInput("Take the left path")
        tapSign("Take this photo out")
        waitFor { has("Wait there.\nTake the left path") }
        assertEquals(0, waiting())
        assertTrue(done.none { it.startsWith("photos") })
    }

    @Test
    fun `words typed while a damaged photo is made small are kept, and what has no room waits`() {
        val model = ChatDrafts(CoroutineScope(Dispatchers.Main), app)
        rule.setContent { Screen(null, model) }
        val long = "a".repeat(995)
        rule.onNode(hasSetTextAction()).performTextInput(long)
        rule.runOnIdle {
            model.add(listOf(damaged("bad")), true)
            model.photos.words = TextFieldValue("Take the left path")
        }
        waitFor { done.any { "cannot be read" in it } }
        rule.waitForIdle()
        assertEquals("Take the left path", model.wordsLeft)
        rule.onNode(hasSetTextAction()).performTextClearance()
        waitFor { has("Take the left path") }
        assertEquals("", model.wordsLeft)
    }

    @Test
    fun `a turn of the phone while photos are sent sends them once`() {
        wait = CompletableDeferred()
        val tester = StateRestorationTester(rule)
        tester.setContent { Screen(null) }
        choose(good(1))
        waitToSend(1)
        rule.onNodeWithContentDescription("Send 1 photo").performSemanticsAction(SemanticsActions.OnClick)
        waitFor { done.any { it.startsWith("photos") } }
        tester.emulateSavedInstanceStateRestore()
        tapSign("Send 1 photo")
        // It is on its way, so it is too late for the cross.
        tapSign(CLOSE)
        rule.onNodeWithContentDescription(CLOSE).assertExists()
        wait!!.complete(Unit)
        waitFor { rule.onAllNodes(hasContentDescription(CLOSE)).fetchSemanticsNodes().isEmpty() }
        assertEquals(1, done.count { it.startsWith("photos") })
        assertEquals(0, waiting())
    }

    @Test
    fun `chosen photos wait while another chat is open`() {
        var room by mutableStateOf("trek")
        rule.setContent { key(room) { Screen(null, room = room) } }
        choose(good(2))
        waitToSend(2)
        rule.onNode(hasSetTextAction()).performTextInput("Hello")
        // A tap on a notification.
        room = "family"
        waitFor { rule.onAllNodes(hasContentDescription(CLOSE)).fetchSemanticsNodes().isEmpty() }
        room = "trek"
        waitToSend(2)
        tapSign("Send 2 photos")
        waitFor { "photos 2 'Hello' [true, true]" in done }
    }

    @Test
    fun `somebody who was removed meanwhile is told, and the pages close`() {
        isInSquad = false
        refused = listOf(0)
        show()
        choose(good(1))
        waitToSend(1)
        tapSign("Send 1 photo")
        val told = "message You are no longer in this squad. Nothing was sent."
        waitFor { told in done }
        waitFor { rule.onAllNodes(hasContentDescription(CLOSE)).fetchSemanticsNodes().isEmpty() }
        assertEquals(0, waiting())
        done.clear()
        found = PlaceFinder.Result.Found(here)
        tapSign(PLUS)
        tap("My place")
        tap("Send my place")
        waitFor { told in done && !has("Send my place") }
    }

    @Test
    fun `a turn of the phone while a place is sent sends it once and closes the sheet`() {
        wait = CompletableDeferred()
        found = PlaceFinder.Result.Found(here)
        val tester = StateRestorationTester(rule)
        tester.setContent { Screen(ChatPart.MyPlace) }
        tap("Send my place")
        tester.emulateSavedInstanceStateRestore()
        tap("Send my place")
        wait!!.complete(Unit)
        waitFor { !has("Send my place") }
        assertEquals(1, done.count { it.startsWith("place") })
        // The next one is a new one.
        tapSign(PLUS)
        tap("My place")
        tap("Send my place")
        waitFor { drafts.size == 2 }
        assertEquals(2, drafts.toSet().size)
    }

    @Test
    fun `chosen photos and words come back with the same ID after Android closed the app`() {
        val first = SavedStateHandle()
        val model = DraftsViewModel(first, app)
        rule.runOnIdle { model.of("trek").add(good(2) + damaged("bad"), true) }
        waitFor { model.of("trek").photos.run { ready.size == 2 && chosen.isEmpty() } }
        model.of("trek").photos.words = TextFieldValue("Hello")
        model.of("family").place.words = TextFieldValue("Camp")
        // Through a parcel, as Android does it.
        val parcel = Parcel.obtain()
        parcel.writeBundle(first.savedStateProvider().saveState())
        parcel.setDataPosition(0)
        val bundle = parcel.readBundle(javaClass.classLoader)
        val back = DraftsViewModel(SavedStateHandle.createHandle(bundle, null), app)
        val photos = back.of("trek").photos
        assertEquals(model.of("trek").photos.id, photos.id)
        assertEquals("Hello", photos.words.text)
        assertEquals(listOf(3), photos.unreadable.toList())
        assertEquals("Camp", back.of("family").place.words.text)
        back.of("trek").sendPhotos(actions.onSendPhotos)
        waitFor { "photos 2 'Hello' [true, true]" in done && !photos.isOpen }
        assertEquals(listOf(model.of("trek").photos.id), drafts)
        assertFalse(photos.id in drafts)
    }

    // The camera

    private var chosen: ChatDrafts? = null
    private val draft get() = chosen?.photos
    private var sources: PhotoSources? = null
    private val sharedUri: Context.(File) -> Uri = { Uri.parse("content://test/${it.name}") }

    @Composable
    private fun Sources() = CompositionLocalProvider(LocalActivityResultRegistryOwner provides android) {
        val drafts = chatDrafts("trek").also { chosen = it }
        sources = rememberPhotoSources(drafts, { done += it }, sharedUri)
    }

    private fun camera() {
        rule.runOnIdle { sources!!.onCamera() }
        rule.waitForIdle()
    }

    private fun taken() = File(app.cacheDir, "camera/" + (android.asked.last().second as Uri).lastPathSegment)

    @Test
    fun `without the camera, the app says that photos still work`() {
        rule.setContent { Sources() }
        camera()
        assertEquals(Manifest.permission.CAMERA, android.asked.single().second)
        answer(false)
        assertTrue(done.single(), done.single().startsWith("TrekTalk may not use the camera. You can still choose"))
        done.clear()
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
        android.hasApp = false
        camera()
        assertTrue(done.single(), done.single().startsWith("This phone has no app that can take a photo. You can"))
        assertEquals(0, waiting())
    }

    @Test
    fun `a photo from the camera finds its way back after the app was closed`() {
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
        val tester = StateRestorationTester(rule)
        tester.setContent { Sources() }
        camera()
        val file = taken().apply { writeBytes(scene(400, 300)) }
        tester.emulateSavedInstanceStateRestore()
        answer(true)
        waitFor { draft!!.ready.size == 1 }
        assertFalse(draft!!.ready.single().isFromGallery)
        // The large one from the camera is gone, and only the small one waits.
        assertFalse(file.exists())
        assertEquals(1, waiting())
    }

    @Test
    fun `going back from the camera leaves nothing`() {
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
        rule.setContent { Sources() }
        camera()
        answer(false)
        assertFalse(draft!!.isOpen)
        assertEquals(0, waiting())
    }

    // Photos in the chat

    @Test
    fun `a photo that is not loaded says how large it is and loads after a tap`() {
        show()
        tapSign("Load photo, 68 KB")
        assertTrue("load 31" in done)
        only(34, 35, 36, from = otherPhotos)
        rule.onNodeWithText("Loading photo", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("This photo is no longer available", useUnmergedTree = true).assertExists()
        tap("Try again")
        assertTrue("again 36" in done)
        // One that waits for the allowance can be tried at once too. Nothing says that it failed.
        only(37, from = otherPhotos)
        rule.onNodeWithText("Delete").assertDoesNotExist()
        tap("Try again")
        assertTrue("again 37" in done)
    }

    @Test
    fun `whether the phone warns about photos is asked of the app, and without it of Android`() {
        assertTrue(isPhotoWarningOn(app))
        startKoin { modules(module { single { PhotoWarningState { false } } }) }
        try {
            assertFalse(isPhotoWarningOn(app))
        } finally {
            stopKoin()
        }
    }

    private val hasLongClick = SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)

    private fun hold(words: String) {
        rule.onAllNodes(hasContentDescription(words, substring = true) and hasLongClick)[0]
            .performSemanticsAction(SemanticsActions.OnLongClick)
        rule.waitForIdle()
    }

    @Test
    fun `holding a photo offers to save it, and to copy only its words`() {
        show()
        only(30, 31)
        hold("Ravi: Photo: The view from the top")
        rule.onNodeWithText("Copy").assertExists()
        tap("Save")
        assertTrue("save 30 Sahyadri group" in done)
        assertTrue("message Saved in your gallery, in the album TrekTalk Sahyadri group" in done)
        hold("Meera: Photo")
        rule.onNodeWithText("Copy").assertDoesNotExist()
        rule.onNodeWithText("Reply").assertExists()
    }

    @Test
    fun `without room in the gallery the app says so`() {
        hasRoom = false
        show()
        only(30)
        hold("Ravi: Photo: The view from the top")
        tap("Save")
        assertTrue(done.last(), done.last().startsWith("message The photo could not be saved. Check if your phone"))
    }

    private fun openPhoto() = rule.onAllNodes(hasContentDescription("Open the photo"))[0].tap()

    @Test
    fun `a photo opens in full, and SOS stays where it is`() {
        show()
        only(30)
        val sos = rule.onNodeWithTag("SOS").getBoundsInRoot()
        openPhoto()
        rule.onNodeWithContentDescription("The photo in full").assertExists()
        rule.onNodeWithText("The view from the top").assertExists()
        rule.onNodeWithText("Deleted for everybody in 1", substring = true).assertExists()
        assertEquals(sos, rule.onNodeWithTag("SOS").getBoundsInRoot())
        assertEquals("on screen false", done.last { it.startsWith("on screen") })
        wait = CompletableDeferred()
        repeat(2) { rule.onNodeWithText("Save").performSemanticsAction(SemanticsActions.OnClick) }
        rule.waitForIdle()
        wait!!.complete(Unit)
        rule.waitForIdle()
        assertEquals(1, done.count { it.startsWith("save 30") })
        rule.onNodeWithText("Saved").assertIsNotEnabled()
        tap("Reply")
        assertTrue("reply 30" in done)
        rule.onNodeWithContentDescription("The photo in full").assertDoesNotExist()
    }

    @Test
    fun `an open photo closes when it is deleted for everybody`() {
        show()
        only(30)
        openPhoto()
        chat = chatOf(listOf(message(30, ravi, ChatBody.Deleted, 40)))
        rule.waitForIdle()
        rule.onNodeWithContentDescription("The photo in full").assertDoesNotExist()
        chat = withPhotos
        rule.waitForIdle()
        rule.onNodeWithContentDescription("The photo in full").assertDoesNotExist()
    }

    @Test
    fun `the days that are left are never promised too long`() {
        val day = 24 * 60 * 60L
        assertEquals(15, daysLeft(0, 0))
        assertEquals(14, daysLeft(0, 1))
        assertEquals(1, daysLeft(0, KEEP_CHAT_SECONDS - day))
        assertEquals(0, daysLeft(0, KEEP_CHAT_SECONDS - day + 1))
    }

    // Places

    @Test
    fun `a place says how far away it is, and leaves the app only with its coordinates`() {
        val intent = mapIntent(camp.latitude, camp.longitude)
        assertEquals("geo:18.520400,73.856700?q=18.520400,73.856700", intent.data.toString())
        assertNull(intent.extras)
        shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName("maps", "Maps"))
        shadowOf(app.packageManager).addIntentFilterForActivity(
            ComponentName("maps", "Maps"),
            IntentFilter(intent.action).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                addDataScheme("geo")
            },
        )
        own = PlaceFinder.Result.Found(here)
        show()
        tapSign("Show it on the map")
        rule.onNodeWithText("Ravi was here, today at", substring = true).assertExists()
        rule.onNodeWithText("km from you, east", substring = true).assertExists()
        tap("Open in another map app")
        assertEquals(intent.data, shadowOf(app).nextStartedActivity.data)
        tap("Back to the chat")
        rule.onNodeWithText("Ravi was here, today at", substring = true).assertDoesNotExist()
    }

    @Test
    fun `without another map app and without an own place, the rest is still shown`() {
        chat = chatOf(listOf(message(32, ravi, camp.copy(accuracy = 400f), 42)))
        show()
        tapSign("Show it on the map")
        rule.onNodeWithText("Open in another map app").assertDoesNotExist()
        rule.onNodeWithText("from you", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Exact to about 400 m").assertExists()
    }

    private fun openMyPlace() {
        show()
        tapSign(PLUS)
        tap("My place")
    }

    @Test
    fun `the own place is sent once it is found, with words`() {
        openMyPlace()
        assertTrue("look for place" in done)
        rule.onNodeWithText("Looking for your place", useUnmergedTree = true).assertExists()
        rule.onAllNodes(hasText("Send my place") and hasClickAction()).onLast().assertIsNotEnabled()
        found = PlaceFinder.Result.Found(here)
        rule.waitForIdle()
        rule.onNodeWithText("exact to about 12 m", substring = true).assertExists()
        rule.onAllNodes(hasSetTextAction()).onLast().performTextInput("Camp")
        isPlaceNew = false
        tap("Send my place")
        // It was too old, so the user sees the new one before it is sent.
        assertTrue("look again" in done)
        rule.onNodeWithText("Your place was too old", substring = true).assertExists()
        isPlaceNew = true
        done.clear()
        tap("Send my place")
        assertEquals(listOf("place 73.8467 'Camp'"), done.filter { it.startsWith("place") })
        waitFor { !has("Send my place") }
        assertTrue("stop" in done)
    }

    @Test
    fun `the app explains why it needs the location and leads to the settings`() {
        found = PlaceFinder.Result.NotAllowed
        openMyPlace()
        rule.onNodeWithText("TrekTalk needs your location", substring = true).assertExists()
        tap("Allow")
        answer(mapOf(Manifest.permission.ACCESS_FINE_LOCATION to false))
        rule.onNodeWithText("TrekTalk may not use your location", substring = true).assertExists()
        tap("Open settings")
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, shadowOf(app).nextStartedActivity.action)
        found = PlaceFinder.Result.SwitchedOff
        rule.waitForIdle()
        tap("Open settings")
        assertEquals(Settings.ACTION_LOCATION_SOURCE_SETTINGS, shadowOf(app).nextStartedActivity.action)
    }

    @Test
    fun `a place that was not found can be looked for again`() {
        found = PlaceFinder.Result.NotFound
        openMyPlace()
        rule.onNodeWithText("Your place was not found", substring = true).assertExists()
        rule.onNodeWithText("Send my place", useUnmergedTree = true).assertExists()
        done.clear()
        tap("Try again")
        assertTrue("look for place" in done)
    }

    // Before photos are deleted

    private val two = List(2) { toSave(30 + it, now) }

    @Test
    fun `without notifications the chat itself says that photos are deleted`() {
        val day = 24 * 60 * 60L
        val today = System.currentTimeMillis() / 1000
        soon = ExpiringPhotos("trek", 2, today, today = 2)
        saving = SavingState(List(2) { toSave(30 + it, today + it * day - KEEP_CHAT_SECONDS) })
        show()
        rule.onNodeWithText("2 photos are deleted today").assertExists()
        soon = ExpiringPhotos("trek", 2, today, today = 0)
        rule.onNodeWithText("2 photos are deleted tomorrow").assertExists()
        soon = ExpiringPhotos("trek", 2, today, today = 1)
        tap("2 photos are deleted by tomorrow")
        rule.onAllNodes(hasText("2 photos are deleted by tomorrow")).assertCountEquals(2)
        assertTrue("look trek true" in done)
        tap("Save 2 photos to my phone")
        assertTrue("save all Sahyadri group" in done)
        saving = SavingState(two.take(1), result = PhotoSaver.Result(1, 1))
        rule.waitForIdle()
        rule.onNodeWithText("1 photo saved in the album TrekTalk Sahyadri group.").assertExists()
        rule.onNodeWithText("1 photo could not be saved.", substring = true).assertExists()
        rule.onNodeWithText("Save 1 photo to my phone").assertExists()
        tap("Not now")
        rule.onNodeWithText("Not now").assertDoesNotExist()
    }

    @Test
    fun `a notification leads straight to saving`() {
        saving = SavingState(emptyList())
        show(ChatPart.SavePhotos)
        rule.onNodeWithText("No photos to save").assertExists()
        tap("OK")
        rule.onNodeWithText("No photos to save").assertDoesNotExist()
    }

    private fun openLeave() {
        show(ChatPart.Details)
        tap("Leave squad")
    }

    @Test
    fun `leaving waits until the photos are saved`() {
        saving = SavingState(two)
        openLeave()
        rule.onNodeWithText("There are 2 photos in it that you have not saved.").assertExists()
        tap("Save photos, then leave")
        assertTrue("save all Sahyadri group" in done)
        saving = SavingState(two.take(1), result = PhotoSaver.Result(1, 1))
        rule.waitForIdle()
        assertFalse("leave trek" in done)
        saving = SavingState(emptyList(), result = PhotoSaver.Result(1, 0))
        rule.waitForIdle()
        assertTrue("leave trek" in done)
        assertTrue("message 1 photo saved in the album TrekTalk Sahyadri group." in done)
    }

    @Test
    fun `leaving without saving is possible, and so is staying`() {
        saving = SavingState(two)
        openLeave()
        tap("Cancel")
        assertFalse("leave trek" in done)
        tap("Leave squad")
        tap("Leave without saving")
        assertTrue("leave trek" in done)
        assertTrue(done.none { it.startsWith("save all") })
    }

    @Test
    fun `the chat of a squad that removed this phone can only be read until the user has chosen`() {
        state = asha.copy(squads = listOf(family))
        isLeftKnown = false
        saving = SavingState(two)
        show()
        assertFalse("gone" in done)
        left = LeftChat("trek", "Sahyadri group", 2)
        isLeftKnown = true
        only(30)
        assertFalse("gone" in done)
        rule.onNodeWithText("You are no longer in this squad").assertExists()
        rule.onNodeWithContentDescription(PLUS).assertDoesNotExist()
        rule.onNode(hasSetTextAction()).assertDoesNotExist()
        only(36, 37, from = otherPhotos)
        rule.onNodeWithText("Not sent").assertExists()
        rule.onNodeWithText("Try again").assertDoesNotExist()
        rule.onNodeWithText("Delete").assertDoesNotExist()
        // Nothing else warns here.
        soon = ExpiringPhotos("trek", 2, now, today = 0)
        tap("2 photos are deleted tomorrow")
        assertTrue("look trek true" in done)
        tap("Not now")
        soon = null
        only(30)
        hold("Ravi: Photo: The view from the top")
        rule.onNodeWithText("Reply").assertDoesNotExist()
        rule.onNodeWithText("Delete for me").assertDoesNotExist()
        tap("Save")
        tap("Save its photos or delete the chat")
        rule.onNodeWithText("You are no longer in Sahyadri group").assertExists()
        tap("Save photos, then delete the chat")
        assertFalse("forget trek" in done)
        saving = SavingState(two.take(1), result = PhotoSaver.Result(1, 1))
        rule.waitForIdle()
        assertFalse("forget trek" in done)
        tap("Delete the chat now")
        assertTrue("forget trek" in done)
        left = null
        rule.waitForIdle()
        assertTrue("gone" in done)
    }

    @Test
    fun `that this phone was removed is told only once`() {
        val removed = SquadNotice(Notice.Removed, "Family")
        val family = LeftChat("family", "Family", 2)
        assertNull(isToldWith(removed, null))
        assertEquals(true, isToldWith(removed, listOf(family)))
        assertEquals(false, isToldWith(removed, emptyList()))
        assertEquals(false, isToldWith(SquadNotice(Notice.Declined, "Family"), listOf(family)))
        assertEquals(true, isToldWith(SquadNotice(Notice.Removed, null), listOf(family.copy(title = ""))))
    }

    @Test
    fun `no page closes under a finger on SOS`() {
        lateinit var back: OnBackPressedDispatcher
        rule.setContent {
            back = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
            Screen(null)
        }
        only(30)
        openPhoto()
        SosTouch.began()
        rule.runOnIdle { back.onBackPressed() }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("The photo in full").assertExists()
        SosTouch.ended()
        rule.runOnIdle { back.onBackPressed() }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("The photo in full").assertDoesNotExist()
    }
}
