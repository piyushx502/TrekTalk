package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.crypto.InviteLock
import com.trektalk.shared.domain.crypto.MemberCard
import com.trektalk.shared.domain.crypto.PhoneKeys
import com.trektalk.shared.domain.crypto.createSquadKey
import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.secondsNow
import com.trektalk.shared.domain.squad.JoinAttempt
import com.trektalk.shared.domain.squad.JoinRequest
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.Member
import com.trektalk.shared.domain.squad.Notice
import com.trektalk.shared.domain.squad.Position
import com.trektalk.shared.domain.squad.Role
import com.trektalk.shared.domain.squad.Squad
import com.trektalk.shared.domain.squad.SquadProblem
import com.trektalk.shared.domain.voice.MissedTalk
import com.trektalk.shared.network.AppError
import com.trektalk.shared.storage.TrekDatabase
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val REQUEST_LASTS_SECONDS = 24 * 60 * 60L

/** Knows the current squad and keeps it connected while [active] is true. */
@OptIn(ExperimentalCoroutinesApi::class)
class SquadRepository(
    private val server: SquadServer,
    private val transport: Transport,
    private val database: TrekDatabase,
    private val store: SquadStore,
    private val scope: CoroutineScope,
    active: Flow<Boolean>,
    private val io: CoroutineContext,
    private val batteryPercent: () -> Int?,
    private val listener: SquadListener,
    private val now: () -> Long = ::secondsNow,
) {
    private class Current(val squad: Squad, val session: SquadSession)

    /** True while the Squad tab is on screen. Requests and answers are then looked for more often. */
    val watching = MutableStateFlow(false)

    private val current = MutableStateFlow(store.load()?.let(::start))
    private val mutableName = MutableStateFlow(store.name)
    private val mutableAttempt = MutableStateFlow(store.attempt)
    private val mutableCanSwitch = MutableStateFlow(false)
    private val mutableNotice = MutableStateFlow(store.notice)
    private val leaving = MutableStateFlow(store.leaving)

    /** Joining and leaving must not overlap, or a late "leave" could undo a new "join". */
    private val serverLock = Mutex()

    val name: StateFlow<String> = mutableName.asStateFlow()
    val invite: Flow<Invite?> = current.flatMapLatest { flowOf(it?.squad?.invite) }
    val state: Flow<LinkState?> = current.flatMapLatest { it?.session?.state ?: flowOf(null) }
    val role: Flow<Role> = current.flatMapLatest { it?.session?.role ?: flowOf(Role.Member) }
    val requests: Flow<List<JoinRequest>> = current.flatMapLatest {
        it?.session?.requests ?: flowOf(emptyList())
    }

    /** The other members. */
    val members: Flow<List<Member>> = current.flatMapLatest { current ->
        if (current == null) flowOf(emptyList()) else observeMembers(current.squad.roomId)
    }

    val missedTalks: Flow<List<MissedTalk>> = current.flatMapLatest { current ->
        if (current == null) flowOf(emptyList()) else database.voiceDao().observeMissed(current.squad.roomId)
    }

    val positions: Flow<List<Position>> = current.flatMapLatest { current ->
        if (current == null) flowOf(emptyList()) else observePositions(current.squad.roomId)
    }

    private fun observeMembers(roomId: String) =
        database.memberDao().observe(roomId).map { members -> members.map { it.toMember() } }

    private fun observePositions(roomId: String) =
        database.positionDao().observe(roomId).map { positions ->
            positions.map { it.toPosition() }
        }

    /** This phone's own request to join a squad, while it waits. */
    val attempt: StateFlow<JoinAttempt?> = mutableAttempt.asStateFlow()

    /** The request was accepted, but the phone is still in another squad. */
    val canSwitch: StateFlow<Boolean> = mutableCanSwitch.asStateFlow()
    val notice: StateFlow<Notice?> = mutableNotice.asStateFlow()

    init {
        scope.launch {
            combine(current, active) { current, active -> current?.takeIf { active } }
                .distinctUntilChanged()
                .collectLatest { current ->
                    current?.session?.run()
                    // In a coroutine of its own, because forgetting the squad cancels this one.
                    if (current?.session?.state?.value == LinkState.Removed) {
                        scope.launch {
                            wasRemoved(current)
                        }
                    }
                }
        }
        scope.launch {
            combine(mutableAttempt, active) { attempt, active -> attempt?.takeIf { active } }
                .distinctUntilChanged()
                .collectLatest { attempt -> attempt?.let { waitForAnswer(it) } }
        }
        scope.launch {
            combine(leaving, active) { rooms, active -> if (active) rooms else emptySet() }
                .distinctUntilChanged()
                .collectLatest(::tellServer)
        }
    }

    fun setName(name: String) {
        store.name = name
        mutableName.value = name
    }

    fun noticeSeen() = setNotice(null)

    private fun setNotice(notice: Notice?) {
        store.notice = notice
        mutableNotice.value = notice
    }

    /** Returns null if it worked. */
    suspend fun create(): SquadProblem? = attempting {
        serverLock.withLock {
            val invite = Invite.create()
            val lock = InviteLock(invite)
            val phoneKeys = PhoneKeys.create()
            val squadKey = createSquadKey()
            server.create(
                invite,
                lock.sealCard(cardFor(invite, phoneKeys)),
                lock.sealSquadKey(squadKey, 1, phoneKeys.publicKey),
            )
            leaveNow()
            enter(Squad(invite, phoneKeys, store.senderId(invite.roomId), mapOf(1 to squadKey)))
        }
    }

    /** Asks to join. The phone stays in its current squad while it waits. Returns null if it worked. */
    suspend fun ask(invite: Invite): SquadProblem? = attempting {
        serverLock.withLock {
            val phoneKeys = PhoneKeys.create()
            server.ask(invite, InviteLock(invite).sealCard(cardFor(invite, phoneKeys)))
            val earlier = mutableAttempt.value?.invite?.roomId
            val attempt = JoinAttempt(invite, phoneKeys, now())
            withContext(io) {
                store.attempt = attempt
                // Asking again replaces an earlier request, so a late "leave" must not take the new one back.
                store.leaving = store.leaving + setOfNotNull(earlier) - invite.roomId
            }
            leaving.value = store.leaving
            mutableCanSwitch.value = false
            mutableAttempt.value = attempt
        }
    }

    /** Also declines to switch after the request was accepted. Works without signal. */
    suspend fun cancelRequest() = serverLock.withLock {
        val attempt = mutableAttempt.value ?: return@withLock
        withContext(io) { store.leaving += attempt.invite.roomId }
        endAttempt(null)
        leaving.value = store.leaving
    }

    /** Leaves the current squad for the one that accepted this phone. */
    suspend fun switchSquad() = serverLock.withLock {
        val attempt = mutableAttempt.value ?: return@withLock
        leaveNow()
        enter(attempt)
    }

    /** Works without signal. The server is told as soon as possible. */
    suspend fun leave() = serverLock.withLock { leaveNow() }

    suspend fun accept(request: JoinRequest) = inSquad { it.accept(request) }
    suspend fun decline(request: JoinRequest) = inSquad { it.decline(request) }
    suspend fun remove(member: Member) = inSquad { it.remove(member.userId) }
    suspend fun setAdmin(member: Member, isAdmin: Boolean) = inSquad {
        it.setAdmin(member.userId, isAdmin)
    }

    val roomId: String? get() = current.value?.squad?.roomId

    suspend fun sendLive(content: Content): Boolean = current.value?.session?.sendLive(content) ?: false

    /** [capturedAt] is in Unix seconds. Returns its ID, or null if the phone cannot send in a squad yet. */
    suspend fun queue(content: Content, capturedAt: Long): Long? = current.value?.session?.queue(content, capturedAt)

    private suspend fun inSquad(action: suspend (SquadSession) -> Unit): SquadProblem? =
        attempting { current.value?.session?.let { action(it) } }

    private suspend fun attempting(action: suspend () -> Unit): SquadProblem? {
        try {
            action()
            return null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return problem(e)
        }
    }

    private fun problem(e: Exception): SquadProblem = when (e) {
        is AppError.NotFound -> SquadProblem.SquadGone
        is AppError.Conflict.SquadFull -> SquadProblem.SquadFull
        is AppError.RateLimited.TooManyWaiting -> SquadProblem.TooManyWaiting
        is AppError.RateLimited.TooManyRequests -> SquadProblem.TooManyRequests
        is AppError.Conflict.AlreadyAnswered -> SquadProblem.AlreadyAnswered
        is AppError.Forbidden.NotAllowed -> SquadProblem.NotAllowed
        else -> SquadProblem.NoConnection
    }

    private fun cardFor(invite: Invite, keys: PhoneKeys) =
        MemberCard(keys.publicKey, store.senderId(invite.roomId), store.name)

    private suspend fun waitForAnswer(attempt: JoinAttempt) {
        while (true) {
            try {
                when (server.requestState(attempt.invite)) {
                    RequestState.Waiting -> mutableCanSwitch.value = false

                    RequestState.Accepted ->
                        if (current.value != null) {
                            mutableCanSwitch.value = true
                        } else {
                            serverLock.withLock {
                                if (mutableAttempt.value === attempt) enter(attempt)
                            }
                            return
                        }

                    RequestState.None -> {
                        val isOld = now() - attempt.askedAt >= REQUEST_LASTS_SECONDS
                        return endAttempt(attempt, if (isOld) Notice.RequestExpired else Notice.Declined)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: AppError.NotFound) {
                return endAttempt(attempt, Notice.RequestedSquadGone)
            } catch (_: Exception) {
                // No signal. The request keeps waiting on the server.
            }
            var waited = 0L
            do {
                delay(WATCHING_SECONDS * 1000)
                waited += WATCHING_SECONDS
            } while (!watching.value && waited < REPORT_SECONDS)
        }
    }

    private suspend fun endAttempt(attempt: JoinAttempt, notice: Notice) =
        serverLock.withLock { if (mutableAttempt.value === attempt) endAttempt(notice) }

    private suspend fun endAttempt(notice: Notice?) {
        withContext(io) { store.attempt = null }
        if (notice != null) setNotice(notice)
        mutableCanSwitch.value = false
        mutableAttempt.value = null // Last, because it cancels waitForAnswer().
    }

    private suspend fun enter(attempt: JoinAttempt) {
        // The session gets the squad key from the server.
        enter(Squad(attempt.invite, attempt.phoneKeys, store.senderId(attempt.invite.roomId)))
        endAttempt(null)
    }

    private suspend fun enter(squad: Squad) {
        withContext(io) { store.save(squad) }
        current.value = start(squad)
    }

    private suspend fun wasRemoved(removed: Current) = serverLock.withLock {
        if (current.value !== removed) return@withLock
        setNotice(Notice.Removed)
        forget(removed.squad)
    }

    private suspend fun leaveNow() {
        val squad = current.value?.squad ?: return
        withContext(io) { store.leaving += squad.roomId }
        forget(squad)
        leaving.value = store.leaving
    }

    private suspend fun forget(squad: Squad) {
        current.value = null
        withContext(io) {
            store.forgetSquad()
            database.memberDao().deleteAll(squad.roomId)
            database.messageDao().clearOutbox(squad.roomId)
            database.voiceDao().deleteAll(squad.roomId)
            database.positionDao().deleteAll(squad.roomId)
        }
    }

    private suspend fun tellServer(rooms: Set<String>) {
        var pause = 1L
        for (roomId in rooms) {
            while (true) {
                val done = serverLock.withLock {
                    try {
                        // Skip it if the phone has asked to join this squad again in the meantime.
                        if (roomId in store.leaving) server.leave(roomId)
                        store.leaving -= roomId
                        true
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        false
                    }
                }
                if (done) break
                delay(pause * 1000)
                pause = (pause * 2).coerceAtMost(16)
            }
        }
        leaving.value = store.leaving
    }

    private fun start(squad: Squad) = Current(
        squad,
        SquadSession(squad, server, transport, database, store, io, batteryPercent, watching, listener, now),
    )
}
