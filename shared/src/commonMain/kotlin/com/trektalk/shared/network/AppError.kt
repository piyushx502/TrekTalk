package com.trektalk.shared.network

/** Everything that can go wrong with the server. */
sealed class AppError(message: String? = null, cause: Throwable? = null) : Exception(message, cause) {
    /** No signal, or no answer in time. */
    class Offline(cause: Throwable? = null) : AppError("No connection", cause)

    /** The server does not accept this phone's sign-in. */
    class Unauthorized(cause: Throwable? = null) : AppError("Not signed in", cause)

    sealed class Forbidden(message: String) : AppError(message) {
        /** The squad exists, but this phone is not in it. */
        class NotAMember : Forbidden("Not a member")
        class NotAllowed : Forbidden("Not allowed")
    }

    /** The squad was deleted, or the invite is not valid for it. */
    class NotFound : AppError("No such squad")

    sealed class Conflict(message: String) : AppError(message) {
        class SquadFull : Conflict("The squad is full")

        /** The request was answered, or the person has left, before this. */
        class AlreadyAnswered : Conflict("Already answered")

        /** Members or the key changed in the meantime. Get the new state and try again. */
        class SquadChanged : Conflict("The squad changed")
    }

    /** The server will never take this message, for example because it is too large. */
    class Validation : AppError("Not accepted")

    sealed class RateLimited(message: String) : AppError(message) {
        class TooManyWaiting : RateLimited("Too many people are waiting")
        class TooManyRequests : RateLimited("Too many requests")

        /** This person has created as many squads as the server allows. */
        class TooManySquads : RateLimited("Too many squads")

        /** This person has stored as much as the server allows in an hour. The message can be stored later. */
        class TooManyMessages : RateLimited("Too many messages")
    }

    class Server(val status: Int, cause: Throwable? = null) : AppError("The server answered $status", cause)
    class Unknown(message: String? = null, cause: Throwable? = null) : AppError(message, cause)
}
