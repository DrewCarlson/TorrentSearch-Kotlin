package torrentsearch.internal

internal class XmlElement(
    val name: String,
    val attributes: Map<String, String>,
) {
    val children = mutableListOf<XmlElement>()
    private val content = StringBuilder()

    val text: String get() = content.toString().trim()

    fun child(name: String): XmlElement? = children.firstOrNull { it.name == name }

    /** This element and everything below it, in the order of the document. */
    fun all(): Sequence<XmlElement> = sequence {
        yield(this@XmlElement)
        children.forEach { yieldAll(it.all()) }
    }

    fun append(text: String) {
        content.append(text)
    }
}

/**
 * Reads an XML document without checking all the rules of the format. Null
 * when it isn't one, or when it ends too early.
 *
 * Document types are skipped, so there are no custom entities.
 */
internal fun parseXml(source: String): XmlElement? {
    var root: XmlElement? = null
    val open = ArrayDeque<XmlElement>()
    var position = 0
    while (position < source.length) {
        val start = source.indexOf('<', position)
        if (start < 0) break
        open.lastOrNull()?.append(decodeXml(source.substring(position, start)))
        position = when {
            source.startsWith("<![CDATA[", start) -> {
                val end = source.indexOf("]]>", start).takeIf { it > 0 } ?: return null
                open.lastOrNull()?.append(source.substring(start + 9, end))
                end + 3
            }
            source.startsWith("<!--", start) -> source.endOf("-->", start + 4) ?: return null
            source.startsWith("<?", start) -> source.endOf("?>", start) ?: return null
            source.startsWith("<!", start) -> source.endOf(">", start) ?: return null
            source.startsWith("</", start) -> {
                val end = source.endOf(">", start) ?: return null
                val name = source.substring(start + 2, end - 1).trim()
                if (open.removeLastOrNull()?.name != name) return null
                end
            }
            else -> {
                if (root != null && open.isEmpty()) return null
                val end = source.endOfTag(start) ?: return null
                val isClosed = source[end - 2] == '/'
                val element = readTag(source.substring(start + 1, if (isClosed) end - 2 else end - 1)) ?: return null
                open.lastOrNull()?.children?.add(element)
                if (root == null) root = element
                if (!isClosed) {
                    if (open.size == MAX_DEPTH) return null
                    open.addLast(element)
                }
                end
            }
        }
    }
    return root.takeIf { open.isEmpty() }
}

private const val MAX_DEPTH = 100

private val TAG_NAME = Regex("""[A-Za-z_][\w:.\-]*""")
private val ATTRIBUTE = Regex("""(?<![\w:.\-])([A-Za-z_][\w:.\-]*)\s*=\s*(?:"([^"]*)"|'([^']*)')""")

private fun readTag(tag: String): XmlElement? {
    val name = TAG_NAME.matchAt(tag, 0)?.value ?: return null
    val attributes = ATTRIBUTE.findAll(tag, name.length).associate { match ->
        match.groupValues[1] to decodeXml(match.groupValues[2] + match.groupValues[3])
    }
    return XmlElement(name, attributes)
}

private fun String.endOf(text: String, from: Int): Int? =
    indexOf(text, from).takeIf { it >= 0 }?.plus(text.length)

/** The end of a tag, whose attributes may contain a ">". */
private fun String.endOfTag(from: Int): Int? {
    var quote: Char? = null
    for (index in from until length) {
        val char = this[index]
        when {
            quote != null -> if (char == quote) quote = null
            char == '"' || char == '\'' -> quote = char
            char == '>' -> return index + 1
        }
    }
    return null
}

private val ENTITY = Regex("""&(#x[0-9a-fA-F]+|#\d+|\w+);""")

private fun decodeXml(text: String): String {
    if ('&' !in text) return text
    return ENTITY.replace(text) { match ->
        when (val entity = match.groupValues[1]) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos" -> "'"
            else -> {
                val code = when {
                    entity.startsWith("#x") -> entity.drop(2).toIntOrNull(16)
                    entity.startsWith("#") -> entity.drop(1).toIntOrNull()
                    else -> null
                }
                code?.let(::codePointToString) ?: match.value
            }
        }
    }
}

private fun codePointToString(code: Int): String? = when (code) {
    in 1..0xD7FF, in 0xE000..0xFFFF -> code.toChar().toString()
    in 0x10000..0x10FFFF -> {
        val offset = code - 0x10000
        charArrayOf((0xD800 + (offset shr 10)).toChar(), (0xDC00 + (offset and 0x3FF)).toChar()).concatToString()
    }
    else -> null
}
