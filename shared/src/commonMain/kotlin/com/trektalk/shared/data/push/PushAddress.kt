package com.trektalk.shared.data.push

import com.trektalk.shared.data.squad.SquadRepository
import com.trektalk.shared.domain.secondsNow
import com.trektalk.shared.network.AppError
import com.trektalk.shared.storage.LocalSettings
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

const val RENEW_SECONDS = 7 * 24 * 60 * 60L
private const val LONGEST_PAUSE_SECONDS = 15 * 60L

/** Whether an SOS can reach this phone while the app is closed, or the first thing that is missing. */
enum class PushState {
    /** In no squad, or a build without a server. There is nothing to receive. */
    NoSquad,
    NoGoogle,

    /** This copy of the app was built without the Firebase file. */
    NotSetUp,

    /** The explanation was not shown yet, or was put off. */
    NotAsked,

    /** Android does not let the app show notifications. */
    Refused,

    /** Only the SOS kind is switched off in Android's settings. */
    SosOff,

    /** The owner has not run the file for it on the server. */
    ServerMissing,

    /** Google or our server could not be reached yet. */
    Waiting,
    Ready,
}

enum class TestResult {
    Sent,
    TooMany,
    NoConnection,

    /** The server had lost the address of this phone. It is set again now. */
    NoAddress,
    Failed,
}

/**
 * Tells our server where Google finds this phone, but only while it is in a squad and the user agreed. In every other
 * case it takes the address back and does not contact Google at all.
 */
