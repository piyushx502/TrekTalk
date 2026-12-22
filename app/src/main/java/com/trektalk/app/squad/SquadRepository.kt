package com.trektalk.app.squad

import com.trektalk.app.data.Member
import com.trektalk.app.data.TrekDatabase
import com.trektalk.shared.Invite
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class SquadProblem { NoConnection, SquadGone, SquadFull, TooManyRequests }

/** Members not heard from for this long are no longer listed. */
private const val LISTED_SECONDS = 48 * 60 * 60L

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
    private val now: () -> Long = { System.currentTimeMillis() / 1000 },
) {
    private class Current(val squad: Squad, val session: SquadSession)

    private val current = MutableStateFlow(store.load()?.let(::start))
    private val mutableName = MutableStateFlow(store.name)
    private val leaving = MutableStateFlow(store.leaving)

    /** Joining and leaving must not overlap, or a late "leave" could undo a new "join". */
    private val serverLock = Mutex()

    val name: StateFlow<String> = mutableName.asStateFlow()
    val invite: Flow<Invite?> = current.flatMapLatest { flowOf(it?.squad?.invite) }
    val state: Flow<LinkState?> = current.flatMapLatest { it?.session?.state ?: flowOf(null) }
    val members: Flow<List<Member>> = current.flatMapLatest { current ->
        if (current == null) flowOf(emptyList()) else database.memberDao().observe(current.squad.roomId)
    }

    init {
        scope.launch {
            combine(current, active) { current, active -> current?.takeIf { active } }
                .distinctUntilChanged()
                .collectLatest { it?.session?.run() }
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

    /** Returns null if it worked. */
    suspend fun create(): SquadProblem? = enter(Invite.create()) { server.create(it) }

    /** Returns null if it worked. If not, the phone stays in its current squad. */
    suspend fun join(invite: Invite): SquadProblem? = enter(invite) { server.join(it) }

    private suspend fun enter(invite: Invite, action: suspend (Invite) -> Unit): SquadProblem? = serverLock.withLock {
        try {
            action(invite)
        } catch (e: CancellationException) {
            throw e
        } catch (_: SquadGoneException) {
            return SquadProblem.SquadGone
        } catch (_: SquadFullException) {
            return SquadProblem.SquadFull
        } catch (_: TooManyRequestsException) {
            return SquadProblem.TooManyRequests
        } catch (_: Exception) {
            return SquadProblem.NoConnection
        }
        if (current.value?.squad?.roomId != invite.roomId) {
            leaveNow()
            current.value = start(withContext(io) { store.save(invite) })
            leaving.value = store.leaving
        }
        null
    }

    /** Works without signal. The server is told as soon as possible. */
    suspend fun leave() = serverLock.withLock { leaveNow() }

    private suspend fun leaveNow() {
        val squad = current.value?.squad ?: return
        current.value = null
        withContext(io) {
            store.leave(squad.roomId)
            database.memberDao().deleteAll(squad.roomId)
            database.messageDao().clearOutbox(squad.roomId)
        }
        leaving.value = store.leaving
    }

    private suspend fun tellServer(rooms: Set<String>) {
        var pause = 1L
        for (roomId in rooms) {
            while (true) {
                val done = serverLock.withLock {
                    try {
                        // Skip it if the phone has joined this squad again in the meantime.
                        if (roomId in store.leaving) server.leave(roomId)
                        store.left(roomId)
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

    fun isListed(member: Member, now: Long) = now - member.lastSeen <= LISTED_SECONDS

    private fun start(squad: Squad) =
        Current(squad, SquadSession(squad, transport, database, store, io, batteryPercent, now))
}
