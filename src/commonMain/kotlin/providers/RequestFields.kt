package torrentsearch.providers

import io.ktor.http.ParametersBuilder
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.putJsonArray

internal enum class ImdbFormat {
    FULL,
    DIGITS,
    ;

    fun encode(normalized: String): String = if (this == FULL) normalized else normalized.removePrefix("tt")
}

internal enum class CategoryEncoding {
    CSV,
    REPEATED,
    PREFIX,
    BRACKETS,
    SEMICOLON,
    SINGLE,
    EMPTY_VALUE,
}

internal fun ParametersBuilder.categories(key: String, ids: List<*>, encoding: CategoryEncoding) {
    if (ids.isEmpty()) return
    when (encoding) {
        CategoryEncoding.CSV -> set(key, ids.joinToString(","))

        CategoryEncoding.SEMICOLON -> set(key, ids.joinToString(";", postfix = ";"))

        CategoryEncoding.SINGLE -> ids.singleOrNull()?.let { set(key, it.toString()) }

        CategoryEncoding.PREFIX -> ids.forEach { set("$key$it", "1") }

        CategoryEncoding.BRACKETS -> ids.forEach { set("$key[$it]", "1") }

        CategoryEncoding.EMPTY_VALUE -> ids.forEach { set(it.toString(), "") }

        CategoryEncoding.REPEATED -> {
            remove(key)
            ids.forEach { append(key, it.toString()) }
        }
    }
}

internal fun ParametersBuilder.categories(
    key: String,
    ids: String,
    encoding: CategoryEncoding = when {
        key.endsWith("[]") -> CategoryEncoding.REPEATED
        key.endsWith("#") -> CategoryEncoding.PREFIX
        else -> CategoryEncoding.CSV
    },
) {
    if (ids.isBlank()) return
    when (encoding) {
        CategoryEncoding.CSV -> append(key, ids)
        CategoryEncoding.SEMICOLON -> append(key, ids.replace(',', ';') + ";")
        else -> categories(key.removeSuffix("#"), ids.split(','), encoding)
    }
}

internal fun JsonObjectBuilder.numericCategories(key: String, ids: String) {
    if (ids.isNotEmpty()) putJsonArray(key) { ids.split(',').forEach { add(it.toInt()) } }
}
