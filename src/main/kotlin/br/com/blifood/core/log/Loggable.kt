package br.com.blifood.core.log

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import java.time.temporal.TemporalAccessor
import kotlin.reflect.KVisibility
import kotlin.reflect.full.declaredMemberProperties
import kotlin.reflect.full.findAnnotation
import kotlin.reflect.jvm.isAccessible

interface Loggable {
    companion object {
        private const val MASK_MAX_LENGTH = 5
        private const val MASK_CHAR = "*"
        private const val CPF_PREFIX_LENGTH = 3
        private const val CPF_SUFFIX_LENGTH = 2
        private const val ADDRESS_VISIBLE_CHARS = 5
        private const val NAME_VISIBLE_CHARS = 2

        private val objectMapper: ObjectMapper = jacksonObjectMapper()
    }

    fun toLog(): String {
        val propertiesString = extractProperties { formatValue(it, json = false) }
            .entries
            .joinToString(",") { (name, value) -> "$name=$value" }
        return "${this::class.simpleName}($propertiesString)"
    }

    fun toJsonLog(): String {
        val properties = extractProperties { formatValue(it, json = true) }
        return objectMapper.writeValueAsString(properties)
    }

    private fun extractProperties(valueFormatter: (Any?) -> Any?): Map<String, Any?> {
        return this::class.declaredMemberProperties
            .filter { it.visibility == KVisibility.PUBLIC }
            .associate { prop ->
                prop.getter.isAccessible = true
                val value = prop.getter.call(this)
                val maskAnnotation = prop.findAnnotation<MaskProperty>()
                val formattedValue = if (maskAnnotation != null) {
                    value?.toString()?.applyMask(maskAnnotation.format)
                } else {
                    valueFormatter(value)
                }
                prop.name to formattedValue
            }
    }

    private fun formatValue(
        value: Any?,
        json: Boolean
    ): Any? = when (value) {
        null -> null
        is Loggable -> if (json) {
            value.extractProperties { formatValue(it, json = true) }
        } else {
            value.toLog()
        }
        is Iterable<*> -> value.map { formatValue(it, json) }
        is Map<*, *> -> value.mapValues { (_, item) -> formatValue(item, json) }
        is TemporalAccessor -> value.toString()
        else -> value
    }

    private fun String.applyMask(format: LogMaskFormat): String = when (format) {
        LogMaskFormat.DEFAULT -> maskAll()
        LogMaskFormat.CPF -> maskCPF()
        LogMaskFormat.ADDRESS -> maskAfter(ADDRESS_VISIBLE_CHARS)
        LogMaskFormat.EMAIL -> maskEmail()
        LogMaskFormat.NAME -> maskName()
    }

    private fun String.maskAll(): String {
        return MASK_CHAR.repeat(minOf(length, MASK_MAX_LENGTH))
    }

    private fun String.maskCPF(): String {
        if (length <= CPF_PREFIX_LENGTH + CPF_SUFFIX_LENGTH) return maskAll()
        return take(CPF_PREFIX_LENGTH) + MASK_CHAR.repeat(MASK_MAX_LENGTH) + takeLast(CPF_SUFFIX_LENGTH)
    }

    private fun String.maskEmail(): String {
        val parts = split("@", limit = 2)
        if (parts.size != 2) return maskAll()

        val local = parts[0].maskPreservingEnds()
        val domainParts = parts[1].split(".", limit = 2)
        val domainName = domainParts.firstOrNull()?.maskPreservingEnds().orEmpty()
        val suffix = domainParts.getOrNull(1)?.let { ".$it" }.orEmpty()
        return "$local@$domainName$suffix"
    }

    private fun String.maskPreservingEnds(): String {
        if (length <= 2) return this
        val maskedLength = minOf(length - 2, MASK_MAX_LENGTH)
        return first() + MASK_CHAR.repeat(maskedLength) + last()
    }

    private fun String.maskAfter(visibleChars: Int): String {
        if (length <= visibleChars) return this
        val maskLength = minOf(length - visibleChars, MASK_MAX_LENGTH)
        return take(visibleChars) + MASK_CHAR.repeat(maskLength)
    }

    private fun String.maskName(): String {
        return split(" ").joinToString(" ") { it.maskAfter(NAME_VISIBLE_CHARS) }
    }

    @Target(AnnotationTarget.PROPERTY, AnnotationTarget.FIELD)
    annotation class MaskProperty(val format: LogMaskFormat = LogMaskFormat.DEFAULT)

    enum class LogMaskFormat {
        DEFAULT, CPF, ADDRESS, EMAIL, NAME
    }
}
