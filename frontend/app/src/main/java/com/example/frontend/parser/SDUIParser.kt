package com.example.sdui.parser

import com.example.sdui.models.ScreenResponse
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

/**
 * SDUIParser is responsible for deserializing raw JSON into the UIComponent tree.
 *
 * Design notes:
 * - Uses kotlinx.serialization for type-safe, compile-time verified parsing.
 * - `ignoreUnknownKeys = true` is critical: new server-added fields must not crash old clients.
 * - Props are stored as raw JsonObject; individual renderers decode their own typed Props.
 *   This avoids a giant sealed class hierarchy and allows the registry to be truly open.
 * - Returns a [ParseResult] to force callers to handle both success and failure paths.
 */
object SDUIParser {

    val json = Json {
        ignoreUnknownKeys = true      // forward compatibility: new fields don't crash old clients
        isLenient = true              // tolerates slightly malformed JSON from legacy servers
        coerceInputValues = true      // coerces null to default values for non-nullable fields
        explicitNulls = false         // omits null fields in serialization
    }

    /**
     * Parses the full screen response JSON string.
     */
    fun parseScreen(jsonString: String): ParseResult<ScreenResponse> {
        return runCatching {
            json.decodeFromString<ScreenResponse>(jsonString)
        }.fold(
            onSuccess = { ParseResult.Success(it) },
            onFailure = { ParseResult.Failure(ParseError.MalformedSchema(it.message ?: "unknown")) }
        )
    }

    /**
     * Decodes component-specific props from a JsonObject into a typed data class.
     * Used by individual component renderers.
     *
     * Example:
     *   val props = SDUIParser.decodeProps<TextProps>(component.props)
     */
    inline fun <reified T> decodeProps(props: JsonObject?): T? {
        if (props == null) return null
        return runCatching {
            json.decodeFromJsonElement<T>(props)
        }.getOrNull()
    }

    /**
     * Decodes the action payload into a typed class.
     */
    inline fun <reified T> decodeActionPayload(jsonElement: kotlinx.serialization.json.JsonElement?): T? {
        if (jsonElement == null) return null
        return runCatching {
            json.decodeFromJsonElement<T>(jsonElement)
        }.getOrNull()
    }
}

// ─────────────────────────────────────────────
// PARSE RESULT (Railway-oriented programming)
// ─────────────────────────────────────────────

sealed class ParseResult<out T> {
    data class Success<T>(val data: T) : ParseResult<T>()
    data class Failure(val error: ParseError) : ParseResult<Nothing>()

    fun getOrNull(): T? = when (this) {
        is Success -> data
        is Failure -> null
    }

    fun <R> map(transform: (T) -> R): ParseResult<R> = when (this) {
        is Success -> Success(transform(data))
        is Failure -> this
    }

    fun onSuccess(action: (T) -> Unit): ParseResult<T> {
        if (this is Success) action(data)
        return this
    }

    fun onFailure(action: (ParseError) -> Unit): ParseResult<T> {
        if (this is Failure) action(error)
        return this
    }
}

sealed class ParseError {
    data class MalformedSchema(val message: String) : ParseError()
    data class UnknownComponent(val type: String) : ParseError()
    data class MissingRequiredField(val field: String) : ParseError()
}