class PushAddress(
    private val server: PushServer?,
    private val phone: PushPhone,
    squads: SquadRepository?,
    private val settings: LocalSettings,
    isVisible: Flow<Boolean>,
    private val scope: CoroutineScope,
    private val io: CoroutineContext,
    private val now: () -> Long = ::secondsNow,
) {
    /** Whatever changes in it makes the phone look again. */
    private data class Wish(val rooms: Set<String>, val muted: Set<String>, val look: Int, val user: Int)

    private val mutableState = MutableStateFlow(PushState.NoSquad)
    val state: StateFlow<PushState> = mutableState.asStateFlow()

    private val mutableAsked = MutableStateFlow(settings.flag(ASKED))

    /** The app explains it only once by itself. */
    val wasAsked: StateFlow<Boolean> = mutableAsked.asStateFlow()

    private val looks = MutableStateFlow(0)

    /** Each time the user starts the app, the address is renewed. A signal that wakes the app has no time for it. */
    private var wasOpened = false
    private var isRenewalDue = false
    private var userOfAddress = 0

    /** While the address is being set, Google says what it is too. That is no reason to begin again. */
    private var isSetting = false
    private var heardMeanwhile: String? = null

    /** Squads whose keys cannot be read at the moment. The phone is still in them. */
    private val hasUnreadable: () -> Boolean = { squads?.hasUnreadable == true }

    init {
        if (server != null && squads != null) {
            scope.launch {
                isVisible.distinctUntilChanged().collect { visible ->
                    if (visible) {
                        if (!wasOpened) isRenewalDue = true
                        wasOpened = true
                        look()
                    }
                }
            }
            scope.launch {
                combine(squads.livingRooms, squads.mutedRooms, looks, server.newUsers) { rooms, muted, look, user ->
                    Wish(rooms.toSet(), rooms.toSet() intersect muted, look, user)
                }.distinctUntilChanged().collectLatest { wish -> keep(server, wish) }
            }
        }
    }

    /** Looks again whether anything has changed, such as the permission. */
    fun look() = looks.update { it + 1 }

    /** The user has read what Google gets and wants it. Android's own question comes after this. */
    fun agree() {
        settings.setFlag(AGREED, true)
        setAsked()
        look()
    }

    fun setAsked() {
        settings.setFlag(ASKED, true)
        mutableAsked.value = true
    }

    private suspend fun keep(server: PushServer, wish: Wish) {
        var pause = 30L
        while (true) {
            val isDone = try {
                adjust(server, wish)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (_: AppError.NotOnServer) {
                mutableState.value = PushState.ServerMissing
                return // Until the next look.
            } catch (_: Exception) {
                false
            }
            delay((if (isDone) RENEW_SECONDS else pause) * 1000)
            pause = if (isDone) 30 else (pause * 2).coerceAtMost(LONGEST_PAUSE_SECONDS)
        }
    }

    private suspend fun adjust(server: PushServer, wish: Wish) {
        val missing = whatIsMissing(wish)
        if (missing != null) {
            mutableState.value = missing
            if (missing == PushState.NoSquad && hasUnreadable()) return
            // Google's part of the phone may only be updating itself. The address still counts, so it stays.
            if (missing == PushState.NoGoogle && settings.flag(AGREED) && phone.isAllowed()) error("Google is away")
            return takeBack(server)
        }
        if (!isCurrent(server, wish)) {
            if (settings.text(ADDRESS) == null) mutableState.value = PushState.Waiting
            set(server, wish)
        }
        showReady()
    }

    private fun whatIsMissing(wish: Wish): PushState? = when {
        wish.rooms.isEmpty() -> PushState.NoSquad
        phone.service == PushService.NoGoogle -> PushState.NoGoogle
        phone.service == PushService.NotSetUp -> PushState.NotSetUp
        !settings.flag(AGREED) -> PushState.NotAsked
        !phone.isAllowed() -> PushState.Refused
        else -> null
    }

    /** The server forgets the address with the last squad, and keeps only muted squads that it knows this phone in. */
    private fun isCurrent(server: PushServer, wish: Wish): Boolean {
        val age = now() - (settings.text(SET_AT)?.toLongOrNull() ?: 0)
        return settings.text(ADDRESS) != null && !isRenewalDue && age in 0 until RENEW_SECONDS &&
            settings.texts(ROOMS) == wish.rooms && settings.texts(MUTED) == wish.muted &&
            userOfAddress == server.newUsers.value
    }

    private fun showReady() {
        mutableState.value = if (phone.isSosOn()) PushState.Ready else PushState.SosOff
    }

    private suspend fun set(server: PushServer, wish: Wish) {
        isSetting = true
        heardMeanwhile = null
        try {
            // Saved before they know it, so that it is taken back even if the answer gets lost.
            settings.setFlag(AT_GOOGLE, true)
            val address = withContext(io) { phone.register() }
            settings.setFlag(IS_SET, true)
            server.setPushAddress(address, wish.muted.sorted())
            settings.setText(ADDRESS, address)
            if (heardMeanwhile.let { it != null && it != address }) look()
        } catch (e: CancellationException) {
            throw e
        } catch (e: AppError.NotOnServer) {
            settings.setText(ADDRESS, null)
            settings.setFlag(IS_SET, false)
            throw e
        } catch (e: Exception) {
            // One that was set before still works.
            if (settings.text(ADDRESS) != null) showReady()
            throw e
        } finally {
            isSetting = false
        }
        settings.setText(SET_AT, now().toString())
        settings.setTexts(MUTED, wish.muted)
        settings.setTexts(ROOMS, wish.rooms)
        isRenewalDue = heardMeanwhile.let { it != null && it != settings.text(ADDRESS) }
        // Signing in may have made a new user just before the address was set for them.
        userOfAddress = server.newUsers.value
    }

    /** Google is told too, so that signals stop even if our server cannot be reached. */
    private suspend fun takeBack(server: PushServer) {
        settings.setText(ADDRESS, null)
        var problem: Exception? = null
        if (settings.flag(AT_GOOGLE)) {
            try {
                withContext(io) { phone.unregister() }
                settings.setFlag(AT_GOOGLE, false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                problem = e
            }
        }
        if (settings.flag(IS_SET)) {
            try {
                server.deletePushAddress()
            } catch (_: AppError.NotOnServer) {
                // Then it has no address either.
            }
            settings.setFlag(IS_SET, false)
        }
        problem?.let { throw it }
    }

    /** Google gave this phone another address. */
    fun changed(address: String) {
        if (isSetting) {
            heardMeanwhile = address
            return
        }
        val known = settings.text(ADDRESS) ?: return
        if (address != known) renew()
    }

    private fun renew() {
        isRenewalDue = true
        look()
    }

    suspend fun sendTestAlarm(): TestResult = try {
        server?.sendTestAlarm()
        if (server == null) TestResult.Failed else TestResult.Sent
    } catch (e: CancellationException) {
        throw e
    } catch (_: AppError.RateLimited) {
        TestResult.TooMany
    } catch (_: AppError.Offline) {
        TestResult.NoConnection
    } catch (_: AppError.NoAddress) {
        renew()
        TestResult.NoAddress
    } catch (e: Exception) {
        if (e is AppError.NotOnServer) mutableState.value = PushState.ServerMissing
        TestResult.Failed
    }

    private companion object {
        const val ASKED = "pushAsked"
        const val AGREED = "pushAgreed"
        const val ADDRESS = "pushAddress"
        const val SET_AT = "pushSetAt"
        const val MUTED = "pushMuted"
        const val ROOMS = "pushRooms"

        /** Our server may have an address of this phone. */
        const val IS_SET = "pushIsSet"

        /** Google may know this phone. */
        const val AT_GOOGLE = "pushAtGoogle"
    }
}
