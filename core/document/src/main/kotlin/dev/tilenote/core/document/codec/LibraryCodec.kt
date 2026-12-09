package dev.tilenote.core.document.codec

import dev.tilenote.core.document.model.LIBRARY_SCHEMA
import dev.tilenote.core.document.model.Library
import kotlinx.serialization.json.Json

/**
 * Versioned JSON envelope. A library written by a newer build is refused rather than
 * silently losing fields it does not understand.
 */
object LibraryCodec {
    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun encode(library: Library): String =
        json.encodeToString(Library.serializer(), library)

    fun decode(text: String): Library {
        val library = json.decodeFromString(Library.serializer(), text)
        check(library.schemaVersion == LIBRARY_SCHEMA) {
            "Library schema ${library.schemaVersion} is not readable by this build (expects $LIBRARY_SCHEMA)."
        }
        return library
    }
}
